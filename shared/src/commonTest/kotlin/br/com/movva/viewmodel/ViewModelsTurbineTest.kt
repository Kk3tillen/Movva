package br.com.movva.viewmodel

import app.cash.turbine.test
import br.com.movva.auth.AuthGateViewModel
import br.com.movva.auth.LoginViewModel
import br.com.movva.auth.StartDestination
import br.com.movva.auth.domain.InvalidCredentialsException
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.dieta.ui.DietaViewModel
import br.com.movva.components.dieta.ui.DietasUiState
import br.com.movva.components.dieta.ui.RegistrarRefeicaoArgs
import br.com.movva.components.dieta.ui.RegistrarRefeicaoUiState
import br.com.movva.components.dieta.ui.RegistrarRefeicaoViewModel
import br.com.movva.components.perfil.domain.Perfil
import br.com.movva.components.perfil.domain.PerfilResultado
import br.com.movva.components.perfil.ui.PerfilUiState
import br.com.movva.components.perfil.ui.PerfilViewModel
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinoDetalhe
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.components.treino.ui.TreinoDetalheUiState
import br.com.movva.components.treino.ui.TreinoDetalheViewModel
import br.com.movva.components.treino.ui.TreinoViewModel
import br.com.movva.components.treino.ui.TreinosUiState
import br.com.movva.fakes.FakeAuthRepository
import br.com.movva.fakes.FakeCheckInRepository
import br.com.movva.fakes.FakeDietaRepository
import br.com.movva.fakes.FakePerfilRepository
import br.com.movva.fakes.FakeTreinoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTurbineTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val treinoExemplo = Treino(
        id = "t1",
        nome = "Treino de Pernas",
        tipo = "Musculação",
        duracaoMin = 50,
        data = "2026-10-16",
        observacoes = null,
    )

    private val detalheExemplo = TreinoDetalhe(
        id = "t1",
        nome = "Treino de Pernas",
        rotulo = "MUSCULAÇÃO",
        duracaoEstimadaMin = 50,
        exercicios = listOf(
            Exercicio(id = "e1", nome = "Agachamento", seriesPlanejadas = 2, repsPlanejadas = 10, cargaPlanejadaKg = 40.0),
        ),
    )

    // 1) Carregando -> Sucesso (com demora virtual no Fake)
    @Test
    fun treinoViewModel_carregandoParaSucesso() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Sucesso(listOf(treinoExemplo)),
            atrasoMs = 100L,
        )
        val vm = TreinoViewModel(repo)

        vm.treinosState.test {
            assertIs<TreinosUiState.Loading>(awaitItem())
            vm.carregarTreinos()
            val dados = assertIs<TreinosUiState.Dados>(awaitItem())
            assertEquals(listOf(treinoExemplo), dados.treinos)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 2) Carregando -> Vazio
    @Test
    fun treinoViewModel_carregandoParaVazio() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Sucesso(emptyList()),
            atrasoMs = 100L,
        )
        val vm = TreinoViewModel(repo)

        vm.treinosState.test {
            assertIs<TreinosUiState.Loading>(awaitItem())
            vm.carregarTreinos()
            assertIs<TreinosUiState.Vazio>(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 3) Falha ao carregar + Tentar de novo -> Sucesso
    @Test
    fun treinoViewModel_falhaAoCarregarETentarNovamente() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Erro("Sem conexão com o servidor"),
            atrasoMs = 100L,
        )
        val vm = TreinoViewModel(repo)

        vm.treinosState.test {
            assertIs<TreinosUiState.Loading>(awaitItem())

            vm.carregarTreinos()
            val erro = assertIs<TreinosUiState.Erro>(awaitItem())
            assertEquals("Sem conexão com o servidor", erro.mensagem)

            // Configura sucesso e tenta novamente
            repo.resultadoLista = TreinosResultado.Sucesso(listOf(treinoExemplo))
            vm.carregarTreinos()

            assertIs<TreinosUiState.Loading>(awaitItem())
            val dados = assertIs<TreinosUiState.Dados>(awaitItem())
            assertEquals(1, dados.treinos.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 4) Finalizar treino (Carregando -> Dados -> marcar série -> finalizar -> feitoHoje)
    @Test
    fun treinoDetalheViewModel_carregaMarcaSerieEFinalizaTreino() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(
            detalhePorId = mutableMapOf("t1" to detalheExemplo),
            atrasoMs = 100L,
        )
        val vm = TreinoDetalheViewModel("t1", repo)

        vm.uiState.test {
            assertIs<TreinoDetalheUiState.Loading>(awaitItem())

            val inicial = assertIs<TreinoDetalheUiState.Dados>(awaitItem())
            assertFalse(inicial.podeFinalizar)

            vm.onSerieCheck("e1", 0)
            val comSerie = assertIs<TreinoDetalheUiState.Dados>(awaitItem())
            assertTrue(comSerie.podeFinalizar)

            vm.finalizar()
            val finalizando = assertIs<TreinoDetalheUiState.Dados>(awaitItem())
            assertTrue(finalizando.finalizando)

            val finalizado = assertIs<TreinoDetalheUiState.Dados>(awaitItem())
            assertFalse(finalizado.finalizando)
            assertFalse(finalizado.modificado)
            assertTrue(finalizado.registro.treino.feitoHoje)
            assertEquals(1, repo.execucoesFinalizadas.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 5) Cada falha em TreinoDetalhe: falha ao carregar + tentar de novo + falha ao finalizar
    @Test
    fun treinoDetalheViewModel_trataFalhaDeCargaTentarDeNovoEFalhaAoFinalizar() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(
            detalhePorId = mutableMapOf("t1" to detalheExemplo),
            erroDetalhe = "Erro ao buscar exercícios",
            erroFinalizar = "Falha ao gravar execução",
            atrasoMs = 80L,
        )
        val vm = TreinoDetalheViewModel("t1", repo)

        vm.uiState.test {
            assertIs<TreinoDetalheUiState.Loading>(awaitItem())
            val erroCarga = assertIs<TreinoDetalheUiState.Erro>(awaitItem())
            assertEquals("Erro ao buscar exercícios", erroCarga.mensagem)

            // Tentar novamente com sucesso
            repo.erroDetalhe = null
            vm.carregar()
            assertIs<TreinoDetalheUiState.Loading>(awaitItem())
            assertIs<TreinoDetalheUiState.Dados>(awaitItem())

            // Marca série e tenta finalizar com falha no repositório
            vm.onSerieCheck("e1", 0)
            assertIs<TreinoDetalheUiState.Dados>(awaitItem())

            vm.finalizar()
            assertTrue(assertIs<TreinoDetalheUiState.Dados>(awaitItem()).finalizando)

            val aposFalhaFinalizar = assertIs<TreinoDetalheUiState.Dados>(awaitItem())
            assertFalse(aposFalhaFinalizar.finalizando)
            assertEquals("Falha ao gravar execução", aposFalhaFinalizar.erroFinalizar)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 6) DietaViewModel: Vazio, Erro, Tentar novamente e Finalizar dieta emitindo snackbar
    @Test
    fun dietaViewModel_estadosVazioErroTentarNovamenteEFinalizarDieta() = runTest(testDispatcher) {
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val dieta = Dieta(
            id = "d1",
            tipoRefeicao = "Almoço",
            descricao = "Arroz",
            data = "2026-10-16",
            itens = listOf(arroz.item(100.0, null)),
        )
        val dietaRepo = FakeDietaRepository(
            resultadoLista = DietasResultado.Erro("Falha ao listar dietas"),
            atrasoMs = 80L,
        )
        val checkInRepo = FakeCheckInRepository(atrasoMs = 40L)
        val vm = DietaViewModel(dietaRepo, checkInRepo)

        vm.dietasState.test {
            assertIs<DietasUiState.Loading>(awaitItem())

            vm.carregarDietas()
            val erro = assertIs<DietasUiState.Erro>(awaitItem())
            assertEquals("Falha ao listar dietas", erro.mensagem)

            // Tentar novamente retornando lista vazia
            dietaRepo.resultadoLista = DietasResultado.Sucesso(emptyList())
            vm.carregarDietas()
            assertIs<DietasUiState.Loading>(awaitItem())
            assertIs<DietasUiState.Vazio>(awaitItem())

            // Recarregar com dados e finalizar dieta do dia
            dietaRepo.resultadoLista = DietasResultado.Sucesso(listOf(dieta))
            vm.carregarDietas()
            assertIs<DietasUiState.Loading>(awaitItem())
            assertIs<DietasUiState.Dados>(awaitItem())

            vm.onAlternarSelecao("d1")
            assertEquals(setOf("d1"), assertIs<DietasUiState.Dados>(awaitItem()).selecionadas)

            val mensagensRecebidas = mutableListOf<String>()
            val jobMsg = launch { vm.mensagens.collect { mensagensRecebidas.add(it) } }

            vm.onFinalizarDieta()
            testScheduler.advanceUntilIdle()

            assertEquals(1, checkInRepo.dietasSeguidasMarcadas.size)
            assertTrue(mensagensRecebidas.any { it.contains("Streak mantido") })
            jobMsg.cancel()
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 7) PerfilViewModel: Erro -> Tentar novamente -> Dados, e Vazio
    @Test
    fun perfilViewModel_erroTentarNovamenteEVazio() = runTest(testDispatcher) {
        val repo = FakePerfilRepository(
            resultado = PerfilResultado.Erro("Erro ao carregar perfil"),
            atrasoMs = 60L,
        )
        val vm = PerfilViewModel(repo)

        vm.uiState.test {
            assertIs<PerfilUiState.Loading>(awaitItem())
            val erro = assertIs<PerfilUiState.Erro>(awaitItem())
            assertEquals("Erro ao carregar perfil", erro.mensagem)

            repo.resultado = PerfilResultado.Sucesso(Perfil(nome = "Ana Silva", userTag = "#MOV_ANA", avatarId = "ana"))
            vm.carregarPerfil()
            assertIs<PerfilUiState.Loading>(awaitItem())
            val dados = assertIs<PerfilUiState.Dados>(awaitItem())
            assertEquals("Ana Silva", dados.nome)

            repo.resultado = PerfilResultado.Sucesso(Perfil(nome = "", userTag = "", avatarId = ""))
            vm.carregarPerfil()
            assertIs<PerfilUiState.Loading>(awaitItem())
            assertIs<PerfilUiState.Vazio>(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 8) LoginViewModel & AuthGateViewModel: cada falha de login + sucesso + logout
    @Test
    fun loginEAuthGateViewModel_tratamCadaFalhaESucesso() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository(
            erroLogin = InvalidCredentialsException(),
            atrasoMs = 60L,
        )
        val loginVm = LoginViewModel(authRepo)
        var sucessoChamado = false

        loginVm.uiState.test {
            assertEquals("", awaitItem().email)

            // Tentativa em branco
            loginVm.login { sucessoChamado = true }
            assertEquals("Informe e-mail e senha", awaitItem().errorMessage)

            // Credenciais inválidas
            loginVm.onEmailChanged("ana@movva.com")
            awaitItem()
            loginVm.onPasswordChanged("errada")
            awaitItem()

            loginVm.login { sucessoChamado = true }
            assertTrue(awaitItem().isLoading)
            val estadoCredencialInvalida = awaitItem()
            assertFalse(estadoCredencialInvalida.isLoading)
            assertEquals("E-mail ou senha inválidos", estadoCredencialInvalida.errorMessage)

            // Falha de rede
            authRepo.erroLogin = RuntimeException("Unable to resolve host")
            loginVm.login { sucessoChamado = true }
            assertTrue(awaitItem().isLoading)
            assertEquals("Falha de conexão. Verifique sua internet e tente novamente", awaitItem().errorMessage)

            // Sucesso
            authRepo.erroLogin = null
            loginVm.login { sucessoChamado = true }
            assertTrue(awaitItem().isLoading)
            assertFalse(awaitItem().isLoading)
            assertTrue(sucessoChamado)
            cancelAndIgnoreRemainingEvents()
        }

        val gateVm = AuthGateViewModel(authRepo)
        gateVm.destination.test {
            assertIs<StartDestination.Loading>(awaitItem())
            assertIs<StartDestination.Home>(awaitItem())
            gateVm.logout()
            assertIs<StartDestination.Login>(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 9) RegistrarRefeicaoViewModel (modo edição): Carregando -> Erro -> Tentar novamente -> Dados
    @Test
    fun registrarRefeicaoViewModel_modoEdicaoFalhaETentarNovamente() = runTest(testDispatcher) {
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val dieta = Dieta(
            id = "d-edit",
            tipoRefeicao = "Jantar",
            descricao = "Arroz",
            data = "2026-10-16",
            itens = listOf(arroz.item(150.0, null)),
        )
        val repo = FakeDietaRepository(
            dietasPorId = mutableMapOf("d-edit" to dieta),
            erroGetDieta = "Refeição indisponível",
            atrasoMs = 80L,
        )
        val vm = RegistrarRefeicaoViewModel(RegistrarRefeicaoArgs(dietaId = "d-edit"), repo)

        vm.uiState.test {
            assertIs<RegistrarRefeicaoUiState.Carregando>(awaitItem())
            val erro = assertIs<RegistrarRefeicaoUiState.Erro>(awaitItem())
            assertEquals("Refeição indisponível", erro.mensagem)

            repo.erroGetDieta = null
            vm.carregarRefeicao("d-edit")
            assertIs<RegistrarRefeicaoUiState.Carregando>(awaitItem())
            val dados = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertEquals(1, dados.itens.size)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
