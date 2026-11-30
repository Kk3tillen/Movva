package br.com.movva.components.treino.domain

import br.com.movva.core.domain.StatusEnvio
import kotlinx.coroutines.flow.Flow

sealed interface TreinosResultado {
    /**
     * [desatualizado] = true quando a lista veio do aparelho porque a atualização pelo servidor falhou;
     * [aviso] explica o motivo (sem conexão x servidor com problemas).
     */
    data class Sucesso(
        val treinos: List<Treino>,
        val desatualizado: Boolean = false,
        val aviso: String? = null,
    ) : TreinosResultado
    data class Erro(val mensagem: String) : TreinosResultado
}

interface TreinoRepository {
    fun getTreinos(): Flow<TreinosResultado>
    suspend fun salvar(
        nome: String,
        tipo: String,
        duracaoMin: Int?,
        observacoes: String?,
        exercicios: List<Exercicio> = emptyList()
    ): Result<StatusEnvio>
    suspend fun getTreinoDetalhe(id: String): Result<TreinoDetalhe>
    suspend fun finalizarTreino(treinoId: String, exercicios: List<Exercicio>): Result<StatusEnvio>
}
