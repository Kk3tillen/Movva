package br.com.movva.feature.checkin.data

import br.com.movva.auth.domain.AuthRepository
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.StatusEnvio
import br.com.movva.core.domain.avisoDeCache
import br.com.movva.core.network.enviarOuDeixarPendente
import br.com.movva.core.network.paraFalha
import br.com.movva.core.network.tentar
import br.com.movva.core.util.dataDeHojeIso
import br.com.movva.core.util.diaAnteriorIso
import br.com.movva.core.util.diasNoMes
import br.com.movva.feature.checkin.domain.CheckIn
import br.com.movva.feature.checkin.domain.CheckInRepository
import br.com.movva.feature.checkin.domain.CheckInsMesResultado
import kotlinx.coroutines.CancellationException

// janela de dias usada tanto para sincronizar histórico recente quanto para limitar o cálculo da streak
private const val JANELA_STREAK_DIAS = 400

class CheckInRepositoryImpl(
    private val remoteDataSource: CheckInRemoteDataSource,
    private val localDataSource: CheckInLocalDataSource,
    private val authRepository: AuthRepository
) : CheckInRepository {

    override suspend fun getCheckInDeHoje(): CheckIn? {
        val userId = authRepository.currentUser()?.id ?: return null
        val hoje = dataDeHojeIso()

        val local = localDataSource.getCheckInDoDia(userId, hoje)

        // sem conexão, vale o que está no aparelho
        val remoto = tentar {
            enviarPendentes(userId)
            remoteDataSource.getCheckInDoDia(userId, hoje)
        }.getOrNull()
        if (remoto != null) {
            localDataSource.salvar(userId, remoto, sincronizado = true)
            return remoto
        }

        return local
    }

    override suspend fun getStreakAtual(): Int {
        val userId = authRepository.currentUser()?.id ?: return 0
        sincronizarRecentes(userId)

        var data = dataDeHojeIso()
        var checkIn = localDataSource.getCheckInDoDia(userId, data)

        // o dia de hoje só entra na contagem se já houve atividade; caso contrário
        // começa a contar de ontem para trás, sem considerar a streak quebrada
        if (checkIn?.temAtividade != true) {
            data = diaAnteriorIso(data)
            checkIn = localDataSource.getCheckInDoDia(userId, data)
        }

        var dias = 0
        while (checkIn?.temAtividade == true && dias < JANELA_STREAK_DIAS) {
            dias++
            data = diaAnteriorIso(data)
            checkIn = localDataSource.getCheckInDoDia(userId, data)
        }
        return dias
    }

    // devolve a falha quando não conseguiu atualizar pelo servidor (os dados do aparelho continuam valendo)
    private suspend fun sincronizarRecentes(userId: String): Falha? =
        tentar {
            enviarPendentes(userId)
            val desde = dataMaisAntigaDaJanela()
            remoteDataSource.getRecentes(userId, desde).forEach { checkIn ->
                localDataSource.salvar(userId, checkIn, sincronizado = true)
            }
        }.exceptionOrNull() as Falha?

    override suspend fun getCheckInsDoMes(ano: Int, mes: Int): CheckInsMesResultado {
        val userId = authRepository.currentUser()?.id ?: return CheckInsMesResultado(emptyList())
        val prefixo = "${ano.toString().padStart(4, '0')}-${mes.toString().padStart(2, '0')}"
        val inicio = "$prefixo-01"
        val fim = "$prefixo-${diasNoMes(mes, ano).toString().padStart(2, '0')}"

        val dentroDaJanela = fim >= dataMaisAntigaDaJanela()
        if (dentroDaJanela) {
            val falha = sincronizarRecentes(userId)
            val locais = localDataSource.getCheckInsNoIntervalo(userId, inicio, fim)
            return CheckInsMesResultado(
                checkIns = locais,
                cacheDesatualizado = falha != null,
                erroRede = falha?.avisoDeCache(),
            )
        }

        return try {
            val remotos = remoteDataSource.getPorIntervalo(userId, inicio, fim)
            remotos.forEach { checkIn ->
                localDataSource.salvar(userId, checkIn, sincronizado = true)
            }
            val locais = localDataSource.getCheckInsNoIntervalo(userId, inicio, fim)
            CheckInsMesResultado(checkIns = locais)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val falha = e.paraFalha()
            val locais = localDataSource.getCheckInsNoIntervalo(userId, inicio, fim)
            CheckInsMesResultado(
                checkIns = locais,
                cacheDesatualizado = true,
                erroRede = if (locais.isEmpty()) falha.mensagem else falha.avisoDeCache(),
            )
        }
    }

    private fun dataMaisAntigaDaJanela(): String {
        var data = dataDeHojeIso()
        repeat(JANELA_STREAK_DIAS) { data = diaAnteriorIso(data) }
        return data
    }

    override suspend fun marcarTreinoFeito(data: String): Result<StatusEnvio> = tentar {
        val userId = usuarioId()

        // preserva a dieta já marcada para o dia, se houver
        val existente = localDataSource.getCheckInDoDia(userId, data)
        val checkIn = CheckIn(
            data = data,
            treinoFeito = true,
            dietaSeguida = existente?.dietaSeguida ?: false,
        )

        salvarESincronizar(userId, checkIn)
    }

    override suspend fun marcarDietaSeguida(data: String): Result<StatusEnvio> = tentar {
        val userId = usuarioId()

        // preserva o treino já marcado para o dia, se houver
        val existente = localDataSource.getCheckInDoDia(userId, data)
        val checkIn = CheckIn(
            data = data,
            treinoFeito = existente?.treinoFeito ?: false,
            dietaSeguida = true,
        )

        salvarESincronizar(userId, checkIn)
    }

    private suspend fun usuarioId(): String =
        authRepository.currentUser()?.id ?: throw Falha.NaoAutenticado()

    private suspend fun salvarESincronizar(userId: String, checkIn: CheckIn): StatusEnvio {
        // 1) salva local primeiro: o check-in nunca se perde
        localDataSource.salvar(userId, checkIn, sincronizado = false)

        // 2) tenta enviar (upsert por usuario_id,data,grupo_id); se falhar, fica pendente
        return enviarOuDeixarPendente {
            remoteDataSource.upsert(userId, checkIn)
            localDataSource.marcarSincronizado(userId, checkIn.data)
        }
    }

    private suspend fun enviarPendentes(userId: String) {
        localDataSource.getNaoSincronizados(userId).forEach { checkIn ->
            remoteDataSource.upsert(userId, checkIn)
            localDataSource.marcarSincronizado(userId, checkIn.data)
        }
    }
}
