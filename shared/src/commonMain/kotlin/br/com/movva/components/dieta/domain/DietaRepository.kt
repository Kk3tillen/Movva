package br.com.movva.components.dieta.domain

import br.com.movva.core.domain.StatusEnvio
import kotlinx.coroutines.flow.Flow

sealed interface DietasResultado {
    /** Ver [br.com.movva.components.treino.domain.TreinosResultado.Sucesso] sobre [desatualizado] e [aviso]. */
    data class Sucesso(
        val dietas: List<Dieta>,
        val desatualizado: Boolean = false,
        val aviso: String? = null,
    ) : DietasResultado
    data class Erro(val mensagem: String) : DietasResultado
}

data class RefeicaoSalva(
    val dieta: Dieta,
    val status: StatusEnvio,
)

interface DietaRepository {
    fun getDietas(): Flow<DietasResultado>
    suspend fun getDieta(id: String): Result<Dieta>
    suspend fun getRefeicaoDeHoje(tipoRefeicao: String): Dieta?
    suspend fun salvarRefeicao(
        id: String?,
        tipoRefeicao: String,
        itens: List<ItemRefeicao>
    ): Result<RefeicaoSalva>

    suspend fun marcarFeitaHoje(dietaId: String, feita: Boolean): Result<StatusEnvio>
    suspend fun getAlimentosFrequentes(limite: Int): List<String>
}
