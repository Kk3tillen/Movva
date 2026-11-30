package br.com.movva.components.treino

import br.com.movva.components.treino.data.TreinoRepositoryImpl
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Serie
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

class TreinoRepositoryTest {

    private fun exerciciosExemplo() = listOf(
        Exercicio(
            id = "ex-1",
            nome = "Agachamento",
            seriesPlanejadas = 3,
            repsPlanejadas = 10,
            cargaPlanejadaKg = 40.0,
            series = listOf(Serie(numero = 1, reps = 10, cargaKg = 40.0, concluida = true)),
        )
    )

    @Test
    fun finalizarTreino_marcaAutomaticamenteOCheckInDoDiaDoTreino() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource()
        val checkInLocal = FakeCheckInLocalDataSource()
        val checkInRepository = CheckInRepositoryImpl(FakeCheckInRemoteDataSource(), checkInLocal, FakeAuthRepository())
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        repositorio.salvar(
            nome = "Treino de pernas",
            tipo = "Força",
            duracaoMin = 60,
            observacoes = null,
            exercicios = exerciciosExemplo(),
        ).getOrThrow()
        val treinoId = treinoLocal.getTreinos("user-1").first().id

        val resultado = repositorio.finalizarTreino(treinoId, exerciciosExemplo())

        assertTrue(resultado.isSuccess)
        val checkIn = checkInLocal.getCheckInDoDia("user-1", dataDeHojeIso())
        assertNotNull(checkIn)
        assertEquals(true, checkIn.treinoFeito)
    }

    @Test
    fun finalizarTreino_preservaDietaSeguidaJaRegistradaParaODia() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource()
        val checkInLocal = FakeCheckInLocalDataSource()
        val hoje = dataDeHojeIso()
        checkInLocal.salvar(
            "user-1",
            CheckIn(data = hoje, treinoFeito = false, dietaSeguida = true),
            sincronizado = true
        )
        val checkInRepository = CheckInRepositoryImpl(FakeCheckInRemoteDataSource(), checkInLocal, FakeAuthRepository())
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        repositorio.salvar(
            nome = "Treino de costas",
            tipo = "Força",
            duracaoMin = 45,
            observacoes = null,
            exercicios = exerciciosExemplo(),
        ).getOrThrow()
        val treinoId = treinoLocal.getTreinos("user-1").first().id

        repositorio.finalizarTreino(treinoId, exerciciosExemplo())

        val checkIn = checkInLocal.getCheckInDoDia("user-1", hoje)
        assertEquals(true, checkIn?.treinoFeito)
        assertEquals(true, checkIn?.dietaSeguida)
    }

    @Test
    fun salvar_quandoCheckInFalha_aindaAssimRetornaSucessoParaOTreino() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource()
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(usuario = null)
        )
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        val resultado = repositorio.salvar(
            nome = "Treino de peito",
            tipo = "Força",
            duracaoMin = 50,
            observacoes = null,
        )

        assertTrue(resultado.isSuccess)
        assertTrue(treinoLocal.getTreinos("user-1").isNotEmpty())
    }
}
