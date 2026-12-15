package app.lrfit.shared.auth

import kotlinx.coroutines.flow.StateFlow

/** Estado da sessao do usuario no aparelho. */
sealed interface EstadoSessao {
    /** Lendo a sessao salva no aparelho. */
    data object Carregando : EstadoSessao
    data object Deslogado : EstadoSessao
    data class Logado(
        val usuarioId: String,
        val email: String?,
        /** Foto da conta Google, quando a pessoa entrou com o Google. */
        val fotoUrl: String? = null,
        /** Formas de entrar ligadas a conta: "email", "google". */
        val provedores: List<String> = emptyList(),
    ) : EstadoSessao
}

/** Resultado de uma operacao de conta. */
sealed interface ResultadoAuth {
    data object Sucesso : ResultadoAuth
    /** Cadastro feito, mas o e-mail precisa ser confirmado antes do primeiro login. */
    data object ConfirmarEmail : ResultadoAuth
    data class Falha(val erro: ErroAuth) : ResultadoAuth
}

/** Erros conhecidos, com a mensagem mostrada ao usuario. */
enum class ErroAuth(val mensagem: String) {
    CREDENCIAIS_INVALIDAS("E-mail ou senha incorretos."),
    EMAIL_NAO_CONFIRMADO("Confirme seu e-mail pelo link que enviamos antes de entrar."),
    EMAIL_JA_CADASTRADO("Já existe uma conta com este e-mail. Tente entrar ou recuperar a senha."),
    SENHA_FRACA("Senha fraca. Use pelo menos 8 caracteres com letras e números."),
    SENHA_IGUAL("A nova senha precisa ser diferente da atual."),
    EMAIL_INVALIDO("E-mail inválido."),
    MUITAS_TENTATIVAS("Muitas tentativas. Aguarde alguns minutos e tente de novo."),
    SEM_CONEXAO("Sem conexão com a internet. Verifique e tente de novo."),
    DESCONHECIDO("Não foi possível concluir. Tente de novo em instantes."),
}

/**
 * RF10 — Login e conta: e-mail e senha ou Google.
 */
interface AuthRepositorio {
    val estado: StateFlow<EstadoSessao>

    suspend fun entrar(email: String, senha: String): ResultadoAuth

    /**
     * Entra (ou cria a conta) com o ID token do Google. [nonce] e o valor bruto; o Google recebeu o hash.
     * Conta com o mesmo e-mail ja cadastrado por senha e vinculada pelo Supabase.
     */
    suspend fun entrarComGoogle(idToken: String, nonce: String): ResultadoAuth

    suspend fun cadastrar(nome: String, email: String, senha: String): ResultadoAuth

    /** Envia o e-mail com o link para criar uma nova senha. */
    suspend fun enviarRecuperacaoSenha(email: String): ResultadoAuth

    /** Define a nova senha depois que o link de recuperacao abriu o app (sessao temporaria ativa). */
    suspend fun definirNovaSenha(senha: String): ResultadoAuth

    suspend fun sair()

    /** LGPD — Todos os dados da conta em JSON (texto formatado), ou o erro. */
    suspend fun exportarDados(): Result<String>

    /**
     * LGPD — Apaga os arquivos (fotos, PDFs), a conta e todos os dados no Supabase e encerra a sessao.
     * Os dados guardados no aparelho ficam por conta do app.
     */
    suspend fun excluirConta(): ResultadoAuth
}
