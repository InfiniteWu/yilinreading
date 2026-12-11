package top.jorinedu.yilinreading.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.jorinedu.yilinreading.core.data.BookContentRepository
import top.jorinedu.yilinreading.core.data.ManifestRepository
import top.jorinedu.yilinreading.core.data.ManifestState
import top.jorinedu.yilinreading.core.model.Book
import top.jorinedu.yilinreading.core.model.BookUnit

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(val book: Book, val units: List<BookUnit>) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

class HomeViewModel(
    private val bookId: String,
    private val manifestRepository: ManifestRepository,
    private val contentRepository: BookContentRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (manifestRepository.state.value is ManifestState.Loading) {
                manifestRepository.load()
            }
            val book = (manifestRepository.state.value as? ManifestState.Ready)
                ?.books
                ?.firstOrNull { it.id == bookId }
            if (book == null) {
                _state.value = HomeUiState.Error("找不到书籍 $bookId")
                return@launch
            }
            contentRepository.content(book)
                .onSuccess { content -> _state.value = HomeUiState.Ready(book, content.units) }
                .onFailure { error -> _state.value = HomeUiState.Error(error.message ?: "课文加载失败") }
        }
    }

    fun retry() {
        viewModelScope.launch {
            _state.value = HomeUiState.Loading
            val book = (manifestRepository.state.value as? ManifestState.Ready)
                ?.books
                ?.firstOrNull { it.id == bookId }
            if (book == null) {
                _state.value = HomeUiState.Error("找不到书籍 $bookId")
                return@launch
            }
            contentRepository.content(book)
                .onSuccess { content -> _state.value = HomeUiState.Ready(book, content.units) }
                .onFailure { error -> _state.value = HomeUiState.Error(error.message ?: "课文加载失败") }
        }
    }
}
