package app.lrfit.shared.domain

/** RF01 — Exercicio criado pela usuaria quando nao encontra o que precisa no catalogo. */
object CadastroExercicio {

    /** Incremento padrao dos botoes +/- de peso (RF04), pelo equipamento. */
    fun incrementoPadrao(equipamento: Equipamento): Double = when (equipamento) {
        Equipamento.HALTER -> 1.0
        Equipamento.MAQUINA -> 5.0
        Equipamento.KETTLEBELL -> 4.0
        Equipamento.PESO_CORPORAL -> 1.0
        Equipamento.BARRA, Equipamento.CABO, Equipamento.OUTRO -> 2.5
    }

    /** Remove espacos extras e poe a primeira letra em maiuscula: "  rosca   scott" -> "Rosca scott". */
    fun normalizarNome(nome: String): String =
        nome.trim().replace(Regex("\\s+"), " ").replaceFirstChar { it.uppercaseChar() }

    /** Mensagem de erro, ou nulo se puder salvar. */
    fun validar(nome: String, musculoPrincipal: String?, incrementoKg: Double?, existentes: Collection<Exercicio>): String? {
        val limpo = normalizarNome(nome)
        return when {
            limpo.length < 3 -> "Digite o nome do exercício."
            limpo.length > 80 -> "Use um nome com até 80 caracteres."
            musculoPrincipal == null -> "Escolha o músculo principal."
            incrementoKg == null || incrementoKg <= 0.0 || incrementoKg > 50.0 -> "O incremento deve ficar entre 0,1 e 50 kg."
            existentes.any { chave(it.nome) == chave(limpo) } -> "Já existe um exercício com esse nome. Procure por ele na lista."
            else -> null
        }
    }

    /** Comparacao sem acentos, maiusculas e espacos extras. */
    fun chave(nome: String): String = semAcentos(nome.trim().lowercase().replace(Regex("\\s+"), " "))

    private val acentos = mapOf(
        'á' to 'a', 'à' to 'a', 'â' to 'a', 'ã' to 'a', 'ä' to 'a',
        'é' to 'e', 'ê' to 'e', 'è' to 'e', 'ë' to 'e',
        'í' to 'i', 'î' to 'i', 'ì' to 'i', 'ï' to 'i',
        'ó' to 'o', 'ô' to 'o', 'õ' to 'o', 'ò' to 'o', 'ö' to 'o',
        'ú' to 'u', 'û' to 'u', 'ù' to 'u', 'ü' to 'u',
        'ç' to 'c', 'ñ' to 'n',
    )

    private fun semAcentos(texto: String): String = texto.map { acentos[it] ?: it }.joinToString("")
}
