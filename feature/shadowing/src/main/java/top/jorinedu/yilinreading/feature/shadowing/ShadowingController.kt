package top.jorinedu.yilinreading.feature.shadowing

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import top.jorinedu.yilinreading.core.data.AuthRepository
import top.jorinedu.yilinreading.core.model.ScoreResult
import top.jorinedu.yilinreading.core.network.ScoreApi
import top.jorinedu.yilinreading.core.network.ScoreOutcome
import top.jorinedu.yilinreading.media.AudioPlayerController
import top.jorinedu.yilinreading.media.VoiceRecorder

enum class ShadowingPlayback { None, Original, Mine }

data class ShadowingUiState(
    val visible: Boolean = false,
    val lineText: String = "",
    /** 当前句子的逐句音素（含 "|" 词边界），用于面板中按词分组展示。 */
    val phonemes: List<String> = emptyList(),
    val isRecording: Boolean = false,
    val amplitude: Float = 0f,
    val hasRecording: Boolean = false,
    val silent: Boolean = false,
    val playing: ShadowingPlayback = ShadowingPlayback.None,
    val scoring: Boolean = false,
    val score: ScoreResult? = null,
    val error: String? = null,
)

/**
 * 跟读面板的状态机：录音 → 静音检测 → 回放/对比 → 评分。
 *
 * 录音：AudioRecord 16 kHz 单声道 PCM，停止时做峰值归一化，输出 WAV/RAW；
 * 总录音时长上限 60 秒（与网页端/评分口径一致）。
 */
class ShadowingController(
    private val context: Context,
    private val recorder: VoiceRecorder,
    private val player: AudioPlayerController,
    private val scoreApi: ScoreApi,
    private val authRepository: AuthRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ShadowingUiState())
    val state: StateFlow<ShadowingUiState> = _state.asStateFlow()

    private var original: Uri? = null
    private var recordFile: File? = null
    private var recordKey: String? = null
    private var amplitudeJob: Job? = null
    private var playJob: Job? = null
    private var scoreJob: Job? = null

    /** 每次开始/取消录音递增，用于丢弃已被新会话取代的异步收尾结果。 */
    private var recordingGeneration = 0

    fun open(lineText: String, originalUri: Uri, key: String, phonemes: List<String> = emptyList()) {
        stopEverything()
        recordKey = key
        original = originalUri
        recordFile = recordFileFor(key).takeIf { it.exists() }
        _state.value = ShadowingUiState(
            visible = true,
            lineText = lineText,
            phonemes = phonemes,
            hasRecording = recordFile != null,
        )
    }

    fun close() {
        stopEverything()
        _state.value = ShadowingUiState()
    }

    fun toggleRecording() {
        if (_state.value.isRecording) stopRecording() else startRecording()
    }

    fun playOriginal() = play(original, ShadowingPlayback.Original)

    fun playMine() = play(recordFile?.let { Uri.fromFile(it) }, ShadowingPlayback.Mine)

    fun compare() {
        val originalUri = original ?: return
        val mine = recordFile ?: return
        playJob?.cancel()
        _state.update { it.copy(playing = ShadowingPlayback.Original, error = null) }
        playJob = scope.launch {
            try {
                withTimeoutOrNull(60_000) {
                    runCatching { player.playAndWait(originalUri) }
                    delay(300)
                    _state.update { it.copy(playing = ShadowingPlayback.Mine) }
                    runCatching { player.playAndWait(Uri.fromFile(mine)) }
                }
            } finally {
                _state.update { it.copy(playing = ShadowingPlayback.None) }
            }
        }
    }

    fun score() {
        val wav = recordFile?.takeIf { it.exists() } ?: return
        val key = recordKey ?: return
        val rawFile = rawFileFor(key).takeIf { it.exists() } ?: wav
        scoreJob?.cancel()
        _state.update { it.copy(scoring = true, error = null, score = null) }
        scoreJob = scope.launch {
            val token = authRepository.currentToken()
            if (token.isNullOrBlank()) {
                _state.update {
                    it.copy(
                        scoring = false,
                        error = "评分需要登录：请先登录后再使用 AI 智能分析",
                    )
                }
                return@launch
            }
            val bytes = withContext(Dispatchers.IO) { runCatching { rawFile.readBytes() }.getOrNull() }
            if (bytes == null) {
                _state.update { it.copy(scoring = false, error = "读取录音失败，请重录") }
                return@launch
            }
            when (val outcome = scoreApi.score(bytes, _state.value.lineText, token)) {
                is ScoreOutcome.Success -> {
                    _state.update { it.copy(scoring = false, score = outcome.result) }
                }
                ScoreOutcome.LoginRequired -> {
                    _state.update { it.copy(scoring = false, error = "登录已过期，请重新登录") }
                }
                is ScoreOutcome.Failure -> {
                    _state.update { it.copy(scoring = false, error = outcome.message) }
                }
            }
        }
    }

    private fun startRecording() {
        val key = recordKey ?: return
        recordingGeneration += 1
        playJob?.cancel()
        player.stop()
        val file = recordFileFor(key)
        if (!recorder.start(file)) {
            _state.update { it.copy(error = "无法启动录音，请检查麦克风权限") }
            return
        }
        recordFile = null
        _state.update {
            it.copy(
                playing = ShadowingPlayback.None,
                isRecording = true,
                amplitude = 0f,
                hasRecording = false,
                silent = false,
                score = null,
                error = null,
            )
        }
        amplitudeJob = scope.launch {
            recorder.amplitude.collect { value -> _state.update { it.copy(amplitude = value) } }
        }
    }

    private fun stopRecording() {
        amplitudeJob?.cancel()
        amplitudeJob = null
        _state.update { it.copy(isRecording = false, amplitude = 0f, playing = ShadowingPlayback.None) }
        val key = recordKey
        val generation = recordingGeneration
        // 停止收尾包含等待采集协程退出与 IO 后处理，放到协程里执行，避免阻塞主线程。
        scope.launch {
            val metrics = recorder.stop()
            if (generation != recordingGeneration) return@launch
            if (metrics == null) {
                _state.update { it.copy(error = "录音失败，请重试") }
                return@launch
            }
            if (key == null) return@launch
            val file = recordFileFor(key)
            if (!metrics.hasVoice) {
                file.delete()
                _state.update {
                    it.copy(
                        hasRecording = false,
                        silent = true,
                        error = "没有检测到有效人声（需要读满 0.35 秒），请重新录音",
                    )
                }
                return@launch
            }
            recordFile = file.takeIf { it.exists() }
            _state.update { it.copy(hasRecording = recordFile != null, silent = false, error = null) }
        }
    }

    private fun play(uri: Uri?, target: ShadowingPlayback) {
        if (uri == null) return
        playJob?.cancel()
        _state.update { it.copy(playing = target, error = null) }
        playJob = scope.launch {
            try {
                withTimeoutOrNull(60_000) { runCatching { player.playAndWait(uri) } }
            } finally {
                _state.update { it.copy(playing = ShadowingPlayback.None) }
            }
        }
    }

    private fun stopEverything() {
        recordingGeneration += 1
        amplitudeJob?.cancel()
        amplitudeJob = null
        if (_state.value.isRecording) recorder.cancel()
        playJob?.cancel()
        playJob = null
        scoreJob?.cancel()
        scoreJob = null
        recorder.cancel()
        player.stop()
    }

    private fun recordFileFor(key: String): File =
        File(recordDir(), "${key.replace('/', '_').replace(':', '_')}.wav")

    private fun rawFileFor(key: String): File =
        File(recordDir(), "${key.replace('/', '_').replace(':', '_')}.raw")

    private fun recordDir(): File = File(context.cacheDir, "shadowing").apply { mkdirs() }
}
