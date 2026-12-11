package top.jorinedu.yilinreading.media

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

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
const val SAMPLE_RATE = 16_000
private const val MAX_SECONDS = 60
private const val TARGET_PEAK = 0.85f   // 归一化目标：约 -1.4 dBFS
private const val MAX_GAIN = 10f

/**
 * PCM 录音 + 峰值归一化增益。
 *
 * 该机型 MIC 原始电平偏低（实测比原音低 ~11 dB），MediaRecorder 又没有 AGC，
 * 所以改用 AudioRecord 采 16 kHz 单声道 PCM，停止时把峰值提到 -1.4 dBFS，
 * 输出 WAV（播放用）与裸 PCM（评分上传用，讯飞 raw 编码）。
 */
class VoiceRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var audioRecord: AudioRecord? = null
    private var recordJob: Job? = null
    private val pcm = ByteArrayOutputStream()
    private var peak = 0f
    private var voicedSamples = 0L
    private var startedAt = 0L
    private var outputDir: File? = null
    private var outputBaseName: String? = null

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    val isRecording: Boolean get() = audioRecord != null

    fun start(output: File): Boolean {
        stopInternal()
        output.parentFile?.mkdirs()
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBuffer, SAMPLE_RATE) // 至少 0.5 s

        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            ).also {
                check(it.state == AudioRecord.STATE_INITIALIZED) { "AudioRecord 初始化失败" }
                it.startRecording()
            }
        }.getOrNull() ?: return false

        audioRecord = record
        pcm.reset()
        peak = 0f
        voicedSamples = 0L
        startedAt = SystemClock.elapsedRealtime()
        outputDir = output.parentFile
        outputBaseName = output.nameWithoutExtension
        _amplitude.value = 0f

        recordJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(320) // 20 ms
            while (isActive) {
                val read = runCatching { record.read(buffer, 0, buffer.size) }.getOrDefault(0)
                if (read <= 0) continue
                var chunkPeak = 0
                for (i in 0 until read) {
                    val value = abs(buffer[i].toInt())
                    if (value > chunkPeak) chunkPeak = value
                }
                val amplitude = chunkPeak / 32767f
                if (amplitude > peak) peak = amplitude
                if (amplitude >= PEAK_THRESHOLD) voicedSamples += read
                synchronized(pcm) {
                    for (i in 0 until read) {
                        val sample = buffer[i].toInt()
                        pcm.write(sample and 0xFF)
                        pcm.write((sample shr 8) and 0xFF)
                    }
                }
                _amplitude.value = amplitude
                if (voicedSamples > MAX_SECONDS * SAMPLE_RATE.toLong()) break
            }
        }
        return true
    }

    /** 停止录音：应用增益、写 WAV，返回指标；失败返回 null。 */
    fun stop(): RecordingMetrics? {
        val record = audioRecord ?: return null
        recordJob?.cancel()
        recordJob = null
        runCatching { record.stop() }
        runCatching { record.release() }
        audioRecord = null
        _amplitude.value = 0f

        val duration = SystemClock.elapsedRealtime() - startedAt
        val raw = synchronized(pcm) { pcm.toByteArray() }
        pcm.reset()
        if (raw.size < 1000) return null

        val dir = outputDir ?: return null
        val base = outputBaseName ?: return null
        val sampleCount = raw.size / 2
        val samples = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            samples[i] = ((raw[i * 2].toInt() and 0xFF) or (raw[i * 2 + 1].toInt() shl 8)).toShort()
        }

        // 归一化增益：只放大不衰减，上限 MAX_GAIN 防止把底噪抬爆。
        var maxAbs = 0
        for (sample in samples) {
            val value = abs(sample.toInt())
            if (value > maxAbs) maxAbs = value
        }
        val gain = if (maxAbs > 0) {
            ((TARGET_PEAK * 32767f) / maxAbs).coerceIn(1f, MAX_GAIN)
        } else {
            1f
        }
        for (i in samples.indices) {
            val amplified = (samples[i] * gain).toInt().coerceIn(-32768, 32767)
            samples[i] = amplified.toShort()
        }

        val pcmBytes = ByteArray(sampleCount * 2)
        for (i in samples.indices) {
            pcmBytes[i * 2] = (samples[i].toInt() and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((samples[i].toInt() shr 8) and 0xFF).toByte()
        }

        runCatching {
            File(dir, "$base.raw").writeBytes(pcmBytes)
            File(dir, "$base.wav").writeBytes(wavFile(pcmBytes))
        }

        return RecordingMetrics(
            peak = peak,
            voicedMs = voicedSamples * 1000 / SAMPLE_RATE,
            durationMs = duration,
        )
    }

    fun cancel() {
        stopInternal()
    }

    private fun stopInternal() {
        recordJob?.cancel()
        recordJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        _amplitude.value = 0f
    }

    private fun wavFile(pcmBytes: ByteArray): ByteArray {
        val dataSize = pcmBytes.size
        val header = ByteArray(44)
        fun putInt(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
            header[offset + 2] = ((value shr 16) and 0xFF).toByte()
            header[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }
        fun putShort(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }
        "RIFF".toByteArray().copyInto(header, 0)
        putInt(4, 36 + dataSize)
        "WAVE".toByteArray().copyInto(header, 8)
        "fmt ".toByteArray().copyInto(header, 12)
        putInt(16, 16)
        putShort(20, 1) // PCM
        putShort(22, 1) // mono
        putInt(24, SAMPLE_RATE)
        putInt(28, SAMPLE_RATE * 2) // byte rate
        putShort(32, 2) // block align
        putShort(34, 16) // bits
        "data".toByteArray().copyInto(header, 36)
        putInt(40, dataSize)
        return header + pcmBytes
    }
}
