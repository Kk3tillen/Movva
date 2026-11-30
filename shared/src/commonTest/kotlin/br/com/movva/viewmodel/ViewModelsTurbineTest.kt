package br.com.movva.viewmodel

import app.cash.turbine.test
import br.com.movva.auth.AuthGateViewModel
import br.com.movva.auth.LoginViewModel
import br.com.movva.auth.StartDestination
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.dieta.domain.TipoRefeicao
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
import br.com.movva.feature.checkin.domain.CheckIn
import br.com.movva.feature.checkin.domain.CheckInsMesResultado
import br.com.movva.feature.checkin.ui.CheckInUiState
import br.com.movva.feature.checkin.ui.CheckInViewModel
import br.com.movva.feature.home.ui.CalendarioUiState
import br.com.movva.feature.home.ui.HomeUiState
import br.com.movva.feature.home.ui.HomeViewModel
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import br.com.movva.core.domain.Falha
import kotlin.test.assertNotEquals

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
            erroDetalhe = Falha.SemConexao(),
            erroFinalizar = IllegalStateException("SQLiteFullException: disco cheio"),
            atrasoMs = 80L,
        )
        val vm = TreinoDetalheViewModel("t1", repo)

        vm.uiState.test {
            assertIs<TreinoDetalheUiState.Loading>(awaitItem())
            val erroCarga = assertIs<TreinoDetalheUiState.Erro>(awaitItem())
            assertEquals(Falha.SemConexao().mensagem, erroCarga.mensagem)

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
            assertEquals("Não foi possível finalizar o treino", aposFalhaFinalizar.erroFinalizar)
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
            erroLogin = Falha.CredenciaisInvalidas(),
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

            // Sem conexão
            authRepo.erroLogin = Falha.SemConexao()
            loginVm.login { sucessoChamado = true }
            assertTrue(awaitItem().isLoading)
            val semConexao = awaitItem().errorMessage
            assertEquals("Sem conexão com a internet. Verifique sua rede e tente novamente", semConexao)

            // Servidor respondeu 500: mensagem diferente da falta de conexão
            authRepo.erroLogin = Falha.RespostaInvalida(500)
            loginVm.login { sucessoChamado = true }
            assertTrue(awaitItem().isLoading)
            val servidorComProblema = awaitItem().errorMessage
            assertEquals("O servidor está com problemas. Tente novamente em alguns minutos", servidorComProblema)
            assertNotEquals(semConexao, servidorComProblema)

            // Erro não traduzido: não mostra o texto cru da exceção
            authRepo.erroLogin = RuntimeException("java.net.SocketException: detalhe interno")
            loginVm.login { sucessoChamado = true }
            assertTrue(awaitItem().isLoading)
            assertEquals("Não foi possível entrar. Tente novamente", awaitItem().errorMessage)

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
            erroGetDieta = Falha.NaoEncontrado("Refeição não encontrada"),
            atrasoMs = 80L,
        )
        val vm = RegistrarRefeicaoViewModel(RegistrarRefeicaoArgs(dietaId = "d-edit"), repo)

        vm.uiState.test {
            assertIs<RegistrarRefeicaoUiState.Carregando>(awaitItem())
            val erro = assertIs<RegistrarRefeicaoUiState.Erro>(awaitItem())
            assertEquals("Refeição não encontrada", erro.mensagem)

            repo.erroGetDieta = null
            vm.carregarRefeicao("d-edit")
            assertIs<RegistrarRefeicaoUiState.Carregando>(awaitItem())
            val dados = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertEquals(1, dados.itens.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 10) TreinoViewModel (formulário NovoTreino): validação, erro mantendo dados e salvamento com sucesso
    @Test
    fun treinoViewModel_salvarValidaErrosTrataFalhaESalvaComSucesso() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(
            erroSalvar = IllegalStateException("SQLiteFullException: disco cheio"),
            atrasoMs = 60L,
        )
        val vm = TreinoViewModel(repo)

        vm.formState.test {
            assertEquals("", awaitItem().form.nome)

            // Adiciona exercício em branco e tenta salvar -> erros de validação
            vm.onAdicionarExercicio()
            val comExercicio = awaitItem()
            assertEquals(1, comExercicio.form.exercicios.size)

            vm.salvar()
            val comErros = awaitItem()
            assertTrue(comErros.erros.temErro)
            assertNotNull(comErros.erros.nome)
            assertNotNull(comErros.erros.tipo)

            // Preenche dados válidos
            vm.onNomeChange("Treino A")
            awaitItem()
            vm.onTipoChange("Musculação")
            awaitItem()
            val exAtual = comErros.form.exercicios.first().copy(nome = "Supino reto")
            vm.onExercicioChange(exAtual)
            awaitItem()

            // Falha ao salvar mantém o formulário preenchido e exibe erroGeral
            vm.salvar()
            assertTrue(awaitItem().salvando)
            val aposFalha = awaitItem()
            assertFalse(aposFalha.salvando)
            // erro inesperado: mensagem própria da tela, nunca o texto cru da exceção
            assertEquals("Não foi possível salvar o treino", aposFalha.erroGeral)
            assertEquals("Treino A", aposFalha.form.nome)

            // Limpa erro e salva com sucesso
            repo.erroSalvar = null
            vm.salvar()
            assertTrue(awaitItem().salvando)
            val salvo = awaitItem()
            assertTrue(salvo.salvo)
            assertEquals(1, repo.treinosSalvos.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 11) RegistrarRefeicaoViewModel: adicionar item, erro mantendo dados, conflito e criação
    @Test
    fun registrarRefeicaoViewModel_adicionaItemTrataConflitoEErroAoSalvar() = runTest(testDispatcher) {
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val existente = Dieta(
            id = "d-hoje",
            tipoRefeicao = "Almoço",
            descricao = "Arroz branco cozido",
            data = "2026-10-16",
            itens = listOf(arroz.item(100.0, null)),
        )
        val repo = FakeDietaRepository(
            refeicaoDeHojePorTipo = mutableMapOf("Almoço" to existente),
            erroSalvar = IllegalStateException("SQLiteFullException: disco cheio"),
            atrasoMs = 50L,
        )
        val vm = RegistrarRefeicaoViewModel(
            args = RegistrarRefeicaoArgs(tipoInicial = TipoRefeicao.ALMOCO),
            dietaRepository = repo,
        )

        vm.uiState.test {
            val inicial = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertTrue(inicial.sugestoes.isEmpty())

            // Sugestões carregadas em init
            val comSugestoes = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertTrue(comSugestoes.sugestoes.isNotEmpty())

            // Seleciona alimento e confirma quantidade
            vm.onAlimentoClick(arroz)
            assertNotNull(assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem()).edicao)

            vm.onConfirmarQuantidade()
            val comItem = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertNull(comItem.edicao)
            assertEquals(1, comItem.itens.size)

            // Salvar detecta conflito com refeição de hoje
            vm.salvar()
            val comConflito = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertEquals(existente.id, comConflito.conflito?.id)

            // Somar falha no repositório -> mantém itens na tela e exibe erro
            vm.onSomarAExistente()
            assertNull(assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem()).conflito)
            assertTrue(assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem()).salvando)
            val aposErro = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertFalse(aposErro.salvando)
            assertEquals("Não foi possível salvar a refeição", aposErro.erro)
            assertEquals(1, aposErro.itens.size)

            // Tenta novamente criando outra com sucesso
            repo.erroSalvar = null
            vm.salvar()
            assertNotNull(assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem()).conflito)

            vm.onCriarOutra()
            assertNull(assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem()).conflito)
            assertTrue(assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem()).salvando)
            val salvo = assertIs<RegistrarRefeicaoUiState.Dados>(awaitItem())
            assertEquals("Almoço registrado", salvo.mensagemSalvo)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 12) LoginViewModel: erros não traduzidos nunca aparecem crus na tela
    @Test
    fun loginViewModel_erroNaoTraduzidoMostraMensagemGenerica() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository(
            erroLogin = RuntimeException("Email not confirmed"),
            atrasoMs = 50L,
        )
        val vm = LoginViewModel(authRepo)

        vm.uiState.test {
            awaitItem()
            vm.onEmailChanged("ana@movva.com")
            awaitItem()
            vm.onPasswordChanged("123456")
            awaitItem()

            vm.login {}
            assertTrue(awaitItem().isLoading)
            assertEquals("Não foi possível entrar. Tente novamente", awaitItem().errorMessage)

            authRepo.erroLogin = IllegalStateException("Erro inesperado 500")
            vm.login {}
            assertTrue(awaitItem().isLoading)
            assertEquals("Não foi possível entrar. Tente novamente", awaitItem().errorMessage)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 13) HomeViewModel: Carregando -> Erro -> tentar de novo -> Vazio -> Sucesso -> calendário e avisoCache
    @Test
    fun homeViewModel_transicoesCompletasCalendarioEAvisoCache() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository(atrasoMs = 40L)
        val checkInRepo = FakeCheckInRepository(streak = 0, checkInHoje = null, atrasoMs = 40L)
        val treinoRepo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Erro("Falha de conexão"),
            atrasoMs = 40L,
        )
        val dietaRepo = FakeDietaRepository(
            resultadoLista = DietasResultado.Erro("Falha de conexão"),
            atrasoMs = 40L,
        )
        val vm = HomeViewModel(
            authRepository = authRepo,
            checkInRepository = checkInRepo,
            treinoRepository = treinoRepo,
            dietaRepository = dietaRepo,
            hojeProvider = { "2026-10-16" },
        )

        vm.uiState.test {
            assertIs<HomeUiState.Carregando>(awaitItem())

            // 1) Falha -> Erro
            vm.carregar()
            val erro = assertIs<HomeUiState.Erro>(awaitItem())
            assertEquals("Falha de conexão", erro.mensagem)

            // 2) Tentar novamente sem dados -> Vazio
            treinoRepo.resultadoLista = TreinosResultado.Sucesso(emptyList())
            dietaRepo.resultadoLista = DietasResultado.Sucesso(emptyList())
            vm.carregar()
            assertIs<HomeUiState.Carregando>(awaitItem())
            assertIs<HomeUiState.Vazio>(awaitItem())

            // 3) Com registros hoje -> Sucesso
            checkInRepo.streak = 6
            checkInRepo.checkInHoje = CheckIn("2026-10-16", treinoFeito = true, dietaSeguida = false)
            checkInRepo.porMes[2026 to 10] = CheckInsMesResultado(listOf(checkInRepo.checkInHoje!!))
            vm.carregar()
            assertIs<HomeUiState.Carregando>(awaitItem())
            val sucesso = assertIs<HomeUiState.Sucesso>(awaitItem())
            assertEquals(6, sucesso.streakDias)
            assertTrue(sucesso.treinoHoje.feitoHoje)

            // 4) Troca de mês com falha de rede -> CalendarioUiState.Erro
            checkInRepo.porMes[2026 to 9] = CheckInsMesResultado(
                checkIns = emptyList(),
                cacheDesatualizado = true,
                erroRede = "Sem conexão ao carregar mês",
            )
            vm.mesAnterior()
            val calCarregando = assertIs<HomeUiState.Sucesso>(awaitItem()).calendario
            assertIs<CalendarioUiState.Carregando>(calCarregando)
            val calErro = assertIs<HomeUiState.Sucesso>(awaitItem()).calendario
            assertIs<CalendarioUiState.Erro>(calErro)
            assertEquals("Sem conexão ao carregar mês", calErro.mensagem)

            // 5) Recarrega mês com cache offline -> CalendarioUiState.Sucesso com avisoCache
            checkInRepo.porMes[2026 to 9] = CheckInsMesResultado(
                checkIns = listOf(CheckIn("2026-09-15", treinoFeito = true, dietaSeguida = true)),
                cacheDesatualizado = true,
                erroRede = "Exibindo dados em cache.",
            )
            vm.recarregarCalendario()
            assertIs<CalendarioUiState.Carregando>(assertIs<HomeUiState.Sucesso>(awaitItem()).calendario)
            val comAviso = assertIs<HomeUiState.Sucesso>(awaitItem())
            assertIs<CalendarioUiState.Sucesso>(comAviso.calendario)
            assertEquals("Exibindo dados em cache.", comAviso.avisoCache)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // 14) CheckInViewModel: Carregando -> Erro -> tentar de novo -> Vazio -> Sucesso
    @Test
    fun checkInViewModel_carregandoErroTentarDeNovoVazioESucesso() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository(atrasoMs = 40L)
        val checkInRepo = FakeCheckInRepository(
            streak = 0,
            erroLeitura = Falha.RespostaInvalida(500),
            atrasoMs = 40L,
        )
        val vm = CheckInViewModel(checkInRepo, authRepo)

        vm.uiState.test {
            assertIs<CheckInUiState.Carregando>(awaitItem())
            val erro = assertIs<CheckInUiState.Erro>(awaitItem())
            assertEquals(Falha.RespostaInvalida().mensagem, erro.mensagem)

            // Tentar novamente com streak 0 -> Vazio
            checkInRepo.erroLeitura = null
            vm.carregar()
            assertIs<CheckInUiState.Carregando>(awaitItem())
            assertIs<CheckInUiState.Vazio>(awaitItem())

            // Tentar novamente com streak > 0 -> Sucesso
            checkInRepo.streak = 4
            vm.carregar()
            assertIs<CheckInUiState.Carregando>(awaitItem())
            val sucesso = assertIs<CheckInUiState.Sucesso>(awaitItem())
            assertEquals(4, sucesso.streakDias)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
