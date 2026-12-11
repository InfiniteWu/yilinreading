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
        viewModelScope.launch {
            manifestRepository.load()
            manifestRepository.refresh()
            seedReadyStates()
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
        viewModelScope.launch { manifestRepository.refresh() }
    }

    /** 已下载直接进入；否则入队下载，下载完成后自动进入（见 pendingOpen）。 */
    fun onBookClick(book: Book) {
        viewModelScope.launch {
            when (audioManager.state(book.id)) {
                DownloadState.Ready -> _openBook.value = book.id
                DownloadState.Checking, is DownloadState.Downloading -> pendingOpen = book.id
                else -> {
                    pendingOpen = book.id
                    audioManager.enqueue(book)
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

    private suspend fun seedReadyStates() {
        val books = (manifestRepository.state.value as? ManifestState.Ready)?.books ?: return
        for (book in books) {
            if (audioManager.state(book.id) is DownloadState.Idle && audioManager.checkReady(book)) {
                audioManager.update(book.id, DownloadState.Ready)
            }
        }
    }
}
