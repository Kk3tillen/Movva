package br.com.movva.components.dieta

import br.com.movva.components.dieta.data.DietaRepositoryImpl
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.core.util.dataDeHojeIso
import br.com.movva.feature.checkin.FakeAuthRepository
import br.com.movva.feature.checkin.FakeCheckInLocalDataSource
import br.com.movva.feature.checkin.FakeCheckInRemoteDataSource
import br.com.movva.feature.checkin.data.CheckInRepositoryImpl
import br.com.movva.feature.checkin.domain.CheckIn
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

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
        ).getOrThrow()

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
        ).getOrThrow()

        repositorio.marcarFeitaHoje(dieta.id, true)

        val checkIn = checkInLocal.getCheckInDoDia("user-1", hoje)
        assertEquals(true, checkIn?.treinoFeito)
        assertEquals(true, checkIn?.dietaSeguida)
    }
}
