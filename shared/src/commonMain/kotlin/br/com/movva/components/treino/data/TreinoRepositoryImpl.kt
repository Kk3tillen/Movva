package br.com.movva.components.treino.data

import br.com.movva.auth.domain.AuthRepository
import br.com.movva.components.treino.domain.Exercicio
import br.com.movva.components.treino.domain.Serie
import br.com.movva.components.treino.domain.Treino
import br.com.movva.components.treino.domain.TreinoDetalhe
import br.com.movva.components.treino.domain.TreinoRepository
import br.com.movva.components.treino.domain.TreinosResultado
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.StatusEnvio
import br.com.movva.core.domain.avisoDeCache
import br.com.movva.core.network.enviarOuDeixarPendente
import br.com.movva.core.network.paraFalha
import br.com.movva.core.network.tentar
import br.com.movva.core.util.dataDeHojeIso
import br.com.movva.feature.checkin.domain.CheckInRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class TreinoRepositoryImpl(
    private val remoteDataSource: TreinoRemoteDataSource,
    private val localDataSource: TreinoLocalDataSource,
    private val authRepository: AuthRepository,
    private val checkInRepository: CheckInRepository
) : TreinoRepository {

    override fun getTreinos(): Flow<TreinosResultado> = flow {
        val userId = authRepository.currentUser()?.id
            ?: run {
                emit(TreinosResultado.Erro(Falha.NaoAutenticado().mensagem))
                return@flow
            }

        // 1) mostra na hora o que está no aparelho
        val cache = treinosComExecucoes(userId)
        emit(TreinosResultado.Sucesso(cache))

        // 2) envia pendências e atualiza pelo servidor
        try {
            enviarPendentes(userId)
            val remotos = remoteDataSource.getTreinos(userId)
            remotos.forEach { localDataSource.salvar(userId, it, sincronizado = true) }
            // falha ao baixar execuções não impede a lista de treinos
            tentar {
                remoteDataSource.getExecucoes(userId).forEach {
                    localDataSource.salvarExecucao(userId, it, sincronizado = true)
                }
            }
            emit(TreinosResultado.Sucesso(treinosComExecucoes(userId)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val falha = e.paraFalha()
            // 3) servidor falhou: sem nada guardado é erro; com cache, marca como desatualizado
            if (cache.isEmpty()) {
                emit(TreinosResultado.Erro(falha.mensagem))
            } else {
                emit(TreinosResultado.Sucesso(cache, desatualizado = true, aviso = falha.avisoDeCache()))
            }
        }
    }

    private suspend fun treinosComExecucoes(userId: String): List<Treino> {
        val ultimas = localDataSource.getUltimasExecucoes(userId)
        return localDataSource.getTreinos(userId).map { it.copy(ultimaExecucao = ultimas[it.id]) }
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun salvar(
        nome: String,
        tipo: String,
        duracaoMin: Int?,
        observacoes: String?,
        exercicios: List<Exercicio>
    ): Result<StatusEnvio> = tentar {
        val userId = usuarioId()

        val treino = Treino(
            id = Uuid.random().toString(),
            nome = nome,
            tipo = tipo,
            duracaoMin = duracaoMin,
            data = dataDeHojeIso(),
            observacoes = observacoes
        )

        // 1) salva local primeiro: o treino nunca se perde
        localDataSource.salvar(userId, treino, sincronizado = false)
        localDataSource.salvarExercicios(userId, treino.id, exercicios, sincronizado = false)

        // 2) tenta enviar; se falhar, fica pendente e é reenviado (com upsert) na próxima carga
        enviarOuDeixarPendente {
            remoteDataSource.upsert(userId, treino)
            localDataSource.marcarSincronizado(treino.id)
            enviarExerciciosPendentes(userId)
        }
    }

    override suspend fun getTreinoDetalhe(id: String): Result<TreinoDetalhe> = tentar {
        val userId = usuarioId()
        val treino = localDataSource.getTreino(userId, id) ?: throw Falha.NaoEncontrado("Treino não encontrado")
        val hoje = dataDeHojeIso()
        val execucaoDeHoje = localDataSource.getExecucao(treino.id, hoje)
        val exercicios = getExercicios(userId, treino.id).map { exercicio ->
            val series = execucaoDeHoje?.series.orEmpty()
                .filter { it.exercicioId == exercicio.id }
                .map { Serie(it.numero, it.reps, it.cargaKg, it.concluida) }
            exercicio.copy(series = series)
        }

        TreinoDetalhe(
            id = treino.id,
            nome = treino.nome,
            rotulo = treino.tipo.uppercase(),
            duracaoEstimadaMin = treino.duracaoMin,
            exercicios = exercicios,
            ultimaExecucao = localDataSource.getUltimaExecucao(treino.id),
            feitoHoje = execucaoDeHoje != null,
        )
    }

    // Usa os exercícios do aparelho; só busca no servidor quando não há nenhum guardado.
    // Se o servidor falhar nesse caso, a falha sobe (a tela mostra sem conexão / servidor com problemas).
    private suspend fun getExercicios(userId: String, treinoId: String): List<Exercicio> {
        val locais = localDataSource.getExercicios(treinoId)
        if (locais.isNotEmpty()) return locais

        return remoteDataSource.getExercicios(treinoId).also {
            localDataSource.salvarExercicios(userId, treinoId, it, sincronizado = true)
        }
    }

    override suspend fun finalizarTreino(
        treinoId: String,
        exercicios: List<Exercicio>
    ): Result<StatusEnvio> = tentar {
        val userId = usuarioId()

        val execucao = ExecucaoTreino(
            treinoId = treinoId,
            data = dataDeHojeIso(),
            series = exercicios.flatMap { exercicio ->
                exercicio.series.map {
                    SerieRegistrada(exercicio.id, it.numero, it.reps, it.cargaKg, it.concluida)
                }
            }
        )
        localDataSource.salvarExecucao(userId, execucao, sincronizado = false)

        // o treino (se criado offline) precisa chegar antes da execução que aponta para ele
        val statusExecucao = enviarOuDeixarPendente {
            enviarTreinosPendentes(userId)
            enviarExerciciosPendentes(userId)
            enviarExecucoesPendentes(userId)
        }
        val statusCheckIn = checkInRepository.marcarTreinoFeito(execucao.data).getOrThrow()

        statusExecucao as? StatusEnvio.Pendente ?: statusCheckIn
    }

    private suspend fun usuarioId(): String =
        authRepository.currentUser()?.id ?: throw Falha.NaoAutenticado()


    private suspend fun enviarPendentes(userId: String) {
        enviarTreinosPendentes(userId)
        // falha nos exercícios/execuções não impede a sincronização da lista de treinos:
        // continuam pendentes e são reenviados na próxima carga
        tentar { enviarExerciciosPendentes(userId) }
        tentar { enviarExecucoesPendentes(userId) }
    }

    private suspend fun enviarTreinosPendentes(userId: String) {
        localDataSource.getNaoSincronizados(userId).forEach { treino ->
            remoteDataSource.upsert(userId, treino)
            localDataSource.marcarSincronizado(treino.id)
        }
    }

    private suspend fun enviarExerciciosPendentes(userId: String) {
        val treinosPendentes = localDataSource.getNaoSincronizados(userId).map { it.id }.toSet()
        val pendentes = localDataSource.getExerciciosNaoSincronizados(userId)
            .filter { it.treinoId !in treinosPendentes }
        if (pendentes.isEmpty()) return

        remoteDataSource.upsertExercicios(userId, pendentes)
        pendentes.forEach { localDataSource.marcarExercicioSincronizado(it.exercicio.id) }
    }

    private suspend fun enviarExecucoesPendentes(userId: String) {
        val treinosPendentes = localDataSource.getNaoSincronizados(userId).map { it.id }.toSet()
        localDataSource.getExecucoesNaoSincronizadas(userId)
            .filter { it.treinoId !in treinosPendentes }
            .forEach { execucao ->
                remoteDataSource.upsertExecucao(userId, execucao)
                localDataSource.marcarExecucaoSincronizada(execucao.treinoId, execucao.data)
            }
    }
}
