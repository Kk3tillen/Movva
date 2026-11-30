package br.com.movva.components.dieta.data

import br.com.movva.components.dieta.domain.Dieta
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Todas as chamadas podem lançar exceções do supabase-kt/Ktor; o repositório as traduz para Falha.
interface DietaRemoteDataSource {
    suspend fun upsert(userId: String, dieta: Dieta)
    suspend fun getDietas(userId: String): List<Dieta>
    suspend fun marcarUltimaVezFeita(dietaId: String, data: String?)
}

class DietaRemoteDataSourceImpl(
    private val supabaseClient: SupabaseClient
) : DietaRemoteDataSource {

    // upsert pelo id: a mesma refeição pode ser editada depois de enviada
    override suspend fun upsert(userId: String, dieta: Dieta) {
        supabaseClient.from("dietas").upsert(dieta.toDto(userId))
    }

    override suspend fun getDietas(userId: String): List<Dieta> =
        supabaseClient.from("dietas")
            .select {
                filter { eq("usuario_id", userId) }
                order("data", Order.DESCENDING)
            }
            .decodeList<DietaDto>()
            .map { it.toDomain() }

    override suspend fun marcarUltimaVezFeita(dietaId: String, data: String?) {
        supabaseClient.from("dietas").update(
            UltimaVezFeitaDto(ultimaVezFeita = data)
        ) {
            filter { eq("id", dietaId) }
        }
    }
}

@Serializable
private data class UltimaVezFeitaDto(
    @SerialName("ultima_vez_feita") val ultimaVezFeita: String?
)

@Serializable
private data class DietaDto(
    val id: String,
    @SerialName("usuario_id") val usuarioId: String,
    @SerialName("tipo_refeicao") val tipoRefeicao: String,
    val descricao: String,
    val data: String,
    val itens: List<ItemRefeicaoDto> = emptyList(),
    @SerialName("ultima_vez_feita") val ultimaVezFeita: String? = null,
) {
    fun toDomain() = Dieta(
        id = id,
        tipoRefeicao = tipoRefeicao,
        descricao = descricao,
        data = data,
        itens = itens.map { it.toDomain() },
        ultimaVezFeita = ultimaVezFeita,
    )
}

private fun Dieta.toDto(userId: String) = DietaDto(
    id = id,
    usuarioId = userId,
    tipoRefeicao = tipoRefeicao,
    descricao = descricao,
    data = data,
    itens = itens.map { it.toDto() },
    ultimaVezFeita = ultimaVezFeita,
)
