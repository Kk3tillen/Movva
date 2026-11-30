package br.com.movva.domain

import br.com.movva.components.dieta.domain.NovaDietaForm
import br.com.movva.components.dieta.domain.validarNovaDieta
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.ExercicioForm
import br.com.movva.components.treino.domain.NovoTreinoForm
import br.com.movva.components.treino.domain.Serie
import br.com.movva.components.treino.domain.TreinoDetalhe
import br.com.movva.components.treino.domain.validarNovoTreino
import br.com.movva.components.treino.ui.RegistroTreino
import br.com.movva.core.util.validarData
import br.com.movva.feature.checkin.domain.CheckIn
import br.com.movva.feature.checkin.domain.calcularStreak
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuncoesPurasTest {

    // --- RegistroTreino (iniciar, alternarSerie, progresso) ---

    private val treinoBase = TreinoDetalhe(
        id = "t1",
        nome = "Superior",
        rotulo = "MUSCULAÇÃO",
        duracaoEstimadaMin = 45,
        exercicios = listOf(
            Exercicio(id = "ex1", nome = "Supino reto", seriesPlanejadas = 2, repsPlanejadas = 10, cargaPlanejadaKg = 40.0),
            Exercicio(id = "ex2", nome = "Remada curvada", seriesPlanejadas = 2, repsPlanejadas = 12, cargaPlanejadaKg = 35.5),
        ),
    )

    @Test
    fun registroTreino_iniciar_criaSeriesPlanejadasComValoresAlvoOuPreservaRegistradas() {
        val iniciado = RegistroTreino.iniciar(treinoBase)

        assertEquals(2, iniciado.total)
        assertEquals(0, iniciado.concluidos)
        assertEquals(0f, iniciado.progresso)
        assertEquals(2, iniciado.exercicios[0].series.size)
        assertEquals("10", iniciado.exercicios[0].series[0].reps)
        assertEquals("40", iniciado.exercicios[0].series[0].carga)
        assertEquals("35.5", iniciado.exercicios[1].series[0].carga)

        val jaRegistrado = treinoBase.copy(
            exercicios = listOf(
                treinoBase.exercicios[0].copy(
                    series = listOf(Serie(numero = 1, reps = 8, cargaKg = 45.0, concluida = true))
                )
            )
        )
        val retomado = RegistroTreino.iniciar(jaRegistrado)
        assertEquals(1, retomado.exercicios[0].series.size)
        assertTrue(retomado.exercicios[0].series[0].concluida)
        assertEquals(1f, retomado.progresso)
    }

    @Test
    fun registroTreino_alternarSerieEProgresso_concluiExercicioEAbreProximoPendente() {
        var registro = RegistroTreino.iniciar(treinoBase).alternarExpandido("ex1")
        assertEquals("ex1", registro.expandidoId)

        // Marca primeira série: exercício ainda não está 100% concluído
        registro = registro.alternarSerie("ex1", 0)
        assertTrue(registro.exercicios[0].series[0].concluida)
        assertFalse(registro.exercicios[0].concluido)
        assertEquals(0f, registro.progresso)

        // Marca segunda série: conclui ex1 (progresso = 0.5) e expande ex2 automaticamente
        registro = registro.alternarSerie("ex1", 1)
        assertTrue(registro.exercicios[0].concluido)
        assertEquals(0.5f, registro.progresso)
        assertEquals("ex2", registro.expandidoId)

        // Conclui ex2: progresso chega a 1.0 e não há próximo pendente
        registro = registro.alternarSerie("ex2", 0).alternarSerie("ex2", 1)
        assertEquals(1f, registro.progresso)
        assertNull(registro.expandidoId)
    }

    @Test
    fun registroTreino_alternarSerie_ignoraSerieComRepsInvalidasEReiniciarVoltaAoPlanejado() {
        val iniciado = RegistroTreino.iniciar(treinoBase)
            .alterarReps("ex1", 0, "0")
        val aposTentativa = iniciado.alternarSerie("ex1", 0)

        assertFalse(aposTentativa.exercicios[0].series[0].concluida)
        assertFalse(aposTentativa.temSeriesRegistradas)

        val comSerieFeita = RegistroTreino.iniciar(treinoBase).alternarSerie("ex1", 0)
        assertTrue(comSerieFeita.temSeriesRegistradas)
        assertFalse(comSerieFeita.reiniciar().temSeriesRegistradas)
    }

    // --- validarNovoTreino ---

    @Test
    fun validarNovoTreino_rejeitaCamposInvalidosEAceitaFormularioValido() {
        val vazio = validarNovoTreino(NovoTreinoForm())
        assertTrue(vazio.temErro)
        assertNotNull(vazio.nome)
        assertNotNull(vazio.tipo)
        assertNotNull(vazio.exerciciosVazios)

        val comExercicioInvalido = validarNovoTreino(
            NovoTreinoForm(
                nome = "Pernas",
                tipo = "Musculação",
                duracao = "-10",
                exercicios = listOf(ExercicioForm(id = "1", nome = "", series = "0", reps = "abc", carga = "xyz")),
            )
        )
        assertTrue(comExercicioInvalido.temErro)
        assertNotNull(comExercicioInvalido.duracao)
        assertTrue(comExercicioInvalido.exercicios.first().temErro)

        val valido = validarNovoTreino(
            NovoTreinoForm(
                nome = "Pernas",
                tipo = "Musculação",
                duracao = "50",
                exercicios = listOf(ExercicioForm(id = "1", nome = "Agachamento", series = "4", reps = "10", carga = "42,5")),
            )
        )
        assertFalse(valido.temErro)
    }

    // --- validarNovaDieta & validarData ---

    @Test
    fun validarData_validaFormatoMesesEDiasBissextos() {
        assertNull(validarData("2026-10-16"))
        assertNull(validarData("2024-02-29")) // 2024 é bissexto

        assertEquals("Use o formato AAAA-MM-DD", validarData("16/10/2026"))
        assertEquals("Mês inválido", validarData("2026-13-10"))
        assertEquals("Dia inválido", validarData("2026-02-29")) // 2026 não é bissexto
        assertEquals("Dia inválido", validarData("2026-04-31")) // abril tem 30 dias
    }

    @Test
    fun validarNovaDieta_rejeitaCamposVaziosEDataInvalidaEAceitaValida() {
        val invalida = validarNovaDieta(NovaDietaForm(tipoRefeicao = "", descricao = "  ", data = "2026-02-30"))
        assertTrue(invalida.temErro)
        assertNotNull(invalida.tipoRefeicao)
        assertNotNull(invalida.descricao)
        assertEquals("Dia inválido", invalida.data)

        val valida = validarNovaDieta(
            NovaDietaForm(
                tipoRefeicao = "Almoço",
                descricao = "Arroz, feijão e frango",
                data = "2026-10-16",
            )
        )
        assertFalse(valida.temErro)
    }

    // --- calcularStreak ---

    @Test
    fun calcularStreak_contaSequenciaConsecutivaSemQuebrarAntesDoFimDeHoje() {
        assertEquals(0, calcularStreak("2026-10-16", emptyList()))

        val comHoje = listOf(
            CheckIn("2026-10-16", treinoFeito = true, dietaSeguida = false),
            CheckIn("2026-10-15", treinoFeito = false, dietaSeguida = true),
            CheckIn("2026-10-14", treinoFeito = true, dietaSeguida = true),
        )
        assertEquals(3, calcularStreak("2026-10-16", comHoje))

        // Sem registro hoje, mas ontem e anteontem feitos: mantém 2 dias seguidos
        val semHojeMasOntemFeito = listOf(
            CheckIn("2026-10-15", treinoFeito = true, dietaSeguida = false),
            CheckIn("2026-10-14", treinoFeito = false, dietaSeguida = true),
        )
        assertEquals(2, calcularStreak("2026-10-16", semHojeMasOntemFeito))

        // Quebra no primeiro dia sem atividade
        val comLacuna = listOf(
            CheckIn("2026-10-16", treinoFeito = true, dietaSeguida = false),
            CheckIn("2026-10-15", treinoFeito = false, dietaSeguida = false),
            CheckIn("2026-10-14", treinoFeito = true, dietaSeguida = true),
        )
        assertEquals(1, calcularStreak("2026-10-16", comLacuna))
    }
}
