package br.com.movva.components.perfil

import br.com.movva.components.perfil.data.PerfilLocalDataSource
import br.com.movva.components.perfil.data.PerfilRemoteDataSource
import br.com.movva.components.perfil.data.PerfilRepositoryImpl
import br.com.movva.components.perfil.domain.Perfil
import br.com.movva.components.perfil.domain.PerfilResultado
import br.com.movva.feature.checkin.FakeAuthRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import br.com.movva.fakes.erroSemConexao
import br.com.movva.core.domain.Falha
import br.com.movva.core.domain.avisoDeCache

private class FakePerfilLocalDataSource : PerfilLocalDataSource {
    private val salvos = mutableMapOf<String, Perfil>()

    override suspend fun getPerfil(userId: String): Perfil? = salvos[userId]

    override suspend fun salvarPerfil(userId: String, perfil: Perfil) {
        salvos[userId] = perfil
    }
}

private class FakePerfilRemoteDataSource(
    var perfilRemoto: Perfil? = Perfil("Ana Silva", "#MOV_ANA", "ana"),
    var falharAoLer: Boolean = false,
    // qual falha simular: sem conexão (padrão) ou resposta inválida
    var erro: () -> Exception = ::erroSemConexao,
) : PerfilRemoteDataSource {
    override suspend fun getPerfil(userId: String): Perfil {
        if (falharAoLer) throw erro()
        return perfilRemoto ?: throw IllegalStateException("Perfil não encontrado")
    }
}

class PerfilRepositoryTest {

    @Test
    fun getPerfil_comConexao_salvaNoLocalEEmiteDados() = runTest {
        val local = FakePerfilLocalDataSource()
        val remoto = FakePerfilRemoteDataSource(
            perfilRemoto = Perfil("Déborah", "#MOV_DEB", "deb")
        )
        val repositorio = PerfilRepositoryImpl(remoto, local, FakeAuthRepository())

        val emissoes = repositorio.getPerfil().toList()

        val sucesso = assertIs<PerfilResultado.Sucesso>(emissoes.last())
        assertEquals("Déborah", sucesso.perfil.nome)
        assertEquals(sucesso.perfil, local.getPerfil("user-1"))
    }

    @Test
    fun getPerfil_semConexaoComCache_devolvePerfilSalvoLocalmente() = runTest {
        val local = FakePerfilLocalDataSource()
        val cache = Perfil("Ana Cache", "#MOV_CACHE", "ana")
        local.salvarPerfil("user-1", cache)
        val remoto = FakePerfilRemoteDataSource(falharAoLer = true)
        val repositorio = PerfilRepositoryImpl(remoto, local, FakeAuthRepository())

        val emissoes = repositorio.getPerfil().toList()

        assertEquals(2, emissoes.size)
        val sucesso = assertIs<PerfilResultado.Sucesso>(emissoes.last())
        assertEquals(cache, sucesso.perfil)
        assertEquals(true, sucesso.desatualizado)
        assertEquals(Falha.SemConexao().avisoDeCache(), sucesso.aviso)
    }

    @Test
    fun getPerfil_semConexaoESemCache_emiteErro() = runTest {
        val local = FakePerfilLocalDataSource()
        val remoto = FakePerfilRemoteDataSource(falharAoLer = true)
        val repositorio = PerfilRepositoryImpl(remoto, local, FakeAuthRepository())

        val emissoes = repositorio.getPerfil().toList()

        assertEquals(1, emissoes.size)
        val erro = assertIs<PerfilResultado.Erro>(emissoes.first())
        assertEquals(Falha.SemConexao().mensagem, erro.mensagem)
    }

    @Test
    fun getPerfil_semUsuarioLogado_emiteErro() = runTest {
        val repositorio = PerfilRepositoryImpl(
            FakePerfilRemoteDataSource(),
            FakePerfilLocalDataSource(),
            FakeAuthRepository(usuario = null),
        )

        val emissoes = repositorio.getPerfil().toList()

        assertEquals(1, emissoes.size)
        assertIs<PerfilResultado.Erro>(emissoes.first())
    }
}
