package br.com.movva.rede

import br.com.movva.components.dieta.FakeDietaLocalDataSource
import br.com.movva.components.dieta.FakeDietaRemoteDataSource
import br.com.movva.components.dieta.data.DietaRepositoryImpl
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.treino.FakeTreinoLocalDataSource
import br.com.movva.components.treino.FakeTreinoRemoteDataSource
import br.com.movva.components.treino.data.TreinoRepositoryImpl
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Serie
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.StatusEnvio
import br.com.movva.core.domain.aviso
import br.com.movva.core.domain.avisoDeCache
import br.com.movva.core.network.paraFalha
import br.com.movva.core.util.dataDeHojeIso
import br.com.movva.fakes.erroRespostaInvalida
import br.com.movva.fakes.erroSemConexao
import br.com.movva.feature.checkin.FakeAuthRepository
import br.com.movva.feature.checkin.FakeCheckInLocalDataSource
import br.com.movva.feature.checkin.FakeCheckInRemoteDataSource
import br.com.movva.feature.checkin.data.CheckInRepositoryImpl
import br.com.movva.feature.checkin.domain.CheckIn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Cada falha de rede, simulada com um dublê do data source, chega à camada de cima
 * como uma [Falha] do domínio com mensagem própria — nunca como o texto da exceção.
 */
class FalhasDeRedeTest {

    // ---------- tradução de exceções ----------

    @Test
    fun paraFalha_traduzCadaTipoDeErro() {
        assertIs<Falha.SemConexao>(IOException("Unable to resolve host").paraFalha())
        assertIs<Falha.RespostaInvalida>(SerializationException("json").paraFalha())
        assertIs<Falha.Desconhecida>(IllegalStateException("bug").paraFalha())
        // IOException embrulhada em outra exceção continua sendo falta de conexão
        assertIs<Falha.SemConexao>(IllegalStateException("x", IOException("timeout")).paraFalha())
        // uma Falha já traduzida passa direto
        val falha = Falha.CredenciaisInvalidas()
        assertEquals(falha, falha.paraFalha())
    }

    @Test
    fun semConexaoERespostaInvalida_temMensagensDiferentes() {
        assertNotEquals(Falha.SemConexao().mensagem, Falha.RespostaInvalida(500).mensagem)
        assertNotEquals(Falha.SemConexao().avisoDeCache(), Falha.RespostaInvalida(500).avisoDeCache())
        assertNotEquals(
            StatusEnvio.Pendente(Falha.SemConexao()).aviso,
            StatusEnvio.Pendente(Falha.RespostaInvalida(500)).aviso,
        )
    }

    // ---------- treinos ----------

    private fun checkInRepo(remoto: FakeCheckInRemoteDataSource = FakeCheckInRemoteDataSource()) =
        CheckInRepositoryImpl(remoto, FakeCheckInLocalDataSource(), FakeAuthRepository())

    private fun treino(id: String) = Treino(id, "Treino $id", "Força", 40, dataDeHojeIso(), null)

    private fun exercicio(id: String) = Exercicio(
        id = id,
        nome = "Supino",
        seriesPlanejadas = 3,
        repsPlanejadas = 10,
        cargaPlanejadaKg = 30.0,
        series = listOf(Serie(1, 10, 30.0, true)),
    )

    @Test
    fun getTreinos_semCache_semConexaoERespostaInvalidaDaoMensagensDiferentes() = runTest {
        val semRede = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoLer = true, erro = ::erroSemConexao),
            FakeTreinoLocalDataSource(), FakeAuthRepository(), checkInRepo(),
        ).getTreinos().toList().last()
        val servidorRuim = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoLer = true, erro = ::erroRespostaInvalida),
            FakeTreinoLocalDataSource(), FakeAuthRepository(), checkInRepo(),
        ).getTreinos().toList().last()

        assertEquals(Falha.SemConexao().mensagem, assertIs<TreinosResultado.Erro>(semRede).mensagem)
        assertEquals(Falha.RespostaInvalida().mensagem, assertIs<TreinosResultado.Erro>(servidorRuim).mensagem)
    }

    @Test
    fun getTreinos_comCache_respostaInvalidaMarcaDesatualizadoComAvisoDoServidor() = runTest {
        val local = FakeTreinoLocalDataSource()
        local.salvar("user-1", treino("t1"), sincronizado = true)
        val repositorio = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoLer = true, erro = ::erroRespostaInvalida),
            local, FakeAuthRepository(), checkInRepo(),
        )

        val ultima = assertIs<TreinosResultado.Sucesso>(repositorio.getTreinos().toList().last())

        assertEquals(listOf("t1"), ultima.treinos.map { it.id })
        assertTrue(ultima.desatualizado)
        assertEquals(Falha.RespostaInvalida().avisoDeCache(), ultima.aviso)
    }

    @Test
    fun getTreinos_comConexao_naoMarcaDesatualizado() = runTest {
        val remoto = FakeTreinoRemoteDataSource().apply { inseridos.add(treino("t1")) }
        val repositorio = TreinoRepositoryImpl(remoto, FakeTreinoLocalDataSource(), FakeAuthRepository(), checkInRepo())

        val ultima = assertIs<TreinosResultado.Sucesso>(repositorio.getTreinos().toList().last())

        assertFalse(ultima.desatualizado)
        assertNull(ultima.aviso)
    }

    @Test
    fun salvarTreino_semConexao_ficaNoAparelhoEAvisaQueSeraEnviadoDepois() = runTest {
        val local = FakeTreinoLocalDataSource()
        val repositorio = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoEnviar = true),
            local, FakeAuthRepository(), checkInRepo(),
        )

        val status = repositorio.salvar("Pernas", "Força", 50, null, listOf(exercicio("e1"))).getOrThrow()

        val pendente = assertIs<StatusEnvio.Pendente>(status)
        assertIs<Falha.SemConexao>(pendente.falha)
        assertEquals("Sem conexão: salvo no aparelho, será enviado depois.", pendente.aviso)
        assertEquals(1, local.getTreinos("user-1").size)
        assertEquals(1, local.getNaoSincronizados("user-1").size)
    }

    @Test
    fun reenvio_usaUpsertENaoDuplicaOTreino() = runTest {
        val local = FakeTreinoLocalDataSource()
        val remoto = FakeTreinoRemoteDataSource()
        // o treino já chegou ao servidor, mas o aparelho não chegou a marcar como sincronizado
        remoto.inseridos.add(treino("t1"))
        local.salvar("user-1", treino("t1"), sincronizado = false)
        val repositorio = TreinoRepositoryImpl(remoto, local, FakeAuthRepository(), checkInRepo())

        repositorio.getTreinos().toList()
        repositorio.getTreinos().toList()

        assertEquals(1, remoto.inseridos.size)
        assertEquals(1, remoto.chamadasUpsert)
        assertTrue(local.getNaoSincronizados("user-1").isEmpty())
    }

    @Test
    fun falhaNosExercicios_naoBloqueiaOsTreinos() = runTest {
        val local = FakeTreinoLocalDataSource()
        val remoto = FakeTreinoRemoteDataSource(falharExercicios = true)
        val repositorio = TreinoRepositoryImpl(remoto, local, FakeAuthRepository(), checkInRepo())

        repositorio.salvar("Costas", "Força", 45, null, listOf(exercicio("e1"))).getOrThrow()
        val ultima = assertIs<TreinosResultado.Sucesso>(repositorio.getTreinos().toList().last())

        // o treino subiu e a lista não ficou desatualizada; o exercício segue pendente
        assertEquals(1, remoto.inseridos.size)
        assertTrue(local.getNaoSincronizados("user-1").isEmpty())
        assertEquals(1, local.getExerciciosNaoSincronizados("user-1").size)
        assertFalse(ultima.desatualizado)

        // quando os exercícios voltam a funcionar, sobem sem duplicar
        remoto.falharExercicios = false
        repositorio.getTreinos().toList()
        assertTrue(local.getExerciciosNaoSincronizados("user-1").isEmpty())
        assertEquals(1, remoto.exerciciosEnviados.size)
    }

    @Test
    fun detalhe_semExerciciosNoAparelho_mostraAFalhaDeRedeCorreta() = runTest {
        val local = FakeTreinoLocalDataSource()
        local.salvar("user-1", treino("t1"), sincronizado = true)

        val semRede = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoLer = true, erro = ::erroSemConexao),
            local, FakeAuthRepository(), checkInRepo(),
        ).getTreinoDetalhe("t1")
        val servidorRuim = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoLer = true, erro = ::erroRespostaInvalida),
            local, FakeAuthRepository(), checkInRepo(),
        ).getTreinoDetalhe("t1")

        assertIs<Falha.SemConexao>(semRede.exceptionOrNull())
        assertIs<Falha.RespostaInvalida>(servidorRuim.exceptionOrNull())
    }

    @Test
    fun detalhe_comExerciciosNoAparelho_abreMesmoSemConexao() = runTest {
        val local = FakeTreinoLocalDataSource()
        local.salvar("user-1", treino("t1"), sincronizado = true)
        local.salvarExercicios("user-1", "t1", listOf(exercicio("e1")), sincronizado = true)
        val repositorio = TreinoRepositoryImpl(
            FakeTreinoRemoteDataSource(falharAoLer = true),
            local, FakeAuthRepository(), checkInRepo(),
        )

        val detalhe = repositorio.getTreinoDetalhe("t1").getOrThrow()

        assertEquals(listOf("e1"), detalhe.exercicios.map { it.id })
    }

    @Test
    fun finalizarTreino_semConexao_ficaPendente() = runTest {
        val local = FakeTreinoLocalDataSource()
        val remoto = FakeTreinoRemoteDataSource()
        val checkInRemoto = FakeCheckInRemoteDataSource()
        val repositorio = TreinoRepositoryImpl(remoto, local, FakeAuthRepository(), checkInRepo(checkInRemoto))
        repositorio.salvar("Peito", "Força", 40, null, listOf(exercicio("e1"))).getOrThrow()
        val id = local.getTreinos("user-1").first().id

        remoto.falharAoEnviar = true
        checkInRemoto.falharAoEnviar = true
        val status = repositorio.finalizarTreino(id, listOf(exercicio("e1"))).getOrThrow()

        assertIs<StatusEnvio.Pendente>(status)
        assertEquals(1, local.getExecucoesNaoSincronizadas("user-1").size)
    }

    // ---------- dietas ----------

    private fun dietaRepo(remoto: FakeDietaRemoteDataSource, local: FakeDietaLocalDataSource = FakeDietaLocalDataSource()) =
        DietaRepositoryImpl(remoto, local, FakeAuthRepository(), checkInRepo())

    @Test
    fun getDietas_semCache_semConexaoERespostaInvalidaDaoMensagensDiferentes() = runTest {
        val semRede = dietaRepo(FakeDietaRemoteDataSource(falharAoLer = true, erro = ::erroSemConexao))
            .getDietas().toList().last()
        val servidorRuim = dietaRepo(FakeDietaRemoteDataSource(falharAoLer = true, erro = ::erroRespostaInvalida))
            .getDietas().toList().last()

        assertEquals(Falha.SemConexao().mensagem, assertIs<DietasResultado.Erro>(semRede).mensagem)
        assertEquals(Falha.RespostaInvalida().mensagem, assertIs<DietasResultado.Erro>(servidorRuim).mensagem)
    }

    @Test
    fun salvarRefeicao_semConexao_ficaNoAparelhoEAvisa() = runTest {
        val local = FakeDietaLocalDataSource()
        val repositorio = dietaRepo(FakeDietaRemoteDataSource(falharAoEnviar = true), local)
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!

        val salva = repositorio.salvarRefeicao(null, "Almoço", listOf(arroz.item(100.0, null))).getOrThrow()

        assertEquals("Sem conexão: salvo no aparelho, será enviado depois.", salva.status.aviso)
        assertEquals(listOf(salva.dieta.id), local.getDietas("user-1").map { it.id })
    }

    @Test
    fun marcarFeita_comRespostaInvalida_ficaPendenteComAvisoDoServidor() = runTest {
        val local = FakeDietaLocalDataSource()
        local.salvar("user-1", Dieta("d1", "Almoço", "Arroz", dataDeHojeIso()), sincronizado = true)
        val repositorio = dietaRepo(
            FakeDietaRemoteDataSource(falharAoEnviar = true, erro = ::erroRespostaInvalida),
            local,
        )

        val status = repositorio.marcarFeitaHoje("d1", true).getOrThrow()

        assertEquals("Servidor com problemas: salvo no aparelho, será enviado depois.", status.aviso)
        assertEquals(1, local.getFeitasNaoSincronizadas("user-1").size)
    }

    // ---------- check-in ----------

    @Test
    fun marcarCheckIn_semConexao_ficaPendenteEDepoisSobeSemDuplicar() = runTest {
        val local = FakeCheckInLocalDataSource()
        val remoto = FakeCheckInRemoteDataSource(falharAoEnviar = true)
        val repositorio = CheckInRepositoryImpl(remoto, local, FakeAuthRepository())
        val hoje = dataDeHojeIso()

        assertIs<StatusEnvio.Pendente>(repositorio.marcarTreinoFeito(hoje).getOrThrow())
        assertIs<StatusEnvio.Pendente>(repositorio.marcarDietaSeguida(hoje).getOrThrow())
        assertEquals(CheckIn(hoje, treinoFeito = true, dietaSeguida = true), local.getCheckInDoDia("user-1", hoje))

        remoto.falharAoEnviar = false
        repositorio.getCheckInDeHoje()

        assertTrue(local.getNaoSincronizados("user-1").isEmpty())
        assertEquals(1, remoto.enviados.size)
    }

    @Test
    fun calendario_avisoDeCacheMudaConformeAFalha() = runTest {
        val hoje = dataDeHojeIso()
        val (ano, mes) = hoje.split("-").let { it[0].toInt() to it[1].toInt() }

        suspend fun avisoCom(erro: () -> Exception): String? {
            val local = FakeCheckInLocalDataSource()
            local.salvar("user-1", CheckIn(hoje, treinoFeito = true, dietaSeguida = false), sincronizado = true)
            val remoto = FakeCheckInRemoteDataSource(falharAoLer = true, erro = erro)
            return CheckInRepositoryImpl(remoto, local, FakeAuthRepository()).getCheckInsDoMes(ano, mes).erroRede
        }

        assertEquals(Falha.SemConexao().avisoDeCache(), avisoCom(::erroSemConexao))
        assertEquals(Falha.RespostaInvalida().avisoDeCache(), avisoCom(::erroRespostaInvalida))
    }
}
