package top.jorinedu.yilinreading.feature.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import top.jorinedu.yilinreading.core.data.AuthRepository
import top.jorinedu.yilinreading.core.data.BookAudioManager
import top.jorinedu.yilinreading.core.data.DownloadState
import top.jorinedu.yilinreading.core.data.DownloadStateResolver
import top.jorinedu.yilinreading.core.data.ManifestRepository
import top.jorinedu.yilinreading.core.data.ManifestState
import top.jorinedu.yilinreading.core.model.Book

class BookshelfViewModel(
    private val manifestRepository: ManifestRepository,
    private val audioManager: BookAudioManager,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val state: StateFlow<ManifestState> = manifestRepository.state

    val loggedIn: StateFlow<Boolean> = authRepository.token
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val downloadStates: StateFlow<Map<String, DownloadState>> = audioManager.states

    private val _openBook = MutableStateFlow<String?>(null)
    val openBook: StateFlow<String?> = _openBook.asStateFlow()

    private var pendingOpen: String? = null

    init {
        // 本地判定与网络刷新解耦：书单 load 完成后立刻进入 Checking 并读本地标记，
        // 不让 R2 书单刷新的网络往返（connect 10s / request 30s）拖慢首帧状态。
        viewModelScope.launch {
            manifestRepository.load()
            detectLocalDownloads()
        }
        // 远端书单可能换书或改变 audioBytes，刷新成功后对当前书单重新判定一次。
        viewModelScope.launch {
            if (manifestRepository.refresh()) detectLocalDownloads()
        }
        viewModelScope.launch {
            downloadStates.collect { states ->
                val pending = pendingOpen ?: return@collect
                if (states[pending] == DownloadState.Ready) {
                    pendingOpen = null
                    _openBook.value = pending
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (manifestRepository.refresh()) detectLocalDownloads()
        }
    }

    /** 已下载直接进入；否则入队下载，下载完成后自动进入（见 pendingOpen）。 */
    fun onBookClick(book: Book) {
        viewModelScope.launch {
            when (audioManager.state(book.id)) {
                DownloadState.Ready -> _openBook.value = book.id
                is DownloadState.Downloading -> pendingOpen = book.id
                else -> {
                    // Checking 只是初始化的瞬时中间态，Idle/Failed 也可能与磁盘不一致。
                    // 以 .ready 标记再确认一次，避免误触发一次无谓的全量重新下载。
                    if (audioManager.checkReady(book)) {
                        audioManager.update(book.id, DownloadState.Ready)
                        _openBook.value = book.id
                    } else {
                        pendingOpen = book.id
                        audioManager.enqueue(book)
                    }
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch { authRepository.clear() }
    }

    fun consumeOpen() {
        _openBook.value = null
    }

    /**
     * 先给所有待判定的书写入 Checking，再按本地标记写回 Ready/Idle。
     *
     * 两段在同一个协程里且第一段没有挂起点，因此 Compose 首帧只会渲染 Checking
     * （「准备中…」），不会闪现错误的「点按下载」。判定只读磁盘，不走网络。
     */
    private suspend fun detectLocalDownloads() {
        val books = (manifestRepository.state.value as? ManifestState.Ready)?.books ?: return
        books.forEach { book ->
            if (DownloadStateResolver.needsDetect(audioManager.state(book.id))) {
                audioManager.update(book.id, DownloadState.Checking)
            }
        }
        audioManager.detect(books).forEach { (id, state) -> audioManager.update(id, state) }
    }
}
