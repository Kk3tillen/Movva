package br.com.movva.core.network

import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.StatusEnvio
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.exceptions.SupabaseEncodingException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/**
 * Traduz o que o supabase-kt/Ktor lança para uma [Falha] do domínio.
 *
 * - [HttpRequestException], timeouts e [IOException]: a requisição nem chegou/voltou → [Falha.SemConexao]
 * - [RestException] (inclui PostgrestRestException): o servidor respondeu com erro HTTP → [Falha.RespostaInvalida]
 * - erro ao ler o JSON da resposta → [Falha.RespostaInvalida]
 */
fun Throwable.paraFalha(): Falha = when (this) {
    is CancellationException -> throw this
    is Falha -> this
    is HttpRequestException,
    is HttpRequestTimeoutException,
    is ConnectTimeoutException,
    is SocketTimeoutException,
    is IOException -> Falha.SemConexao()
    is RestException -> Falha.RespostaInvalida(statusCode)
    is SerializationException,
    is SupabaseEncodingException -> Falha.RespostaInvalida()
    else -> causaDeRede() ?: Falha.Desconhecida()
}

// Algumas falhas de rede chegam embrulhadas (ex.: IllegalStateException com a IOException como causa).
private fun Throwable.causaDeRede(): Falha? {
    var atual = cause
    var profundidade = 0
    while (atual != null && atual !== this && profundidade < 5) {
        if (atual is CancellationException) return null
        val traduzida = atual.paraFalha()
        if (traduzida !is Falha.Desconhecida) return traduzida
        atual = atual.cause
        profundidade++
    }
    return null
}

/**
 * Executa [bloco] e devolve [Result], convertendo qualquer erro em [Falha]
 * (cancelamento de coroutine continua sendo propagado).
 */
inline fun <T> tentar(bloco: () -> T): Result<T> =
    try {
        Result.success(bloco())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.paraFalha())
    }

/**
 * Executa um envio ao servidor de algo que JÁ foi salvo no aparelho.
 * Se falhar, o dado fica pendente (sincronizado = 0) e é reenviado com upsert na próxima carga.
 */
inline fun enviarOuDeixarPendente(bloco: () -> Unit): StatusEnvio =
    try {
        bloco()
        StatusEnvio.Enviado
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        StatusEnvio.Pendente(e.paraFalha())
    }
