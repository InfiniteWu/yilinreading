package top.jorinedu.yilinreading.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.jorinedu.yilinreading.core.data.AuthRepository
import top.jorinedu.yilinreading.core.network.AuthApi
import top.jorinedu.yilinreading.core.network.LoginOutcome

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

class LoginViewModel(
    private val authApi: AuthApi,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onUsernameChange(value: String) {
        _state.update { it.copy(username = value, error = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update { it.copy(password = value, error = null) }
    }

    fun submit() {
        val current = _state.value
        if (current.loading) return
        if (current.username.isBlank() || current.password.isBlank()) {
            _state.update { it.copy(error = "请输入用户名和密码") }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val outcome = authApi.login(current.username, current.password)) {
                is LoginOutcome.Success -> {
                    authRepository.setToken(outcome.token)
                    _state.update { it.copy(loading = false, done = true) }
                }
                is LoginOutcome.Failure -> {
                    _state.update { it.copy(loading = false, error = outcome.message) }
                }
            }
        }
    }
}
