package br.com.movva.components.treino

import br.com.movva.components.treino.data.TreinoRepositoryImpl
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Serie
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinosResultado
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

    @Test
    fun getTreinos_comConexao_salvaNoLocalEEmiteDados() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource()
        treinoRemoto.inseridos.add(
            Treino(
                id = "t-remoto",
                nome = "Treino Full Body",
                tipo = "Musculação",
                duracaoMin = 45,
                data = dataDeHojeIso(),
                observacoes = null,
            )
        )
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        val emissoes = repositorio.getTreinos().toList()

        val ultima = assertIs<TreinosResultado.Sucesso>(emissoes.last())
        assertEquals(1, ultima.treinos.size)
        assertEquals("t-remoto", ultima.treinos.first().id)
        assertNotNull(treinoLocal.getTreino("user-1", "t-remoto"))
    }

    @Test
    fun getTreinos_semConexaoComCache_devolveCacheLocal() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource(falharAoLer = true)
        treinoLocal.salvar(
            "user-1",
            Treino("t-cache", "Corrida", "Cardio", 30, dataDeHojeIso(), null),
            sincronizado = true,
        )
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        val emissoes = repositorio.getTreinos().toList()

        // 1ª emissão: cache na hora; 2ª: o mesmo cache, marcado como desatualizado com aviso
        assertEquals(2, emissoes.size)
        val sucesso = assertIs<TreinosResultado.Sucesso>(emissoes.last())
        assertEquals("t-cache", sucesso.treinos.first().id)
        assertTrue(sucesso.desatualizado)
        assertEquals(Falha.SemConexao().avisoDeCache(), sucesso.aviso)
    }

    @Test
    fun getTreinos_semConexaoESemCache_emiteErro() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource(falharAoLer = true)
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        val emissoes = repositorio.getTreinos().toList()

        val erro = assertIs<TreinosResultado.Erro>(emissoes.last())
        assertEquals(Falha.SemConexao().mensagem, erro.mensagem)
    }

    @Test
    fun salvarOffline_sincronizaTreinoEExerciciosQuandoConexaoVolta() = runTest {
        val treinoLocal = FakeTreinoLocalDataSource()
        val treinoRemoto = FakeTreinoRemoteDataSource(falharAoEnviar = true)
        val checkInRepository = CheckInRepositoryImpl(
            FakeCheckInRemoteDataSource(),
            FakeCheckInLocalDataSource(),
            FakeAuthRepository(),
        )
        val repositorio = TreinoRepositoryImpl(treinoRemoto, treinoLocal, FakeAuthRepository(), checkInRepository)

        val salvoOffline = repositorio.salvar(
            nome = "Treino Offline",
            tipo = "Força",
            duracaoMin = 40,
            observacoes = null,
            exercicios = exerciciosExemplo(),
        )
        assertIs<StatusEnvio.Pendente>(salvoOffline.getOrThrow())
        assertEquals(1, treinoLocal.getNaoSincronizados("user-1").size)
        assertTrue(treinoRemoto.inseridos.isEmpty())

        treinoRemoto.falharAoEnviar = false
        repositorio.getTreinos().toList()

        assertTrue(treinoLocal.getNaoSincronizados("user-1").isEmpty())
        assertTrue(treinoLocal.getExerciciosNaoSincronizados("user-1").isEmpty())
        assertEquals(1, treinoRemoto.inseridos.size)
        assertEquals(1, treinoRemoto.exerciciosEnviados.size)
    }
}
