package br.com.movva.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.movva.auth.domain.AuthRepository
import br.com.movva.core.domain.Falha
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

class LoginViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChanged(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null) }
    }

    fun onPasswordChanged(password: String) {
        _uiState.update { it.copy(password = password, errorMessage = null) }
    }

    fun login(onSuccess: () -> Unit) {
        val current = _uiState.value
        if (current.email.isBlank() || current.password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Informe e-mail e senha") }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            authRepository.login(current.email.trim(), current.password)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    onSuccess()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = mapErrorToMessage(error),
                        )
                    }
                }
        }
    }

    // As exceções já chegam traduzidas pelo repositório (Falha), cada uma com sua mensagem.
    private fun mapErrorToMessage(error: Throwable): String = when (error) {
        is Falha.CredenciaisInvalidas -> "E-mail ou senha inválidos"
        is Falha.SemConexao -> "Sem conexão com a internet. Verifique sua rede e tente novamente"
        is Falha.RespostaInvalida -> "O servidor está com problemas. Tente novamente em alguns minutos"
        else -> "Não foi possível entrar. Tente novamente"
    }
}
