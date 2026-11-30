package br.com.movva.components.treino

import br.com.movva.components.treino.data.ExecucaoTreino
import br.com.movva.components.treino.data.ExercicioDoTreino
import br.com.movva.components.treino.data.TreinoLocalDataSource
import br.com.movva.components.treino.data.TreinoRemoteDataSource
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Treino

class FakeTreinoLocalDataSource : TreinoLocalDataSource {
    private val salvos = mutableMapOf<String, Treino>()
    private val sincronizados = mutableSetOf<String>()
    private val exercicios = mutableMapOf<String, List<ExercicioDoTreino>>()
    private val exerciciosSincronizados = mutableSetOf<String>()
    private val execucoes = mutableMapOf<Pair<String, String>, ExecucaoTreino>()
    private val execucoesSincronizadas = mutableSetOf<Pair<String, String>>()

    override suspend fun getTreinos(userId: String): List<Treino> = salvos.values.toList()

    override suspend fun getTreino(userId: String, id: String): Treino? = salvos[id]

    override suspend fun getNaoSincronizados(userId: String): List<Treino> =
        salvos.values.filter { it.id !in sincronizados }

    override suspend fun salvar(userId: String, treino: Treino, sincronizado: Boolean) {
        salvos[treino.id] = treino
        if (sincronizado) sincronizados.add(treino.id) else sincronizados.remove(treino.id)
    }

    override suspend fun marcarSincronizado(id: String) {
        sincronizados.add(id)
    }

    override suspend fun getExercicios(treinoId: String): List<Exercicio> =
        exercicios[treinoId]?.sortedBy { it.ordem }?.map { it.exercicio } ?: emptyList()

    override suspend fun getExerciciosNaoSincronizados(userId: String): List<ExercicioDoTreino> =
        exercicios.values.flatten().filter { it.exercicio.id !in exerciciosSincronizados }

    override suspend fun salvarExercicios(
        userId: String,
        treinoId: String,
        exercicios: List<Exercicio>,
        sincronizado: Boolean,
    ) {
        val lista = exercicios.mapIndexed { idx, ex -> ExercicioDoTreino(treinoId, idx, ex) }
        this.exercicios[treinoId] = lista
        lista.forEach {
            if (sincronizado) exerciciosSincronizados.add(it.exercicio.id)
            else exerciciosSincronizados.remove(it.exercicio.id)
        }
    }

    override suspend fun marcarExercicioSincronizado(id: String) {
        exerciciosSincronizados.add(id)
    }

    override suspend fun getExecucao(treinoId: String, data: String): ExecucaoTreino? =
        execucoes[treinoId to data]

    override suspend fun getUltimaExecucao(treinoId: String): String? =
        execucoes.values.filter { it.treinoId == treinoId }.maxOfOrNull { it.data }

    override suspend fun getUltimasExecucoes(userId: String): Map<String, String> =
        execucoes.values.groupBy { it.treinoId }.mapValues { (_, list) -> list.maxOf { it.data } }

    override suspend fun getExecucoesNaoSincronizadas(userId: String): List<ExecucaoTreino> =
        execucoes.entries.filter { (chave, _) -> chave !in execucoesSincronizadas }.map { it.value }

    override suspend fun salvarExecucao(userId: String, execucao: ExecucaoTreino, sincronizado: Boolean) {
        val chave = execucao.treinoId to execucao.data
        execucoes[chave] = execucao
        if (sincronizado) execucoesSincronizadas.add(chave) else execucoesSincronizadas.remove(chave)
    }

    override suspend fun marcarExecucaoSincronizada(treinoId: String, data: String) {
        execucoesSincronizadas.add(treinoId to data)
    }
}

class FakeTreinoRemoteDataSource(
    var falharAoEnviar: Boolean = false,
    var falharAoLer: Boolean = false,
) : TreinoRemoteDataSource {
    val inseridos = mutableListOf<Treino>()
    val exerciciosEnviados = mutableListOf<ExercicioDoTreino>()
    val execucoesEnviadas = mutableListOf<ExecucaoTreino>()

    override suspend fun inserir(userId: String, treino: Treino) {
        if (falharAoEnviar) throw RuntimeException("sem conexão")
        inseridos.add(treino)
    }

    override suspend fun getTreinos(userId: String): List<Treino> {
        if (falharAoLer) throw RuntimeException("sem conexão")
        return inseridos.toList()
    }

    override suspend fun upsertExercicios(userId: String, exercicios: List<ExercicioDoTreino>) {
        if (falharAoEnviar) throw RuntimeException("sem conexão")
        exerciciosEnviados.addAll(exercicios)
    }

    override suspend fun getExercicios(treinoId: String): List<Exercicio> {
        if (falharAoLer) throw RuntimeException("sem conexão")
        return exerciciosEnviados.filter { it.treinoId == treinoId }.map { it.exercicio }
    }

    override suspend fun upsertExecucao(userId: String, execucao: ExecucaoTreino) {
        if (falharAoEnviar) throw RuntimeException("sem conexão")
        execucoesEnviadas.add(execucao)
    }

    override suspend fun getExecucoes(userId: String): List<ExecucaoTreino> {
        if (falharAoLer) throw RuntimeException("sem conexão")
        return execucoesEnviadas.toList()
    }
}
