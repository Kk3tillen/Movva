package br.com.movva.components.treino.data

import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Treino
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Todas as chamadas podem lançar exceções do supabase-kt/Ktor; o repositório as traduz para Falha.
interface TreinoRemoteDataSource {
    // upsert pelo id: reenviar um treino que já chegou ao servidor não duplica nem falha
    suspend fun upsert(userId: String, treino: Treino)
    suspend fun getTreinos(userId: String): List<Treino>
    suspend fun upsertExercicios(userId: String, exercicios: List<ExercicioDoTreino>)
    suspend fun getExercicios(treinoId: String): List<Exercicio>
    suspend fun upsertExecucao(userId: String, execucao: ExecucaoTreino)
    suspend fun getExecucoes(userId: String): List<ExecucaoTreino>
}

class TreinoRemoteDataSourceImpl(
    private val supabaseClient: SupabaseClient
) : TreinoRemoteDataSource {

    override suspend fun upsert(userId: String, treino: Treino) {
        supabaseClient.from("treinos").upsert(treino.toDto(userId))
    }

    override suspend fun getTreinos(userId: String): List<Treino> =
        supabaseClient.from("treinos")
            .select {
                filter { eq("usuario_id", userId) }
                order("data", Order.DESCENDING)
            }
            .decodeList<TreinoDto>()
            .map { it.toDomain() }

    override suspend fun upsertExercicios(userId: String, exercicios: List<ExercicioDoTreino>) {
        if (exercicios.isEmpty()) return
        supabaseClient.from("treino_exercicios").upsert(exercicios.map { it.toDto(userId) })
    }

    override suspend fun getExercicios(treinoId: String): List<Exercicio> =
        supabaseClient.from("treino_exercicios")
            .select {
                filter { eq("treino_id", treinoId) }
                order("ordem", Order.ASCENDING)
            }
            .decodeList<ExercicioDto>()
            .map { it.toDomain() }

    override suspend fun upsertExecucao(userId: String, execucao: ExecucaoTreino) {
        supabaseClient.from("treino_execucoes").upsert(
            ExecucaoDto(
                treinoId = execucao.treinoId,
                usuarioId = userId,
                data = execucao.data,
                series = execucao.series
            )
        ) {
            // uma execução por treino por dia
            onConflict = "treino_id,data"
        }
    }

    override suspend fun getExecucoes(userId: String): List<ExecucaoTreino> =
        supabaseClient.from("treino_execucoes")
            .select {
                filter { eq("usuario_id", userId) }
                order("data", Order.DESCENDING)
            }
            .decodeList<ExecucaoDto>()
            .map { it.toDomain() }
}

@Serializable
private data class ExecucaoDto(
    @SerialName("treino_id") val treinoId: String,
    @SerialName("usuario_id") val usuarioId: String,
    val data: String,
    val series: List<SerieRegistrada>,
) {
    fun toDomain() = ExecucaoTreino(treinoId = treinoId, data = data, series = series)
}

@Serializable
private data class ExercicioDto(
    val id: String,
    @SerialName("treino_id") val treinoId: String,
    @SerialName("usuario_id") val usuarioId: String,
    val ordem: Int,
    val nome: String,
    val series: Int,
    val reps: Int,
    @SerialName("carga_kg") val cargaKg: Double? = null,
) {
    fun toDomain() = Exercicio(
        id = id,
        nome = nome,
        seriesPlanejadas = series,
        repsPlanejadas = reps,
        cargaPlanejadaKg = cargaKg,
    )
}

private fun ExercicioDoTreino.toDto(userId: String) = ExercicioDto(
    id = exercicio.id,
    treinoId = treinoId,
    usuarioId = userId,
    ordem = ordem,
    nome = exercicio.nome,
    series = exercicio.seriesPlanejadas,
    reps = exercicio.repsPlanejadas,
    cargaKg = exercicio.cargaPlanejadaKg,
)

@Serializable
private data class TreinoDto(
    val id: String,
    @SerialName("usuario_id") val usuarioId: String,
    val nome: String,
    val tipo: String,
    @SerialName("duracao_min") val duracaoMin: Int? = null,
    val data: String,
    val observacoes: String? = null
) {
    fun toDomain() = Treino(
        id = id,
        nome = nome,
        tipo = tipo,
        duracaoMin = duracaoMin,
        data = data,
        observacoes = observacoes,
    )
}

private fun Treino.toDto(userId: String) = TreinoDto(
    id = id,
    usuarioId = userId,
    nome = nome,
    tipo = tipo,
    duracaoMin = duracaoMin,
    data = data,
    observacoes = observacoes,
)
