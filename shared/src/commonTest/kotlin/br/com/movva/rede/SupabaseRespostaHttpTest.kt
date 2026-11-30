package br.com.movva.rede

import br.com.movva.components.treino.FakeTreinoLocalDataSource
import br.com.movva.components.treino.data.TreinoRemoteDataSourceImpl
import br.com.movva.components.treino.data.TreinoRepositoryImpl
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.avisoDeCache
import br.com.movva.core.network.paraFalha
import br.com.movva.core.util.dataDeHojeIso
import br.com.movva.feature.checkin.FakeAuthRepository
import br.com.movva.feature.checkin.FakeCheckInLocalDataSource
import br.com.movva.feature.checkin.FakeCheckInRemoteDataSource
import br.com.movva.feature.checkin.data.CheckInRepositoryImpl
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Usa o data source REAL (supabase-kt + Ktor) com um MockEngine no lugar da rede:
 * garante que uma resposta 500 e uma queda de conexão viram falhas diferentes, sem crash.
 */
class SupabaseRespostaHttpTest {

    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun cliente(responder: MockRequestHandler): SupabaseClient =
        createSupabaseClient("https://teste.supabase.co", "chave-de-teste") {
            httpEngine = MockEngine(responder)
            install(Postgrest)
        }

    private val responde500: MockRequestHandler = {
        respond("""{"message":"internal error","code":"XX000"}""", HttpStatusCode.InternalServerError, json)
    }

    private val semRede: MockRequestHandler = { throw IOException("Unable to resolve host \"teste.supabase.co\"") }

    private val respondeLixo: MockRequestHandler = {
        respond("<html>Bad Gateway</html>", HttpStatusCode.OK, json)
    }

    private suspend fun falhaDe(responder: MockRequestHandler): Falha {
        val remoto = TreinoRemoteDataSourceImpl(cliente(responder))
        try {
            remoto.getTreinos("user-1")
        } catch (e: Exception) {
            return e.paraFalha()
        }
        fail("era esperada uma exceção")
    }

    @Test
    fun resposta500_viraRespostaInvalidaComOCodigo() = runTest {
        val falha = assertIs<Falha.RespostaInvalida>(falhaDe(responde500))
        assertEquals(500, falha.codigoHttp)
    }

    @Test
    fun quedaDeConexao_viraSemConexao() = runTest {
        assertIs<Falha.SemConexao>(falhaDe(semRede))
    }

    @Test
    fun corpoQueNaoEJson_viraRespostaInvalida() = runTest {
        assertIs<Falha.RespostaInvalida>(falhaDe(respondeLixo))
    }

    private fun repositorio(responder: MockRequestHandler, local: FakeTreinoLocalDataSource) =
        TreinoRepositoryImpl(
            TreinoRemoteDataSourceImpl(cliente(responder)),
            local,
            FakeAuthRepository(),
            CheckInRepositoryImpl(FakeCheckInRemoteDataSource(), FakeCheckInLocalDataSource(), FakeAuthRepository()),
        )

    @Test
    fun listaSemCache_mostraMensagensDiferentesPara500ESemRede() = runTest {
        val com500 = repositorio(responde500, FakeTreinoLocalDataSource()).getTreinos().toList().last()
        val offline = repositorio(semRede, FakeTreinoLocalDataSource()).getTreinos().toList().last()

        val erro500 = assertIs<TreinosResultado.Erro>(com500).mensagem
        val erroOffline = assertIs<TreinosResultado.Erro>(offline).mensagem
        assertEquals(Falha.RespostaInvalida().mensagem, erro500)
        assertEquals(Falha.SemConexao().mensagem, erroOffline)
        assertNotEquals(erro500, erroOffline)
    }

    @Test
    fun listaComCache_abreSemRedeComOUltimoConteudoEOAviso() = runTest {
        val local = FakeTreinoLocalDataSource()
        local.salvar("user-1", Treino("t1", "Corrida", "Cardio", 30, dataDeHojeIso(), null), sincronizado = true)

        val ultima = repositorio(semRede, local).getTreinos().toList().last()

        val sucesso = assertIs<TreinosResultado.Sucesso>(ultima)
        assertEquals(listOf("t1"), sucesso.treinos.map { it.id })
        assertTrue(sucesso.desatualizado)
        assertEquals(Falha.SemConexao().avisoDeCache(), sucesso.aviso)
    }
}
