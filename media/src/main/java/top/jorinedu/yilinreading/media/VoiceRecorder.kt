package top.jorinedu.yilinreading.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 录音指标：峰值、有效语音时长、总时长。与网页版静音检测口径一致。 */
data class RecordingMetrics(
    val peak: Float,
    val voicedMs: Long,
    val durationMs: Long,
) {
    val hasVoice: Boolean get() = peak >= PEAK_THRESHOLD && voicedMs >= VOICED_MIN_MS
}

const val PEAK_THRESHOLD = 0.02f
const val VOICED_MIN_MS = 350L
const val SAMPLE_WINDOW_MS = 50L

/**
 * MediaRecorder 录音（Ogg/Opus，16 kHz 单声道；不支持时回退 48 kHz）。
 *
 * 静音检测用 getMaxAmplitude() 轮询：MediaRecorder 已占用麦克风，不能再开 AudioRecord 旁路。
 */
class VoiceRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var recorder: MediaRecorder? = null
    private var pollJob: Job? = null
    private var peak = 0f
    private var voicedFrames = 0L
    private var startedAt = 0L

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    val isRecording: Boolean get() = recorder != null

    fun start(output: File): Boolean {
        stopInternal()
        output.parentFile?.mkdirs()
        val prepared = runCatching {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            try {
                configure(mediaRecorder, 16_000)
            } catch (_: Exception) {
                mediaRecorder.reset()
                configure(mediaRecorder, 48_000)
            }
            mediaRecorder.setOutputFile(output.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
            mediaRecorder
        }.getOrNull()

        if (prepared == null) {
            runCatching { recorder?.release() }
            recorder = null
            return false
        }

        recorder = prepared
        peak = 0f
        voicedFrames = 0L
        startedAt = SystemClock.elapsedRealtime()
        _amplitude.value = 0f
        pollJob = scope.launch {
            while (isActive) {
                val amplitude = runCatching { prepared.maxAmplitude }.getOrDefault(0) / 32767f
                _amplitude.value = amplitude
                if (amplitude > peak) peak = amplitude
                if (amplitude >= PEAK_THRESHOLD) voicedFrames += 1
                delay(SAMPLE_WINDOW_MS)
            }
        }
        return true
    }

    /** 停止并返回指标；录音失败/无数据时返回 null。 */
    fun stop(): RecordingMetrics? {
        val active = recorder ?: return null
        pollJob?.cancel()
        pollJob = null
        val duration = SystemClock.elapsedRealtime() - startedAt
        val stopped = runCatching {
            active.stop()
            active.release()
            true
        }.getOrDefault(false)
        recorder = null
        _amplitude.value = 0f
        if (!stopped) return null
        return RecordingMetrics(
            peak = peak,
            voicedMs = voicedFrames * SAMPLE_WINDOW_MS,
            durationMs = duration,
        )
    }

    fun cancel() {
        stopInternal()
    }

    private fun stopInternal() {
        pollJob?.cancel()
        pollJob = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        _amplitude.value = 0f
    }

    private fun configure(recorder: MediaRecorder, sampleRate: Int) {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
        recorder.setAudioChannels(1)
        recorder.setAudioSamplingRate(sampleRate)
        recorder.setAudioEncodingBitRate(32_000)
    }
}
