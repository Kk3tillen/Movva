package br.com.movva.components.dieta.data

import br.com.movva.auth.domain.AuthRepository
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.components.dieta.domain.DietaRepository
import br.com.movva.components.dieta.domain.DietasResultado
import br.com.movva.components.dieta.domain.ItemRefeicao
import br.com.movva.components.dieta.domain.RefeicaoSalva
import br.com.movva.components.dieta.domain.descricao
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

class DietaRepositoryImpl(
    private val remoteDataSource: DietaRemoteDataSource,
    private val localDataSource: DietaLocalDataSource,
    private val authRepository: AuthRepository,
    private val checkInRepository: CheckInRepository
) : DietaRepository {

    override fun getDietas(): Flow<DietasResultado> = flow {
        val userId = authRepository.currentUser()?.id
            ?: run {
                emit(DietasResultado.Erro(Falha.NaoAutenticado().mensagem))
                return@flow
            }

        val cache = dietasComFeitas(userId)
        emit(DietasResultado.Sucesso(cache))

        try {
            enviarPendentes(userId)
            val remotas = remoteDataSource.getDietas(userId)
            remotas.forEach { dieta ->
                localDataSource.salvar(userId, dieta, sincronizado = true)
                dieta.ultimaVezFeita?.let { dataFeita ->
                    localDataSource.salvarFeita(
                        userId,
                        RefeicaoFeita(dietaId = dieta.id, data = dataFeita, feita = true),
                        sincronizado = true,
                    )
                }
            }
            emit(DietasResultado.Sucesso(dietasComFeitas(userId)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val falha = e.paraFalha()
            if (cache.isEmpty()) {
                emit(DietasResultado.Erro(falha.mensagem))
            } else {
                emit(DietasResultado.Sucesso(cache, desatualizado = true, aviso = falha.avisoDeCache()))
            }
        }
    }

    private suspend fun dietasComFeitas(userId: String): List<Dieta> {
        val hoje = dataDeHojeIso()
        val ultimas = localDataSource.getUltimasFeitas(userId)
        return localDataSource.getDietas(userId).map {
            val ultima = ultimas[it.id]
            it.copy(feitaHoje = ultima == hoje, ultimaVezFeita = ultima)
        }
    }

    override suspend fun marcarFeitaHoje(dietaId: String, feita: Boolean): Result<StatusEnvio> = tentar {
        val userId = usuarioId()
        val marcacao = RefeicaoFeita(dietaId = dietaId, data = dataDeHojeIso(), feita = feita)
        localDataSource.salvarFeita(userId, marcacao, sincronizado = false)

        val status = enviarOuDeixarPendente {
            // a refeição (se criada offline) precisa existir no servidor antes de ser marcada
            enviarRefeicoesPendentes(userId)
            remoteDataSource.marcarUltimaVezFeita(dietaId, if (feita) marcacao.data else null)
            localDataSource.marcarFeitaSincronizada(dietaId, marcacao.data)
        }

        if (feita) {
            val statusCheckIn = checkInRepository.marcarDietaSeguida(marcacao.data).getOrThrow()
            status as? StatusEnvio.Pendente ?: statusCheckIn
        } else {
            status
        }
    }

    override suspend fun getDieta(id: String): Result<Dieta> = tentar {
        localDataSource.getDieta(usuarioId(), id) ?: throw Falha.NaoEncontrado("Refeição não encontrada")
    }

    override suspend fun getRefeicaoDeHoje(tipoRefeicao: String): Dieta? {
        val userId = authRepository.currentUser()?.id ?: return null
        return localDataSource.getDietasDoDia(userId, dataDeHojeIso())
            .firstOrNull { it.tipoRefeicao == tipoRefeicao }
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun salvarRefeicao(
        id: String?,
        tipoRefeicao: String,
        itens: List<ItemRefeicao>
    ): Result<RefeicaoSalva> = tentar {
        val userId = usuarioId()
        val existente = id?.let { localDataSource.getDieta(userId, it) }

        val dieta = Dieta(
            id = existente?.id ?: Uuid.random().toString(),
            tipoRefeicao = tipoRefeicao,
            descricao = itens.descricao(),
            data = existente?.data ?: dataDeHojeIso(),
            itens = itens
        )

        // 1) salva local primeiro: a refeição nunca se perde
        localDataSource.salvar(userId, dieta, sincronizado = false)

        // 2) tenta enviar (upsert pelo id); se falhar, fica pendente e é reenviada depois
        val status = enviarOuDeixarPendente {
            remoteDataSource.upsert(userId, dieta)
            localDataSource.marcarSincronizado(dieta.id)
        }

        // registrar não marca check-in: isso acontece ao marcar a refeição como feita
        RefeicaoSalva(dieta, status)
    }

    override suspend fun getAlimentosFrequentes(limite: Int): List<String> {
        val userId = authRepository.currentUser()?.id ?: return emptyList()
        val itens = localDataSource.getDietas(userId).flatMap { it.itens }
        val contagem = itens.groupingBy { it.alimentoId }.eachCount()
        return itens.map { it.alimentoId }
            .distinct()
            .sortedByDescending { contagem[it] ?: 0 }
            .take(limite)
    }

    private suspend fun usuarioId(): String =
        authRepository.currentUser()?.id ?: throw Falha.NaoAutenticado()


    private suspend fun enviarRefeicoesPendentes(userId: String) {
        localDataSource.getNaoSincronizados(userId).forEach { dieta ->
            remoteDataSource.upsert(userId, dieta)
            localDataSource.marcarSincronizado(dieta.id)
        }
    }

    private suspend fun enviarPendentes(userId: String) {
        enviarRefeicoesPendentes(userId)
        localDataSource.getFeitasNaoSincronizadas(userId).forEach { marcacao ->
            remoteDataSource.marcarUltimaVezFeita(
                marcacao.dietaId,
                if (marcacao.feita) marcacao.data else null,
            )
            localDataSource.marcarFeitaSincronizada(marcacao.dietaId, marcacao.data)
        }
    }
}
