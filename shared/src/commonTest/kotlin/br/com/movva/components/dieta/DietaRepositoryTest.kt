package br.com.movva.components.dieta

import br.com.movva.components.dieta.data.DietaRepositoryImpl
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.core.util.dataDeHojeIso
import br.com.movva.feature.checkin.FakeAuthRepository
import br.com.movva.feature.checkin.FakeCheckInLocalDataSource
import br.com.movva.feature.checkin.FakeCheckInRemoteDataSource
import br.com.movva.feature.checkin.data.CheckInRepositoryImpl
import br.com.movva.feature.checkin.domain.CheckIn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.StatusEnvio
import br.com.movva.core.domain.avisoDeCache

class DietaRepositoryTest {

    @Test
    fun marcarFeitaHoje_marcaAutomaticamenteOCheckInDoDiaDaRefeicao() = runTest {
        val dietaLocal = FakeDietaLocalDataSource()
        val dietaRemoto = FakeDietaRemoteDataSource()
        val checkInLocal = FakeCheckInLocalDataSource()
        val checkInRepository = CheckInRepositoryImpl(FakeCheckInRemoteDataSource(), checkInLocal, FakeAuthRepository())
        val repositorio = DietaRepositoryImpl(dietaRemoto, dietaLocal, FakeAuthRepository(), checkInRepository)

        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val dieta = repositorio.salvarRefeicao(
            id = null,
            tipoRefeicao = "Almoço",
            itens = listOf(arroz.item(100.0, null)),
        ).getOrThrow().dieta

        val resultado = repositorio.marcarFeitaHoje(dieta.id, true)

        assertTrue(resultado.isSuccess)
        val checkIn = checkInLocal.getCheckInDoDia("user-1", dataDeHojeIso())
        assertNotNull(checkIn)
        assertEquals(true, checkIn.dietaSeguida)
    }

    @Test
    fun marcarFeitaHoje_preservaTreinoFeitoJaRegistradoParaODia() = runTest {
        val dietaLocal = FakeDietaLocalDataSource()
        val dietaRemoto = FakeDietaRemoteDataSource()
        val checkInLocal = FakeCheckInLocalDataSource()
        val hoje = dataDeHojeIso()
        checkInLocal.salvar(
            "user-1",
            CheckIn(data = hoje, treinoFeito = true, dietaSeguida = false),
            sincronizado = true
        )
        val checkInRepository = CheckInRepositoryImpl(FakeCheckInRemoteDataSource(), checkInLocal, FakeAuthRepository())
        val repositorio = DietaRepositoryImpl(dietaRemoto, dietaLocal, FakeAuthRepository(), checkInRepository)

        val frango = CatalogoAlimentos.porId("frango-grelhado")!!
        val dieta = repositorio.salvarRefeicao(
            id = null,
            tipoRefeicao = "Jantar",
            itens = listOf(frango.item(120.0, null)),
        ).getOrThrow().dieta

        repositorio.marcarFeitaHoje(dieta.id, true)

        val checkIn = checkInLocal.getCheckInDoDia("user-1", hoje)
        assertEquals(true, checkIn?.treinoFeito)
        assertEquals(true, checkIn?.dietaSeguida)
    }

    @Test
    fun getDietas_comConexao_salvaNoLocalEEmiteDados() = runTest {
        val dietaLocal = FakeDietaLocalDataSource()
        val dietaRemoto = FakeDietaRemoteDataSource()
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val dietaRemota = Dieta(
            id = "d-remota",
            tipoRefeicao = "Almoço",
            descricao = "Arroz branco cozido",
            data = dataDeHojeIso(),
            itens = listOf(arroz.item(150.0, null)),
        )
        dietaRemoto.inseridas.add(dietaRemota)
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = DietaRepositoryImpl(dietaRemoto, dietaLocal, FakeAuthRepository(), checkInRepository)

        val emissoes = repositorio.getDietas().toList()

        val ultima = assertIs<DietasResultado.Sucesso>(emissoes.last())
        assertEquals(1, ultima.dietas.size)
        assertEquals("d-remota", ultima.dietas.first().id)
        assertNotNull(dietaLocal.getDieta("user-1", "d-remota"))
    }

    @Test
    fun getDietas_semConexaoComCache_devolveCacheLocal() = runTest {
        val dietaLocal = FakeDietaLocalDataSource()
        val dietaRemoto = FakeDietaRemoteDataSource(falharAoLer = true)
        val dietaCache = Dieta(
            id = "d-cache",
            tipoRefeicao = "Café da manhã",
            descricao = "Pão e ovo",
            data = dataDeHojeIso(),
        )
        dietaLocal.salvar("user-1", dietaCache, sincronizado = true)
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = DietaRepositoryImpl(dietaRemoto, dietaLocal, FakeAuthRepository(), checkInRepository)

        val emissoes = repositorio.getDietas().toList()

        assertEquals(2, emissoes.size)
        val sucesso = assertIs<DietasResultado.Sucesso>(emissoes.last())
        assertEquals("d-cache", sucesso.dietas.first().id)
        assertTrue(sucesso.desatualizado)
        assertEquals(Falha.SemConexao().avisoDeCache(), sucesso.aviso)
    }

    @Test
    fun getDietas_semConexaoESemCache_emiteErro() = runTest {
        val dietaLocal = FakeDietaLocalDataSource()
        val dietaRemoto = FakeDietaRemoteDataSource(falharAoLer = true)
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = DietaRepositoryImpl(dietaRemoto, dietaLocal, FakeAuthRepository(), checkInRepository)

        val emissoes = repositorio.getDietas().toList()

        val erro = assertIs<DietasResultado.Erro>(emissoes.last())
        assertEquals(Falha.SemConexao().mensagem, erro.mensagem)
    }

    @Test
    fun getDietas_sincronizaRefeicoesPendentesQuandoConexaoVolta() = runTest {
        val dietaLocal = FakeDietaLocalDataSource()
        val dietaRemoto = FakeDietaRemoteDataSource(falharAoEnviar = true)
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = DietaRepositoryImpl(dietaRemoto, dietaLocal, FakeAuthRepository(), checkInRepository)
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!

        val salvaOffline = repositorio.salvarRefeicao(null, "Jantar", listOf(arroz.item(100.0, null)))
        assertIs<StatusEnvio.Pendente>(salvaOffline.getOrThrow().status)
        assertEquals(1, dietaLocal.getNaoSincronizados("user-1").size)
        assertTrue(dietaRemoto.inseridas.isEmpty())

        dietaRemoto.falharAoEnviar = false
        repositorio.getDietas().toList()

        assertTrue(dietaLocal.getNaoSincronizados("user-1").isEmpty())
        assertEquals(1, dietaRemoto.inseridas.size)
    }
}
