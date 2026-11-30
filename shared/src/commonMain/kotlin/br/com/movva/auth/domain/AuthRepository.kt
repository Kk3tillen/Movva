package br.com.movva.auth.domain

data class LoggedInUser(
    val id: String,
    val nome: String,
    val userTag: String,
)

interface AuthRepository {
    /** Falha com [br.com.movva.core.domain.Falha] (credenciais inválidas, sem conexão, resposta inválida). */
    suspend fun login(email: String, senha: String): Result<Unit>
    suspend fun logout()
    suspend fun currentUser(): LoggedInUser?
}
