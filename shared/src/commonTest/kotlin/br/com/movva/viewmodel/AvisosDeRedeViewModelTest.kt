package br.com.movva.viewmodel

import app.cash.turbine.test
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
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.components.treino.ui.TreinoViewModel
import br.com.movva.components.treino.ui.TreinosUiState
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.StatusEnvio
import br.com.movva.core.domain.avisoDeCache
import br.com.movva.fakes.FakeCheckInRepository
import br.com.movva.fakes.FakeDietaRepository
import br.com.movva.fakes.FakePerfilRepository
import br.com.movva.fakes.FakeTreinoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** As telas mostram o aviso de "dados desatualizados" e o de "salvo no aparelho". */
@OptIn(ExperimentalCoroutinesApi::class)
class AvisosDeRedeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val avisoSemRede = Falha.SemConexao().avisoDeCache()
    private val pendenteSemRede = StatusEnvio.Pendente(Falha.SemConexao())

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun treinos_listaDoCacheMostraAviso() = runTest(testDispatcher) {
        val treino = Treino("t1", "Corrida", "Cardio", 30, "2026-10-16", null)
        val repo = FakeTreinoRepository(
            resultadoLista = TreinosResultado.Sucesso(listOf(treino), desatualizado = true, aviso = avisoSemRede),
        )
        val vm = TreinoViewModel(repo)

        vm.treinosState.test {
            awaitItem()
            vm.carregarTreinos()
            val dados = assertIs<TreinosUiState.Dados>(expectMostRecentItemAfterIdle())
            assertEquals(avisoSemRede, dados.aviso)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun novoTreino_salvoSemConexao_avisaQueSeraEnviadoDepois() = runTest(testDispatcher) {
        val repo = FakeTreinoRepository(statusEnvio = pendenteSemRede)
        val vm = TreinoViewModel(repo)
        vm.onNomeChange("Pernas")
        vm.onTipoChange("Força")
        vm.onAdicionarExercicio()
        val exercicio = vm.formState.value.form.exercicios.first()
        vm.onExercicioChange(exercicio.copy(nome = "Agachamento", series = "3", reps = "10"))

        vm.salvar()
        advanceUntilIdle()

        val estado = vm.formState.value
        assertTrue(estado.salvo)
        assertEquals("Sem conexão: salvo no aparelho, será enviado depois.", estado.avisoEnvio)
        // o treino aparece na lista (veio do aparelho)
        assertEquals(1, repo.treinosSalvos.size)
    }

    @Test
    fun dietas_listaDoCacheMostraAviso() = runTest(testDispatcher) {
        val dieta = Dieta("d1", "Almoço", "Arroz", "2026-10-16")
        val repo = FakeDietaRepository(
            resultadoLista = DietasResultado.Sucesso(listOf(dieta), desatualizado = true, aviso = avisoSemRede),
        )
        val vm = DietaViewModel(repo, FakeCheckInRepository())

        vm.carregarDietas()
        advanceUntilIdle()

        assertEquals(avisoSemRede, assertIs<DietasUiState.Dados>(vm.dietasState.value).aviso)
    }

    @Test
    fun registrarRefeicao_salvaSemConexao_mensagemAvisaQueSeraEnviadaDepois() = runTest(testDispatcher) {
        val repo = FakeDietaRepository(statusEnvio = pendenteSemRede)
        val vm = RegistrarRefeicaoViewModel(RegistrarRefeicaoArgs(tipoInicial = TipoRefeicao.ALMOCO), repo)
        advanceUntilIdle()
        vm.onAlimentoClick(CatalogoAlimentos.porId("arroz-branco")!!)
        vm.onConfirmarQuantidade()

        vm.salvar()
        advanceUntilIdle()

        val dados = assertIs<RegistrarRefeicaoUiState.Dados>(vm.uiState.value)
        assertEquals("Almoço registrado. Sem conexão: salvo no aparelho, será enviado depois.", dados.mensagemSalvo)
    }

    @Test
    fun perfil_doCacheMostraAviso() = runTest(testDispatcher) {
        val repo = FakePerfilRepository(
            resultado = PerfilResultado.Sucesso(Perfil("Ana", "#MOV_ANA", "ana"), desatualizado = true, aviso = avisoSemRede),
        )
        val vm = PerfilViewModel(repo)
        advanceUntilIdle()

        assertEquals(avisoSemRede, assertIs<PerfilUiState.Dados>(vm.uiState.value).aviso)
    }

    private suspend fun app.cash.turbine.ReceiveTurbine<TreinosUiState>.expectMostRecentItemAfterIdle(): TreinosUiState {
        testDispatcher.scheduler.advanceUntilIdle()
        return expectMostRecentItem()
    }
}
