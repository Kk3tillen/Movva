package br.com.movva.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import br.com.movva.AuthGate
import br.com.movva.auth.AuthGateViewModel
import br.com.movva.auth.LoginScreen
import br.com.movva.auth.LoginViewModel
import br.com.movva.auth.domain.AuthRepository
import br.com.movva.auth.domain.InvalidCredentialsException
import br.com.movva.components.dieta.domain.CatalogoAlimentos
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietaRepository
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.dieta.ui.DietaViewModel
import br.com.movva.components.dieta.ui.DietasScreen
import br.com.movva.components.dieta.ui.RegistrarRefeicaoArgs
import br.com.movva.components.dieta.ui.RegistrarRefeicaoViewModel
import br.com.movva.components.perfil.domain.Perfil
import br.com.movva.components.perfil.domain.PerfilRepository
import br.com.movva.components.perfil.domain.PerfilResultado
import br.com.movva.components.perfil.ui.PerfilScreen
import br.com.movva.components.perfil.ui.PerfilViewModel
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinoRepository
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.components.treino.ui.NovoTreinoScreen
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
        composeTestRule.waitForIdle()
        testDispatcher.scheduler.advanceUntilIdle()
        composeTestRule.waitForIdle()
    }

    // 1) Tela principal: HomeScreen (carregando -> sucesso com streak, resumo de hoje e calendário + estado vazio)
    @Test
    fun homeScreen_exibeCarregandoEstadoVazioEResumoDeSucesso() {
        val authRepo = FakeAuthRepository(atrasoMs = 50L)
        val checkInRepo = FakeCheckInRepository(streak = 0, checkInHoje = null, atrasoMs = 50L)
        val treinoRepo = FakeTreinoRepository(TreinosResultado.Sucesso(emptyList()), atrasoMs = 50L)
        val dietaRepo = FakeDietaRepository(DietasResultado.Sucesso(emptyList()), atrasoMs = 50L)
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

        // Sem dados hoje -> mostra estado Vazio da Home
        composeTestRule.onNodeWithText("Você ainda não tem registros hoje").assertIsDisplayed()
        composeTestRule.onNodeWithText("🔥 Comece sua streak hoje").assertIsDisplayed()

        // Configura dados de hoje e recarrega -> Sucesso
        checkInRepo.streak = 5
        checkInRepo.checkInHoje = CheckIn("2026-10-16", treinoFeito = true, dietaSeguida = true)
        checkInRepo.porMes[2026 to 10] = CheckInsMesResultado(listOf(checkInRepo.checkInHoje!!))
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
    }

    // 2) Tela principal: TreinosScreen (estados de Erro -> Tentar novamente -> Vazio -> Dados)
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

    // 3) Tela principal: DietasScreen (estados de Erro, Vazio e seleção de refeição)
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

        composeTestRule.onNodeWithText("Finalizar dieta de hoje 🔥").assertIsDisplayed()
    }

    // 4) Tela principal: PerfilScreen (estados de Erro -> Tentar novamente -> Dados)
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

        sincronizarUi()
        composeTestRule.onNodeWithText("Não foi possível carregar o perfil").assertIsDisplayed()

        perfilRepo.resultado = PerfilResultado.Sucesso(
            Perfil(nome = "Déborah Macedo", userTag = "#MOV_DEB", avatarId = "deb")
        )
        composeTestRule.onNodeWithText("Tentar novamente").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Déborah Macedo").assertIsDisplayed()
        composeTestRule.onNodeWithText("#MOV_DEB").assertIsDisplayed()
    }

    // 5) Formulário inválido e válido: NovoTreinoScreen
    @Test
    fun novoTreinoScreen_bloqueiaFormularioInvalidoESalvaFormularioValido() {
        val treinoRepo = FakeTreinoRepository(atrasoMs = 40L)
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

        composeTestRule.onNodeWithText("Salvar treino").performScrollTo().performClick()
        sincronizarUi()

        assertEquals(1, treinoRepo.treinosSalvos.size)
        assertEquals("Treino Superior", treinoRepo.treinosSalvos.first().nome)
        assertTrue(voltou)
    }

    // 6) Formulário de Login (inválido e válido)
    @Test
    fun loginScreen_exibeErrosDeValidacaoCredenciaisEConcluiLoginValido() {
        val authRepo = FakeAuthRepository(
            erroLogin = InvalidCredentialsException(),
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
        sincronizarUi()
        composeTestRule.onNodeWithText("E-mail ou senha inválidos").assertIsDisplayed()

        // Corrige resposta no fake e entra com sucesso
        authRepo.erroLogin = null
        composeTestRule.onNodeWithText("Entrar").performClick()
        sincronizarUi()
        assertTrue(logouComSucesso)
    }

    // 7) Navegação entre abas, subtelas e AuthGate (Home <-> Treinos <-> Dieta <-> Desafios <-> Perfil -> Logout)
    @Test
    fun navegacao_authGateEMainScreenAlternamAbasSubtelasELogout() {
        val authRepo = FakeAuthRepository(atrasoMs = 20L)
        val perfilRepo = FakePerfilRepository(atrasoMs = 20L)
        val treinoRepo = FakeTreinoRepository(TreinosResultado.Sucesso(emptyList()), atrasoMs = 20L)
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

        // Abre subtela de criação de treino e volta
        composeTestRule.onNodeWithText("Adicionar treino").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Novo treino").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Voltar").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Meus treinos").assertIsDisplayed()

        // Navega para aba Dieta
        composeTestRule.onNodeWithText("Dieta").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Minhas refeições").assertIsDisplayed()

        // Navega para aba Desafios (BlankScreen)
        composeTestRule.onNodeWithText("Desafios").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Desafios\nEm breve").assertIsDisplayed()

        // Navega para aba Início (HomeScreen)
        composeTestRule.onNodeWithText("Início").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("🔥 3 dias seguidos").assertIsDisplayed()

        // Navega para aba Perfil e faz logout voltando ao Login
        composeTestRule.onNodeWithText("Perfil").performClick()
        sincronizarUi()
        composeTestRule.onNodeWithText("Ana Silva").assertIsDisplayed()
        composeTestRule.onNodeWithText("⎋").performClick()
        sincronizarUi()

        composeTestRule.onNodeWithText("Entrar").assertIsDisplayed()
    }
}
