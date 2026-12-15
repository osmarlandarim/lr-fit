package app.lrfit.shared.domain

/**
 * RF10 — Validacoes de cadastro e login feitas no aparelho, antes de chamar o servidor.
 * As mensagens sao exibidas diretamente na tela.
 */
object ValidacaoConta {

    const val SENHA_MINIMO = 8

    private val regexEmail = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    /** Normaliza o e-mail digitado (espacos e maiusculas). */
    fun normalizarEmail(email: String): String = email.trim().lowercase()

    fun erroEmail(email: String): String? {
        val e = normalizarEmail(email)
        return when {
            e.isEmpty() -> "Informe o e-mail."
            !regexEmail.matches(e) -> "E-mail inválido."
            else -> null
        }
    }

    /** No login so exige a senha preenchida (contas antigas podem ter regras diferentes). */
    fun erroSenhaLogin(senha: String): String? =
        if (senha.isEmpty()) "Informe a senha." else null

    /** No cadastro e na troca de senha: minimo de [SENHA_MINIMO] caracteres, com letra e numero. */
    fun erroSenhaNova(senha: String): String? = when {
        senha.isEmpty() -> "Crie uma senha."
        senha.length < SENHA_MINIMO -> "A senha precisa ter pelo menos $SENHA_MINIMO caracteres."
        senha.none { it.isLetter() } || senha.none { it.isDigit() } -> "Use letras e números na senha."
        else -> null
    }

    fun erroConfirmacao(senha: String, confirmacao: String): String? =
        if (senha != confirmacao) "As senhas não conferem." else null

    fun erroNome(nome: String): String? =
        if (nome.isBlank()) "Informe seu nome." else null
}
