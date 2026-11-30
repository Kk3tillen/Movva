package br.com.movva.feature.checkin.domain

data class CheckInsMesResultado(
    val checkIns: List<CheckIn>,
    val cacheDesatualizado: Boolean = false,
    val erroRede: String? = null,
)

interface CheckInRepository {
    suspend fun getCheckInDeHoje(): CheckIn?
    suspend fun marcarTreinoFeito(data: String): Result<Unit>
    suspend fun marcarDietaSeguida(data: String): Result<Unit>
    suspend fun getStreakAtual(): Int
    suspend fun getCheckInsDoMes(ano: Int, mes: Int): CheckInsMesResultado
}
