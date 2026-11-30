package br.com.movva.fakes

import br.com.movva.auth.domain.AuthRepository
import br.com.movva.auth.domain.LoggedInUser
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietaRepository
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.dieta.domain.ItemRefeicao
import br.com.movva.components.dieta.domain.descricao
import br.com.movva.components.perfil.domain.Perfil
import br.com.movva.components.perfil.domain.PerfilRepository
import br.com.movva.components.perfil.domain.PerfilResultado
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinoDetalhe
import br.com.movva.components.treino.domain.TreinoRepository
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.feature.checkin.domain.CheckIn
import br.com.movva.feature.checkin.domain.CheckInRepository
import br.com.movva.feature.checkin.domain.CheckInsMesResultado
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class FakeAuthRepository(
    var usuario: LoggedInUser? = LoggedInUser(id = "user-1", nome = "Ana", userTag = "#MOV_ANA"),
    var atrasoMs: Long = 50L,
    var erroLogin: Throwable? = null,
) : AuthRepository {

    val loginsRealizados = mutableListOf<Pair<String, String>>()
    var logoutsRealizados: Int = 0

    override suspend fun login(email: String, senha: String): Result<Unit> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroLogin?.let { return Result.failure(it) }
        loginsRealizados.add(email to senha)
        return Result.success(Unit)
    }

    override suspend fun logout() {
        if (atrasoMs > 0) delay(atrasoMs)
        logoutsRealizados++
        usuario = null
    }

    override suspend fun currentUser(): LoggedInUser? {
        if (atrasoMs > 0) delay(atrasoMs)
        return usuario
    }
}

class FakePerfilRepository(
    var resultado: PerfilResultado = PerfilResultado.Sucesso(
        Perfil(nome = "Ana Silva", userTag = "#MOV_ANA", avatarId = "ana")
    ),
    var atrasoMs: Long = 50L,
) : PerfilRepository {

    override fun getPerfil(): Flow<PerfilResultado> = flow {
        if (atrasoMs > 0) delay(atrasoMs)
        emit(resultado)
    }
}

class FakeTreinoRepository(
    var resultadoLista: TreinosResultado = TreinosResultado.Sucesso(emptyList()),
    var detalhePorId: MutableMap<String, TreinoDetalhe> = mutableMapOf(),
    var atrasoMs: Long = 50L,
    var erroDetalhe: String? = null,
    var erroSalvar: String? = null,
    var erroFinalizar: String? = null,
) : TreinoRepository {

    val treinosSalvos = mutableListOf<Treino>()
    val exerciciosSalvosPorTreino = mutableMapOf<String, List<Exercicio>>()
    val execucoesFinalizadas = mutableListOf<Pair<String, List<Exercicio>>>()

    override fun getTreinos(): Flow<TreinosResultado> = flow {
        if (atrasoMs > 0) delay(atrasoMs)
        emit(resultadoLista)
    }

    override suspend fun salvar(
        nome: String,
        tipo: String,
        duracaoMin: Int?,
        observacoes: String?,
        exercicios: List<Exercicio>,
    ): Result<Unit> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroSalvar?.let { return Result.failure(IllegalStateException(it)) }
        val novo = Treino(
            id = "treino-${treinosSalvos.size + 1}",
            nome = nome,
            tipo = tipo,
            duracaoMin = duracaoMin,
            data = "2026-10-16",
            observacoes = observacoes,
        )
        treinosSalvos.add(novo)
        exerciciosSalvosPorTreino[novo.id] = exercicios
        val atuais = (resultadoLista as? TreinosResultado.Sucesso)?.treinos.orEmpty()
        resultadoLista = TreinosResultado.Sucesso(atuais + novo)
        return Result.success(Unit)
    }

    override suspend fun getTreinoDetalhe(id: String): Result<TreinoDetalhe> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroDetalhe?.let { return Result.failure(IllegalStateException(it)) }
        val detalhe = detalhePorId[id]
            ?: return Result.failure(IllegalStateException("Treino não encontrado"))
        return Result.success(detalhe)
    }

    override suspend fun finalizarTreino(treinoId: String, exercicios: List<Exercicio>): Result<Unit> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroFinalizar?.let { return Result.failure(IllegalStateException(it)) }
        execucoesFinalizadas.add(treinoId to exercicios)
        return Result.success(Unit)
    }
}

class FakeDietaRepository(
    var resultadoLista: DietasResultado = DietasResultado.Sucesso(emptyList()),
    var dietasPorId: MutableMap<String, Dieta> = mutableMapOf(),
    var refeicaoDeHojePorTipo: MutableMap<String, Dieta> = mutableMapOf(),
    var alimentosFrequentes: List<String> = emptyList(),
    var atrasoMs: Long = 50L,
    var erroGetDieta: String? = null,
    var erroSalvar: String? = null,
    var erroMarcarFeita: String? = null,
) : DietaRepository {

    val refeicoesSalvas = mutableListOf<Dieta>()
    val marcacoesFeitas = mutableListOf<Pair<String, Boolean>>()

    override fun getDietas(): Flow<DietasResultado> = flow {
        if (atrasoMs > 0) delay(atrasoMs)
        emit(resultadoLista)
    }

    override suspend fun getDieta(id: String): Result<Dieta> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroGetDieta?.let { return Result.failure(IllegalStateException(it)) }
        val dieta = dietasPorId[id]
            ?: return Result.failure(IllegalStateException("Refeição não encontrada"))
        return Result.success(dieta)
    }

    override suspend fun getRefeicaoDeHoje(tipoRefeicao: String): Dieta? {
        if (atrasoMs > 0) delay(atrasoMs)
        return refeicaoDeHojePorTipo[tipoRefeicao]
    }

    override suspend fun salvarRefeicao(
        id: String?,
        tipoRefeicao: String,
        itens: List<ItemRefeicao>,
    ): Result<Dieta> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroSalvar?.let { return Result.failure(IllegalStateException(it)) }
        val dieta = Dieta(
            id = id ?: "dieta-${refeicoesSalvas.size + 1}",
            tipoRefeicao = tipoRefeicao,
            descricao = itens.descricao(),
            data = "2026-10-16",
            itens = itens,
        )
        refeicoesSalvas.add(dieta)
        dietasPorId[dieta.id] = dieta
        return Result.success(dieta)
    }

    override suspend fun marcarFeitaHoje(dietaId: String, feita: Boolean): Result<Unit> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroMarcarFeita?.let { return Result.failure(IllegalStateException(it)) }
        marcacoesFeitas.add(dietaId to feita)
        return Result.success(Unit)
    }

    override suspend fun getAlimentosFrequentes(limite: Int): List<String> {
        if (atrasoMs > 0) delay(atrasoMs)
        return alimentosFrequentes.take(limite)
    }
}

class FakeCheckInRepository(
    var streak: Int = 0,
    var checkInHoje: CheckIn? = null,
    var porMes: MutableMap<Pair<Int, Int>, CheckInsMesResultado> = mutableMapOf(),
    var atrasoMs: Long = 50L,
    var erroLeitura: String? = null,
    var erroEscrita: String? = null,
) : CheckInRepository {

    val treinosFeitosMarcados = mutableListOf<String>()
    val dietasSeguidasMarcadas = mutableListOf<String>()

    override suspend fun getCheckInDeHoje(): CheckIn? {
        if (atrasoMs > 0) delay(atrasoMs)
        erroLeitura?.let { throw IllegalStateException(it) }
        return checkInHoje
    }

    override suspend fun marcarTreinoFeito(data: String): Result<Unit> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroEscrita?.let { return Result.failure(IllegalStateException(it)) }
        treinosFeitosMarcados.add(data)
        checkInHoje = CheckIn(data = data, treinoFeito = true, dietaSeguida = checkInHoje?.dietaSeguida ?: false)
        return Result.success(Unit)
    }

    override suspend fun marcarDietaSeguida(data: String): Result<Unit> {
        if (atrasoMs > 0) delay(atrasoMs)
        erroEscrita?.let { return Result.failure(IllegalStateException(it)) }
        dietasSeguidasMarcadas.add(data)
        checkInHoje = CheckIn(data = data, treinoFeito = checkInHoje?.treinoFeito ?: false, dietaSeguida = true)
        return Result.success(Unit)
    }

    override suspend fun getStreakAtual(): Int {
        if (atrasoMs > 0) delay(atrasoMs)
        erroLeitura?.let { throw IllegalStateException(it) }
        return streak
    }

    override suspend fun getCheckInsDoMes(ano: Int, mes: Int): CheckInsMesResultado {
        if (atrasoMs > 0) delay(atrasoMs)
        erroLeitura?.let { throw IllegalStateException(it) }
        return porMes[ano to mes] ?: CheckInsMesResultado(emptyList())
    }
}
