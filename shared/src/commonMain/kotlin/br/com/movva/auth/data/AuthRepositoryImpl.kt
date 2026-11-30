package br.com.movva.auth.data

import br.com.movva.auth.domain.AuthRepository
import br.com.movva.auth.domain.LoggedInUser
import br.com.movva.core.domain.Falha
import br.com.movva.core.network.tentar
import br.com.movva.shared.db.MovvaDatabase
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthRepositoryImpl(
    private val client: SupabaseClient,
    private val database: MovvaDatabase,
) : AuthRepository {

    override suspend fun login(email: String, senha: String): Result<Unit> = tentar {
        // credenciais erradas: a RPC responde 200 com lista vazia
        val usuario = client.postgrest.rpc(
            "login_user",
            buildJsonObject {
                put("p_email", email)
                put("p_password", senha)
            }
        ).decodeList<LoginRpcResult>().firstOrNull() ?: throw Falha.CredenciaisInvalidas()

        withContext(Dispatchers.Default) {
            database.sessaoQueries.upsertSessao(
                userId = usuario.id,
                nome = usuario.name,
                userTag = usuario.userTag,
            )
        }
    }

    override suspend fun logout() {
        withContext(Dispatchers.Default) {
            database.sessaoQueries.limparSessao()
        }
    }

    override suspend fun currentUser(): LoggedInUser? = withContext(Dispatchers.Default) {
        database.sessaoQueries.selectSessao().executeAsOneOrNull()?.let {
            LoggedInUser(id = it.userId, nome = it.nome, userTag = it.userTag)
        }
    }
}

@Serializable
private data class LoginRpcResult(
    val id: String,
    val name: String,
    @SerialName("user_tag") val userTag: String,
)
