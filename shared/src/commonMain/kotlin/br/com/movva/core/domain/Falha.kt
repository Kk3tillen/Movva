package br.com.movva.core.domain

/**
 * Falhas que o domínio conhece. Os repositórios traduzem as exceções de rede/servidor
 * para uma destas (ver `core/network/TradutorDeFalhas.kt`), e a UI mostra [mensagem]
 * — nunca o texto cru da exceção original.
 */
sealed class Falha(val mensagem: String) : Exception(mensagem) {

    /** Sem internet, DNS não resolve, conexão caiu ou tempo esgotado. */
    class SemConexao : Falha("Sem conexão com a internet. Verifique sua rede e tente novamente.")

    /** O servidor respondeu, mas com erro (ex.: 500) ou com um corpo que não deu para ler. */
    class RespostaInvalida(val codigoHttp: Int? = null) :
        Falha("O servidor não respondeu como esperado. Tente novamente em alguns minutos.")

    class CredenciaisInvalidas : Falha("E-mail ou senha inválidos")

    class NaoAutenticado : Falha("Sua sessão terminou. Entre novamente.")

    class NaoEncontrado(mensagem: String) : Falha(mensagem)

    class Desconhecida : Falha("Algo deu errado. Tente novamente.")
}

/** Mensagem para a UI: a da [Falha] conhecida ou, para qualquer outro erro, a [padrao] da tela. */
fun Throwable.mensagemParaUsuario(padrao: String): String =
    (this as? Falha)?.takeUnless { it is Falha.Desconhecida }?.mensagem ?: padrao

/** Aviso mostrado quando a tela exibe o que estava salvo no aparelho porque o servidor falhou. */
fun Falha.avisoDeCache(): String = when (this) {
    is Falha.SemConexao -> "Sem conexão. Mostrando os dados salvos no aparelho, que podem estar desatualizados."
    is Falha.RespostaInvalida -> "O servidor está com problemas. Mostrando os dados salvos no aparelho, que podem estar desatualizados."
    else -> "Não foi possível atualizar. Mostrando os dados salvos no aparelho, que podem estar desatualizados."
}

/** Resultado de uma gravação: tudo é salvo no aparelho primeiro; o envio pode ficar para depois. */
sealed interface StatusEnvio {
    data object Enviado : StatusEnvio

    data class Pendente(val falha: Falha) : StatusEnvio {
        val aviso: String
            get() = when (falha) {
                is Falha.SemConexao -> "Sem conexão: salvo no aparelho, será enviado depois."
                is Falha.RespostaInvalida -> "Servidor com problemas: salvo no aparelho, será enviado depois."
                else -> "Salvo no aparelho, será enviado depois."
            }
    }
}

/** Aviso a mostrar depois de salvar, ou null quando foi enviado. */
val StatusEnvio.aviso: String?
    get() = (this as? StatusEnvio.Pendente)?.aviso
