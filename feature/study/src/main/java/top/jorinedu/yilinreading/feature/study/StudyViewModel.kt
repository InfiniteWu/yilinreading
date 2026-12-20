package top.jorinedu.yilinreading.feature.study

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.jorinedu.yilinreading.core.data.BookContentRepository
import top.jorinedu.yilinreading.core.data.DisplaySettings
import top.jorinedu.yilinreading.core.data.ManifestRepository
import top.jorinedu.yilinreading.core.data.ManifestState
import top.jorinedu.yilinreading.core.data.SettingsRepository
import top.jorinedu.yilinreading.core.model.Book
import top.jorinedu.yilinreading.core.model.BookUnit
import top.jorinedu.yilinreading.core.model.Line
import top.jorinedu.yilinreading.core.model.Part
import top.jorinedu.yilinreading.core.model.Section
import top.jorinedu.yilinreading.core.model.Word
import top.jorinedu.yilinreading.feature.shadowing.ShadowingController
import top.jorinedu.yilinreading.feature.shadowing.ShadowingUiState
import top.jorinedu.yilinreading.media.AudioPlayerController

const val WORDS_SECTION = "words"

/** 句与句之间的停顿（连续播放 / 循环时插入）。 */
const val INTER_SENTENCE_GAP_MS = 500L

enum class WordLoopMode { None, PlayAll, Dictation }

data class StudyUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val bookTitle: String = "",
    val unitTitle: String = "",
    val unitTitleCn: String = "",
    val sections: List<Section> = emptyList(),
    val selectedSection: String = "",
    val parts: List<Part> = emptyList(),
    val selectedPartId: String? = null,
    val lines: List<Line> = emptyList(),
    val words: List<Word> = emptyList(),
    val settings: DisplaySettings = DisplaySettings(),
    val currentLine: Int = 0,
    val isPlaying: Boolean = false,
    val sequenceActive: Boolean = false,
    val positionMs: Long = 0L,
    val partDurationMs: Long = 0L,
    val wordSheet: Word? = null,
    val wordPlayIndex: Int? = null,
    val wordLoopMode: WordLoopMode = WordLoopMode.None,
) {
    val isWordsTab: Boolean get() = selectedSection == WORDS_SECTION
    val wordLoopActive: Boolean get() = wordLoopMode != WordLoopMode.None
}

class StudyViewModel(
    private val bookId: String,
    private val unitNo: Int,
    private val manifestRepository: ManifestRepository,
    private val contentRepository: BookContentRepository,
    private val settingsRepository: SettingsRepository,
    private val audioPlayer: AudioPlayerController,
    private val shadowing: ShadowingController,
) : ViewModel() {

    private val _state = MutableStateFlow(StudyUiState())
    val state: StateFlow<StudyUiState> = _state.asStateFlow()

    val shadowingState: StateFlow<ShadowingUiState> = shadowing.state

    private var book: Book? = null
    private var unit: BookUnit? = null
    private var phonemes: Map<String, List<String>> = emptyMap()
    private var currentPart: Part? = null
    private var sequenceJob: Job? = null
    private var sequenceToken = 0
    private var wordJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            audioPlayer.state.collect { playerState ->
                _state.update { it.copy(isPlaying = playerState.isPlaying, positionMs = playerState.positionMs) }
            }
        }
        load()
    }

    private fun load() {
        viewModelScope.launch {
            if (manifestRepository.state.value is ManifestState.Loading) manifestRepository.load()
            val loadedBook = (manifestRepository.state.value as? ManifestState.Ready)
                ?.books
                ?.firstOrNull { it.id == bookId }
            if (loadedBook == null) {
                _state.update { it.copy(loading = false, error = "找不到书籍 $bookId") }
                return@launch
            }
            book = loadedBook
            // 逐句音素表按音频相对路径索引；与内容一起预加载，打开跟读面板时无需等待网络。
            phonemes = contentRepository.phonemes(loadedBook)
            val content = contentRepository.content(loadedBook).getOrElse { error ->
                _state.update { it.copy(loading = false, error = error.message ?: "课文加载失败") }
                return@launch
            }
            val loadedUnit = content.units.firstOrNull { it.no == unitNo }
            if (loadedUnit == null) {
                _state.update { it.copy(loading = false, error = "找不到 Unit $unitNo") }
                return@launch
            }
            unit = loadedUnit
            _state.update {
                it.copy(
                    loading = false,
                    bookTitle = loadedBook.title,
                    unitTitle = loadedUnit.title,
                    unitTitleCn = loadedUnit.titleCn,
                    sections = content.sections,
                    words = loadedUnit.words,
                )
            }
            val initialSection = content.sections.firstOrNull { section ->
                section.id != WORDS_SECTION && loadedUnit.parts.any { it.section == section.id }
            } ?: content.sections.firstOrNull()
            if (initialSection != null) selectSection(initialSection.id)
        }
    }

    fun selectSection(sectionId: String) {
        stopWordLoop()
        cancelSequence(stopPlayer = true)
        val loadedUnit = unit ?: return
        val sectionParts = if (sectionId == WORDS_SECTION) {
            emptyList()
        } else {
            loadedUnit.parts.filter { it.section == sectionId }
        }
        val first = sectionParts.firstOrNull()
        currentPart = first
        _state.update {
            it.copy(
                selectedSection = sectionId,
                parts = sectionParts,
                selectedPartId = first?.id,
                lines = first?.lines.orEmpty(),
                partDurationMs = ((first?.duration ?: 0.0) * 1000).toLong(),
                currentLine = 0,
                positionMs = 0L,
            )
        }
    }

    fun selectPart(partId: String) {
        val part = _state.value.parts.firstOrNull { it.id == partId } ?: return
        cancelSequence(stopPlayer = true)
        currentPart = part
        _state.update {
            it.copy(
                selectedPartId = part.id,
                lines = part.lines,
                partDurationMs = (part.duration * 1000).toLong(),
                currentLine = 0,
                positionMs = 0L,
            )
        }
    }

    /** 点句：只播这一句，播完即停。 */
    fun onLineClick(index: Int) {
        startSequence(start = index, singleShot = true)
    }

    /**
     * 播放/暂停。
     *
     * 暂停时必须把连播循环一起停掉：否则协程还在 await「本句播完」，
     * `sequenceActive` 保持 true，按钮就会一直显示成暂停。
     */
    fun onPlayPause() {
        val part = currentPart ?: return
        if (part.lines.isEmpty()) return
        if (_state.value.isPlaying || _state.value.sequenceActive) {
            cancelSequence(stopPlayer = false)
        } else {
            startSequence(start = _state.value.currentLine, singleShot = false)
        }
    }

    fun onNext() = step(1)

    fun onPrev() = step(-1)

    private fun step(delta: Int) {
        val part = currentPart ?: return
        if (part.lines.isEmpty()) return
        val target = (_state.value.currentLine + delta).coerceIn(0, part.lines.lastIndex)
        // 连播过程中切句保持连播；空闲时切句只播这一句。
        startSequence(start = target, singleShot = !_state.value.sequenceActive)
    }

    /** 进度条按网页版语义：pos = line.start + 当前音频内位置，再除以整篇时长。 */
    fun onSeek(fraction: Float) {
        val part = currentPart ?: return
        if (part.lines.isEmpty() || part.duration <= 0.0) return
        cancelSequence(stopPlayer = false)
        val targetMs = (fraction.coerceIn(0f, 1f) * part.duration * 1000).toLong()
        val index = part.lines.indexOfLast { it.start * 1000 <= targetMs }.coerceAtLeast(0)
        val offsetMs = (targetMs - (part.lines[index].start * 1000)).toLong().coerceAtLeast(0L)
        _state.update { it.copy(currentLine = index) }
        audioPlayer.playOne(uriFor(part.lines[index].audio))
        audioPlayer.seekTo(offsetMs)
    }

    /**
     * 逐句播放循环：每句播完等 [INTER_SENTENCE_GAP_MS] 再播下一句。
     *
     * - singleShot：只播一句（点句、上一句/下一句）
     * - loopMode 0：播到本篇结尾停；1：整篇循环；2：单句循环
     */
    private fun startSequence(start: Int, singleShot: Boolean) {
        val part = currentPart ?: return
        if (part.lines.isEmpty()) return
        sequenceJob?.cancel()
        val token = ++sequenceToken
        val uris = part.lines.map { uriFor(it.audio) }
        val loopMode = _state.value.settings.loopMode

        _state.update { it.copy(sequenceActive = true) }
        sequenceJob = viewModelScope.launch {
            try {
                var index = start.coerceIn(0, part.lines.lastIndex)
                while (isActive && token == sequenceToken) {
                    _state.update { it.copy(currentLine = index) }
                    try {
                        audioPlayer.playAndWait(uris[index])
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // 单句播放失败（文件损坏/缺失等）：结束本轮连播并复位状态。
                        break
                    }
                    if (singleShot || !isActive || token != sequenceToken) break

                    delay(INTER_SENTENCE_GAP_MS)
                    if (!isActive || token != sequenceToken) break

                    when (loopMode) {
                        2 -> Unit // 单句循环：index 不变
                        1 -> index = (index + 1) % part.lines.size
                        else -> {
                            index += 1
                            if (index > part.lines.lastIndex) break
                        }
                    }
                }
            } finally {
                if (token == sequenceToken) {
                    _state.update { it.copy(sequenceActive = false) }
                }
            }
        }
    }

    private fun cancelSequence(stopPlayer: Boolean) {
        sequenceToken += 1
        sequenceJob?.cancel()
        sequenceJob = null
        _state.update { it.copy(sequenceActive = false) }
        if (stopPlayer) audioPlayer.stop() else audioPlayer.pause()
    }

    fun cycleLoopMode() {
        viewModelScope.launch {
            val next = (_state.value.settings.loopMode + 1) % 3
            settingsRepository.setLoopMode(next)
        }
    }

    fun toggleShowCn() {
        viewModelScope.launch { settingsRepository.setShowCn(!_state.value.settings.showCn) }
    }

    fun cycleMaskMode() {
        viewModelScope.launch { settingsRepository.setMaskMode((_state.value.settings.maskMode + 1) % 4) }
    }

    fun cycleFontScale() {
        viewModelScope.launch { settingsRepository.setFontScale((_state.value.settings.fontScale + 1) % 3) }
    }

    fun playWord(index: Int) {
        val word = _state.value.words.getOrNull(index) ?: return
        stopWordLoop()
        cancelSequence(stopPlayer = true)
        audioPlayer.playOne(uriFor(word.audio))
    }

    /** 播放生词例句音频（与单词发音分开）。 */
    fun playWordExample(word: Word) {
        stopWordLoop()
        cancelSequence(stopPlayer = true)
        if (word.exampleAudio.isBlank()) return
        audioPlayer.playOne(uriFor(word.exampleAudio))
    }

    fun onWordClick(word: Word) {
        _state.update { it.copy(wordSheet = word) }
    }

    fun dismissWordSheet() {
        _state.update { it.copy(wordSheet = null) }
    }

    fun toggleWordPlayAll() {
        if (_state.value.wordLoopMode == WordLoopMode.PlayAll) stopWordLoop() else startWordLoop(WordLoopMode.PlayAll)
    }

    fun toggleDictation() {
        if (_state.value.wordLoopMode == WordLoopMode.Dictation) stopWordLoop() else startWordLoop(WordLoopMode.Dictation)
    }

    private fun startWordLoop(mode: WordLoopMode) {
        wordJob?.cancel()
        cancelSequence(stopPlayer = true)
        val words = _state.value.words
        if (words.isEmpty()) return
        _state.update { it.copy(wordLoopMode = mode, wordPlayIndex = 0) }
        wordJob = viewModelScope.launch {
            for ((index, word) in words.withIndex()) {
                if (!isActive) return@launch
                _state.update { it.copy(wordPlayIndex = index) }
                runCatching { audioPlayer.playAndWait(uriFor(word.audio)) }
                delay(if (mode == WordLoopMode.Dictation) 4000L else 600L)
            }
            _state.update { it.copy(wordLoopMode = WordLoopMode.None, wordPlayIndex = null) }
        }
    }

    fun stopWordLoop() {
        val wasActive = _state.value.wordLoopMode != WordLoopMode.None
        wordJob?.cancel()
        wordJob = null
        _state.update { it.copy(wordLoopMode = WordLoopMode.None, wordPlayIndex = null) }
        // 停止生词循环时同步停止正在播放的生词音频。
        if (wasActive) audioPlayer.stop()
    }

    fun openShadowing(index: Int) {
        val part = currentPart ?: return
        val line = part.lines.getOrNull(index) ?: return
        cancelSequence(stopPlayer = true)
        shadowing.open(
            lineText = line.en,
            originalUri = uriFor(line.audio),
            key = line.audio,
            phonemes = phonemes[line.audio].orEmpty(),
        )
    }

    fun closeShadowing() = shadowing.close()

    fun toggleShadowingRecording() = shadowing.toggleRecording()

    fun playShadowingOriginal() = shadowing.playOriginal()

    fun playShadowingMine() = shadowing.playMine()

    fun compareShadowing() = shadowing.compare()

    fun scoreShadowing() = shadowing.score()

    override fun onCleared() {
        wordJob?.cancel()
        sequenceJob?.cancel()
        shadowing.close()
        audioPlayer.stop()
        super.onCleared()
    }

    private fun uriFor(relativePath: String): Uri =
        Uri.fromFile(contentRepository.audioFile(bookId, relativePath))
}
