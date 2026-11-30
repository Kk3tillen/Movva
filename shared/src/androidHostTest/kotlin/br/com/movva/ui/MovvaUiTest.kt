package br.com.movva.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import br.com.movva.AuthGate
import br.com.movva.auth.AuthGateViewModel
import br.com.movva.auth.LoginScreen
import br.com.movva.auth.LoginViewModel
import br.com.movva.auth.domain.AuthRepository
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietaRepository
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.dieta.ui.DietaViewModel
import br.com.movva.components.dieta.ui.DietasScreen
import br.com.movva.components.dieta.ui.RegistrarRefeicaoArgs
import br.com.movva.components.dieta.ui.RegistrarRefeicaoScreen
import br.com.movva.components.dieta.ui.RegistrarRefeicaoViewModel
import br.com.movva.components.perfil.domain.Perfil
import br.com.movva.components.perfil.domain.PerfilRepository
import br.com.movva.components.perfil.domain.PerfilResultado
import br.com.movva.components.perfil.ui.PerfilScreen
import br.com.movva.components.perfil.ui.PerfilViewModel
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinoDetalhe
import br.com.movva.components.treino.domain.TreinoRepository
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.components.treino.ui.NovoTreinoScreen
import br.com.movva.components.treino.ui.TreinoDetalheScreen
import br.com.movva.components.treino.ui.TreinoDetalheViewModel
import br.com.movva.components.treino.ui.TreinoViewModel
import br.com.movva.components.treino.ui.TreinosScreen
import br.com.movva.core.clipboard.ClipboardManager
import br.com.movva.core.theme.MovvaTheme
import br.com.movva.fakes.FakeAuthRepository
import br.com.movva.fakes.FakeCheckInRepository
import br.com.movva.fakes.FakeDietaRepository
import br.com.movva.fakes.FakePerfilRepository
import br.com.movva.fakes.FakeTreinoRepository
import br.com.movva.feature.checkin.domain.CheckIn
import br.com.movva.feature.checkin.domain.CheckInRepository
import br.com.movva.feature.checkin.domain.CheckInsMesResultado
import br.com.movva.feature.checkin.ui.CheckInViewModel
import br.com.movva.feature.home.ui.HomeScreen
import br.com.movva.feature.home.ui.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.KoinApplication
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import br.com.movva.core.domain.Falha

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MovvaUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        stopKoin()
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        stopKoin()
        Dispatchers.resetMain()
    }

    private fun sincronizarUi() {
        repeat(3) {
            composeTestRule.waitForIdle()
            testDispatcher.scheduler.advanceUntilIdle()
        }
        composeTestRule.waitForIdle()
    }

    // 1) Tela principal: HomeScreen (Carregando -> Erro -> Tentar novamente -> Vazio -> Sucesso com avisoCache e calendário)
    @Test
    fun homeScreen_exibeCarregandoErroVazioSucessoEAvisoDeCache() {
        val authRepo = FakeAuthRepository(atrasoMs = 50L)
        val checkInRepo = FakeCheckInRepository(streak = 0, checkInHoje = null, atrasoMs = 50L)
        val treinoRepo = FakeTreinoRepository(TreinosResultado.Erro("Falha de rede na Home"), atrasoMs = 50L)
        val dietaRepo = FakeDietaRepository(DietasResultado.Erro("Falha de rede na Home"), atrasoMs = 50L)
        val vm = HomeViewModel(
            authRepository = authRepo,
            checkInRepository = checkInRepo,
            treinoRepository = treinoRepo,
            dietaRepository = dietaRepo,
            hojeProvider = { "2026-10-16" },
        )

        composeTestRule.setContent {
            MovvaTheme {
                HomeScreen(viewModel = vm)
            }
        }

        // Antes de avançar o tempo virtual do StandardTestDispatcher, mostra o indicador acessível
        composeTestRule.onNodeWithContentDescription("Carregando início").assertIsDisplayed()

        sincronizarUi()

        // Erro com botão Tentar novamente
        composeTestRule.onNodeWithText("Falha de rede na Home").assertIsDisplayed()
        treinoRepo.resultadoLista = TreinosResultado.Sucesso(emptyList())
        dietaRepo.resultadoLista = DietasResultado.Sucesso(emptyList())
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()

        // Sem dados hoje -> mostra estado Vazio da Home
        composeTestRule.onNodeWithText("Você ainda não tem registros hoje").assertIsDisplayed()
        composeTestRule.onNodeWithText("🔥 Comece sua streak hoje").assertIsDisplayed()

        // Configura dados de hoje + aviso de cache desatualizado -> Sucesso
        checkInRepo.streak = 5
        checkInRepo.checkInHoje = CheckIn("2026-10-16", treinoFeito = true, dietaSeguida = true)
        checkInRepo.porMes[2026 to 10] = CheckInsMesResultado(
            checkIns = listOf(checkInRepo.checkInHoje!!),
            cacheDesatualizado = true,
            erroRede = "Exibindo dados em cache.",
        )
        treinoRepo.resultadoLista = TreinosResultado.Sucesso(
            listOf(
                Treino(
                    id = "t1",
                    nome = "Treino de pernas",
                    tipo = "Musculação",
                    duracaoMin = 50,
                    data = "2026-10-01",
                    observacoes = null,
                    ultimaExecucao = "2026-10-16",
                )
            )
        )
        vm.carregar()
        sincronizarUi()

        composeTestRule.onNodeWithText("🔥 5 dias seguidos").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hoje").assertIsDisplayed()
        composeTestRule.onNodeWithText("Treino de pernas").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Exibindo dados em cache.")[0].assertIsDisplayed()

        // Navegação para mês anterior no calendário
        composeTestRule.onNodeWithContentDescription("Mês anterior").performScrollTo().performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Setembro 2026").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Nenhum check-in registrado neste mês.").performScrollTo().assertIsDisplayed()
    }

    // 2) Tela principal: TreinosScreen (Carregando -> Erro -> Tentar novamente -> Vazio -> Dados)
    @Test
    fun treinosScreen_exibeErroTentarNovamenteVazioEListaDeTreinos() {
        val treinoRepo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Erro("Falha de conexão ao buscar treinos"),
            atrasoMs = 50L,
        )
        val vm = TreinoViewModel(treinoRepo)

        composeTestRule.setContent {
            MovvaTheme {
                TreinosScreen(viewModel = vm)
            }
        }

        composeTestRule.onNodeWithContentDescription("Carregando treinos").assertIsDisplayed()

        sincronizarUi()
        composeTestRule.onNodeWithText("Falha de conexão ao buscar treinos").assertIsDisplayed()

        // Tentar novamente -> Vazio
        treinoRepo.resultadoLista = TreinosResultado.Sucesso(emptyList())
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Nenhum treino registrado ainda").assertIsDisplayed()

        // Recarregar -> Sucesso com item
        treinoRepo.resultadoLista = TreinosResultado.Sucesso(
            listOf(
                Treino(
                    id = "t1",
                    nome = "Costas e bíceps",
                    tipo = "Musculação",
                    duracaoMin = 45,
                    data = "2026-10-16",
                    observacoes = null,
                )
            )
        )
        vm.carregarTreinos()
        sincronizarUi()

        composeTestRule.onNodeWithText("Costas e bíceps").assertIsDisplayed()
    }

    // 3) Tela principal: DietasScreen (Carregando -> Erro -> Vazio -> Dados -> finalizar dieta)
    @Test
    fun dietasScreen_exibeErroVazioESelecionaRefeicaoParaCheckIn() {
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val dietaRepo = FakeDietaRepository(
            resultadoLista = DietasResultado.Erro("Erro ao carregar refeições"),
            atrasoMs = 50L,
        )
        val checkInRepo = FakeCheckInRepository(atrasoMs = 20L)
        val vm = DietaViewModel(dietaRepo, checkInRepo)

        composeTestRule.setContent {
            MovvaTheme {
                DietasScreen(viewModel = vm)
            }
        }

        composeTestRule.onNodeWithContentDescription("Carregando refeições").assertIsDisplayed()

        sincronizarUi()
        composeTestRule.onNodeWithText("Erro ao carregar refeições").assertIsDisplayed()

        // Tentar novamente -> Vazio
        dietaRepo.resultadoLista = DietasResultado.Sucesso(emptyList())
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Nenhuma refeição registrada ainda").assertIsDisplayed()

        // Carrega refeição e seleciona para finalizar dieta de hoje
        dietaRepo.resultadoLista = DietasResultado.Sucesso(
            listOf(
                Dieta(
                    id = "d1",
                    tipoRefeicao = "Almoço",
                    descricao = "Arroz branco cozido",
                    data = "2026-10-16",
                    itens = listOf(arroz.item(150.0, null)),
                )
            )
        )
        vm.carregarDietas()
        sincronizarUi()

        composeTestRule.onNodeWithText("Almoço").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Selecionar Almoço").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Finalizar dieta de hoje 🔥").assertIsDisplayed().performClick()
        sincronizarUi()

        assertEquals(1, checkInRepo.dietasSeguidasMarcadas.size)
        composeTestRule.onNodeWithText("🔥 Check-in de dieta concluído! Streak mantido.").assertIsDisplayed()
    }

    // 4) Tela principal: PerfilScreen (Carregando -> Erro -> Vazio -> Dados -> Copiar userTag)
    @Test
    fun perfilScreen_exibeErroTentarNovamenteEDadosDoPerfil() {
        val perfilRepo = FakePerfilRepository(
            resultado = PerfilResultado.Erro("Não foi possível carregar o perfil"),
            atrasoMs = 50L,
        )
        val vm = PerfilViewModel(perfilRepo)
        val clipboard = ClipboardManager(RuntimeEnvironment.getApplication())

        composeTestRule.setContent {
            MovvaTheme {
                PerfilScreen(viewModel = vm, clipboardManager = clipboard)
            }
        }

        composeTestRule.onNodeWithContentDescription("Carregando perfil").assertIsDisplayed()

        sincronizarUi()
        composeTestRule.onNodeWithText("Não foi possível carregar o perfil").assertIsDisplayed()

        // Tentar novamente -> Vazio
        perfilRepo.resultado = PerfilResultado.Sucesso(Perfil(nome = "", userTag = "", avatarId = ""))
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Nenhum dado de perfil encontrado").assertIsDisplayed()

        // Tentar novamente -> Dados
        perfilRepo.resultado = PerfilResultado.Sucesso(
            Perfil(nome = "Déborah Macedo", userTag = "#MOV_DEB", avatarId = "deb")
        )
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Déborah Macedo").assertIsDisplayed()
        composeTestRule.onNodeWithText("#MOV_DEB").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Copiar identificador de usuário").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Copiado!").assertIsDisplayed()
    }

    // 5) Formulário inválido, falha ao salvar mantendo dados e válido: NovoTreinoScreen
    @Test
    fun novoTreinoScreen_bloqueiaFormularioInvalidoESalvaFormularioValido() {
        val treinoRepo = FakeTreinoRepository(
            erroSalvar = IllegalStateException("SQLiteFullException: disco cheio"),
            atrasoMs = 40L,
        )
        val vm = TreinoViewModel(treinoRepo)
        var voltou = false

        composeTestRule.setContent {
            MovvaTheme {
                NovoTreinoScreen(
                    onVoltar = { voltou = true },
                    viewModel = vm,
                )
            }
        }

        sincronizarUi()

        // Sem exercícios, o botão "Salvar treino" fica desabilitado
        composeTestRule.onNodeWithText("Salvar treino").performScrollTo().assertIsNotEnabled()

        // Adiciona um exercício em branco e tenta salvar: botão habilita mas bloqueia campos obrigatórios
        composeTestRule.onNodeWithText("+ Adicionar exercício").performScrollTo().performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Salvar treino").performScrollTo().assertIsEnabled().performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Informe o nome do treino").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Informe o tipo do treino").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Informe o exercício").performScrollTo().assertIsDisplayed()
        assertTrue(treinoRepo.treinosSalvos.isEmpty())

        // Preenche campos obrigatórios e o exercício válido
        val camposTexto = composeTestRule.onAllNodes(hasSetTextAction())
        camposTexto[0].performScrollTo().performTextInput("Treino Superior")
        camposTexto[1].performScrollTo().performTextInput("Musculação")
        camposTexto[2].performScrollTo().performTextInput("50")
        camposTexto[4].performScrollTo().performTextInput("Supino reto")

        // Falha ao salvar mostra erro geral e mantém os campos preenchidos
        composeTestRule.onNodeWithText("Salvar treino").performScrollTo().performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Não foi possível salvar o treino").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Treino Superior").assertIsDisplayed()

        // Limpa erro e salva com sucesso
        treinoRepo.erroSalvar = null
        composeTestRule.onNodeWithText("Salvar treino").performScrollTo().performClick()
        sincronizarUi()

        assertEquals(1, treinoRepo.treinosSalvos.size)
        assertEquals("Treino Superior", treinoRepo.treinosSalvos.first().nome)
        assertTrue(voltou)
    }

    // 6) Formulário de Login (inválido, erro de rede, carregando e válido)
    @Test
    fun loginScreen_exibeErrosDeValidacaoCredenciaisEConcluiLoginValido() {
        val authRepo = FakeAuthRepository(
            erroLogin = Falha.CredenciaisInvalidas(),
            atrasoMs = 40L,
        )
        val vm = LoginViewModel(authRepo)
        var logouComSucesso = false

        composeTestRule.setContent {
            MovvaTheme {
                LoginScreen(
                    viewModel = vm,
                    onLoginSuccess = { logouComSucesso = true },
                    onCreateAccountClick = {},
                )
            }
        }

        // Submissão vazia
        composeTestRule.onNodeWithText("Entrar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Informe e-mail e senha").assertIsDisplayed()

        // Submissão com credenciais erradas
        val inputs = composeTestRule.onAllNodes(hasSetTextAction())
        inputs[0].performTextInput("ana@movva.com")
        inputs[1].performTextInput("123456")

        composeTestRule.onNodeWithText("Entrar").performClick()
        composeTestRule.onNodeWithContentDescription("Entrando").assertIsDisplayed()
        sincronizarUi()
        composeTestRule.onNodeWithText("E-mail ou senha inválidos").assertIsDisplayed()

        // Sem conexão
        authRepo.erroLogin = Falha.SemConexao()
        composeTestRule.onNodeWithText("Entrar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Sem conexão com a internet. Verifique sua rede e tente novamente").assertIsDisplayed()

        // Servidor com erro 500: outra mensagem
        authRepo.erroLogin = Falha.RespostaInvalida(500)
        composeTestRule.onNodeWithText("Entrar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("O servidor está com problemas. Tente novamente em alguns minutos").assertIsDisplayed()

        // Corrige resposta no fake e entra com sucesso
        authRepo.erroLogin = null
        composeTestRule.onNodeWithText("Entrar").performClick()
        sincronizarUi()
        assertTrue(logouComSucesso)
    }

    // 7) Navegação entre abas, subtelas e AuthGate (Home <-> Treinos <-> TreinoDetalhe <-> Dieta <-> Desafios <-> Perfil -> Logout)
    @Test
    fun navegacao_authGateEMainScreenAlternamAbasSubtelasELogout() {
        val authRepo = FakeAuthRepository(atrasoMs = 20L)
        val perfilRepo = FakePerfilRepository(atrasoMs = 20L)
        val treinoExemplo = Treino(
            id = "t1",
            nome = "Treino A",
            tipo = "Musculação",
            duracaoMin = 40,
            data = "2026-10-16",
            observacoes = null,
        )
        val treinoRepo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Sucesso(listOf(treinoExemplo)),
            detalhePorId = mutableMapOf(
                "t1" to TreinoDetalhe(
                    id = "t1",
                    nome = "Treino A",
                    rotulo = "MUSCULAÇÃO",
                    duracaoEstimadaMin = 40,
                    exercicios = listOf(Exercicio("e1", "Agachamento", 2, 10, 40.0)),
                )
            ),
            atrasoMs = 20L,
        )
        val dietaRepo = FakeDietaRepository(DietasResultado.Sucesso(emptyList()), atrasoMs = 20L)
        val checkInRepo = FakeCheckInRepository(streak = 3, atrasoMs = 20L)

        val moduloTeste = module {
            single<AuthRepository> { authRepo }
            single<PerfilRepository> { perfilRepo }
            single<TreinoRepository> { treinoRepo }
            single<DietaRepository> { dietaRepo }
            single<CheckInRepository> { checkInRepo }
            single { ClipboardManager(RuntimeEnvironment.getApplication()) }

            viewModel { AuthGateViewModel(get()) }
            viewModel { LoginViewModel(get()) }
            viewModel { PerfilViewModel(get()) }
            viewModel { TreinoViewModel(get()) }
            viewModel { params -> TreinoDetalheViewModel(params.get(), get()) }
            viewModel { DietaViewModel(get(), get()) }
            viewModel { params -> RegistrarRefeicaoViewModel(params.get(), get()) }
            viewModel { CheckInViewModel(get(), get()) }
            viewModel { HomeViewModel(get(), get(), get(), get()) }
        }

        composeTestRule.setContent {
            KoinApplication(application = { modules(moduloTeste) }) {
                MovvaTheme {
                    AuthGate()
                }
            }
        }

        sincronizarUi()

        // Aba inicial padrão do MainScreen é Treinos ("Meus treinos")
        composeTestRule.onNodeWithText("Meus treinos").assertIsDisplayed()

        // Abre subtela de detalhe do treino e volta
        composeTestRule.onNodeWithText("Treino A").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Agachamento").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Meus treinos").assertIsDisplayed()

        // Abre subtela de criação de treino e volta
        composeTestRule.onNodeWithText("Adicionar treino").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Novo treino").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Meus treinos").assertIsDisplayed()

        // Navega para aba Dieta, abre Registrar refeição e volta
        composeTestRule.onNodeWithText("Dieta").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Minhas refeições").assertIsDisplayed()
        composeTestRule.onNodeWithText("Registrar refeição").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Adicionar alimento").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Minhas refeições").assertIsDisplayed()

        // Navega para aba Desafios (BlankScreen)
        composeTestRule.onNodeWithText("Desafios").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Desafios\nEm breve").assertIsDisplayed()

        // Navega para aba Início (HomeScreen) e usa atalho para Treinos
        composeTestRule.onNodeWithText("Início").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("🔥 3 dias seguidos").assertIsDisplayed()
        composeTestRule.onNodeWithText("+ Registrar treino").performScrollTo().performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Meus treinos").assertIsDisplayed()

        // Navega para aba Perfil e faz logout voltando ao Login
        composeTestRule.onNodeWithText("Perfil").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Ana Silva").assertIsDisplayed()
        composeTestRule.onNodeWithText("⎋").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Entrar").assertIsDisplayed()
    }

    // 8) Subtela: TreinoDetalheScreen (Carregando -> Erro -> Tentar novamente -> Vazio / Dados -> marcar série -> falha ao finalizar -> finalizar)
    @Test
    fun treinoDetalheScreen_exibeEstadosMarcaSerieEFinalizaTreino() {
        val detalheVazio = TreinoDetalhe(
            id = "t1",
            nome = "Treino Vazio",
            rotulo = "FORÇA",
            duracaoEstimadaMin = 30,
            exercicios = emptyList(),
        )
        val detalheComExercicio = TreinoDetalhe(
            id = "t1",
            nome = "Treino de Pernas",
            rotulo = "MUSCULAÇÃO",
            duracaoEstimadaMin = 50,
            exercicios = listOf(Exercicio("e1", "Agachamento", seriesPlanejadas = 1, repsPlanejadas = 10, cargaPlanejadaKg = 40.0)),
        )
        val treinoRepo = FakeTreinoRepository(
            detalhePorId = mutableMapOf("t1" to detalheVazio),
            erroDetalhe = Falha.SemConexao(),
            erroFinalizar = IllegalStateException("SQLiteFullException: disco cheio"),
            atrasoMs = 40L,
        )
        val vm = TreinoDetalheViewModel("t1", treinoRepo)

        composeTestRule.setContent {
            MovvaTheme {
                TreinoDetalheScreen(treinoId = "t1", onVoltar = {}, viewModel = vm)
            }
        }

        composeTestRule.onNodeWithContentDescription("Carregando treino").assertIsDisplayed()

        sincronizarUi()
        composeTestRule.onNodeWithText(Falha.SemConexao().mensagem).assertIsDisplayed()

        // Tentar novamente -> Vazio
        treinoRepo.erroDetalhe = null
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Nenhum exercício neste treino ainda").assertIsDisplayed()

        // Recarrega com exercício -> Dados
        treinoRepo.detalhePorId["t1"] = detalheComExercicio
        vm.carregar()
        sincronizarUi()

        composeTestRule.onNodeWithText("Agachamento").assertIsDisplayed().performClick()
        sincronizarUi()

        composeTestRule.onNodeWithContentDescription("Marcar série 1 como feita").performClick()
        sincronizarUi()

        // Falha ao finalizar mantém dados na tela
        composeTestRule.onNodeWithText("Finalizar treino").assertIsDisplayed().performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Não foi possível finalizar o treino").assertIsDisplayed()
        composeTestRule.onNodeWithText("Agachamento").assertIsDisplayed()

        // Finaliza com sucesso -> mostra ✓ Feito hoje
        treinoRepo.erroFinalizar = null
        composeTestRule.onNodeWithText("Finalizar treino").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("✓ Feito hoje").assertIsDisplayed()
        assertEquals(1, treinoRepo.execucoesFinalizadas.size)
    }

    // 9) Subtela: RegistrarRefeicaoScreen (Carregando -> Erro -> Tentar novamente -> Dados -> busca, remoção, erro ao salvar e salvamento)
    @Test
    fun registrarRefeicaoScreen_exibeCarregandoErroEditaItensESalvaRefeicao() {
        val arroz = CatalogoAlimentos.porId("arroz-branco")!!
        val frango = CatalogoAlimentos.porId("frango-grelhado")!!
        val dietaExistente = Dieta(
            id = "d-edit",
            tipoRefeicao = "Almoço",
            descricao = "Arroz branco cozido, Peito de frango grelhado",
            data = "2026-10-16",
            itens = listOf(arroz.item(150.0, null), frango.item(120.0, null)),
        )
        val dietaRepo = FakeDietaRepository(
            dietasPorId = mutableMapOf("d-edit" to dietaExistente),
            erroGetDieta = Falha.NaoEncontrado("Refeição não encontrada"),
            erroSalvar = IllegalStateException("SQLiteFullException: disco cheio"),
            atrasoMs = 30L,
        )
        val vm = RegistrarRefeicaoViewModel(RegistrarRefeicaoArgs(dietaId = "d-edit"), dietaRepo)
        var mensagemSalva: String? = null

        composeTestRule.setContent {
            MovvaTheme {
                RegistrarRefeicaoScreen(
                    args = RegistrarRefeicaoArgs(dietaId = "d-edit"),
                    onVoltar = {},
                    onSalvo = { mensagemSalva = it },
                    viewModel = vm,
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Carregando refeição").assertIsDisplayed()

        sincronizarUi()
        composeTestRule.onNodeWithText("Refeição não encontrada").assertIsDisplayed()

        // Tentar novamente carrega a refeição com os 2 itens
        dietaRepo.erroGetDieta = null
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Editar refeição").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Adicionados (2)"))
        composeTestRule.onNodeWithText("Adicionados (2)").assertIsDisplayed()

        // Remove um item
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Remover Peito de frango grelhado"))
        composeTestRule.onNodeWithContentDescription("Remover Peito de frango grelhado").performClick()
        sincronizarUi()

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Adicionados (1)"))
        composeTestRule.onNodeWithText("Adicionados (1)").assertIsDisplayed()

        // Busca um alimento pelo campo de busca
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasSetTextAction())
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextInput("Banana")
        sincronizarUi()
        composeTestRule.onNodeWithText("Banana prata").assertIsDisplayed()

        // Falha ao salvar mantém o item restante na lista
        composeTestRule.onNodeWithText("Salvar refeição").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Não foi possível salvar a refeição").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Adicionados (1)"))
        composeTestRule.onNodeWithText("Adicionados (1)").assertIsDisplayed()

        // Limpa erro e salva com sucesso
        dietaRepo.erroSalvar = null
        composeTestRule.onNodeWithText("Salvar refeição").performClick()
        sincronizarUi()

        assertEquals(1, dietaRepo.refeicoesSalvas.size)
        assertEquals("Almoço atualizado", mensagemSalva)
    }
}
