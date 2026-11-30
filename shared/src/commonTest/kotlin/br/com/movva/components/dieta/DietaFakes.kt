package br.com.movva.components.dieta

import br.com.movva.components.dieta.data.DietaLocalDataSource
import br.com.movva.components.dieta.data.DietaRemoteDataSource
import br.com.movva.components.dieta.data.RefeicaoFeita
import br.com.movva.components.dieta.domain.Dieta
import br.com.movva.fakes.erroSemConexao

class FakeDietaLocalDataSource : DietaLocalDataSource {
    private val salvos = mutableMapOf<String, Dieta>()
    private val sincronizados = mutableSetOf<String>()
    private val feitas = mutableMapOf<Pair<String, String>, RefeicaoFeita>()
    private val feitasSincronizadas = mutableSetOf<Pair<String, String>>()

    override suspend fun getDietas(userId: String): List<Dieta> = salvos.values.toList()

    override suspend fun getDieta(userId: String, id: String): Dieta? = salvos[id]

    override suspend fun getDietasDoDia(userId: String, data: String): List<Dieta> =
        salvos.values.filter { it.data == data }

    override suspend fun getNaoSincronizados(userId: String): List<Dieta> =
        salvos.values.filter { it.id !in sincronizados }

    override suspend fun salvar(userId: String, dieta: Dieta, sincronizado: Boolean) {
        salvos[dieta.id] = dieta
        if (sincronizado) sincronizados.add(dieta.id) else sincronizados.remove(dieta.id)
    }

    override suspend fun marcarSincronizado(id: String) {
        sincronizados.add(id)
    }

    override suspend fun getUltimasFeitas(userId: String): Map<String, String> =
        feitas.values
            .filter { it.feita }
            .groupBy { it.dietaId }
            .mapValues { (_, list) -> list.maxOf { it.data } }

    override suspend fun salvarFeita(userId: String, marcacao: RefeicaoFeita, sincronizado: Boolean) {
        val chave = marcacao.dietaId to marcacao.data
        feitas[chave] = marcacao
        if (sincronizado) feitasSincronizadas.add(chave) else feitasSincronizadas.remove(chave)
    }

    override suspend fun getFeitasNaoSincronizadas(userId: String): List<RefeicaoFeita> =
        feitas.entries
            .filter { (chave, _) -> chave !in feitasSincronizadas }
            .map { it.value }

    override suspend fun marcarFeitaSincronizada(dietaId: String, data: String) {
        feitasSincronizadas.add(dietaId to data)
    }
}

class FakeDietaRemoteDataSource(
    var falharAoEnviar: Boolean = false,
    var falharAoLer: Boolean = false,
    // qual falha simular: sem conexão (padrão) ou resposta inválida
    var erro: () -> Exception = ::erroSemConexao,
) : DietaRemoteDataSource {
    val inseridas = mutableListOf<Dieta>()
    val ultimasFeitasEnviadas = mutableMapOf<String, String?>()

    override suspend fun upsert(userId: String, dieta: Dieta) {
        if (falharAoEnviar) throw erro()
        inseridas.removeAll { it.id == dieta.id }
        inseridas.add(dieta)
    }

    override suspend fun getDietas(userId: String): List<Dieta> {
        if (falharAoLer) throw erro()
        return inseridas.toList()
    }

    override suspend fun marcarUltimaVezFeita(dietaId: String, data: String?) {
        if (falharAoEnviar) throw erro()
        ultimasFeitasEnviadas[dietaId] = data
    }
}
