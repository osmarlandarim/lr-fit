package app.lrfit.shared.domain

/**
 * RF01 — Liga o nome de um exercicio do PDF a um exercicio do app.
 *
 * IGUAL: mesmo nome (ou sinonimo, ou associacao feita antes pela usuaria).
 * PARECIDO: provavelmente o mesmo exercicio com outro nome; a usuaria confere.
 * NOVO: nao achou; o app sugere musculo e equipamento para criar.
 */
object CasamentoExercicio {

    enum class Tipo { IGUAL, PARECIDO, NOVO }

    data class Resultado(
        val tipo: Tipo,
        /** Exercicio sugerido (nulo em NOVO). */
        val exercicioId: String?,
        /** Para criar o exercicio quando for NOVO. */
        val musculoSugerido: String?,
        val equipamentoSugerido: Equipamento,
    )

    private const val MINIMO_PARECIDO = 0.5

    private val palavrasVazias = setOf("de", "da", "do", "das", "dos", "na", "no", "nas", "nos", "com", "em", "a", "o", "e", "ou", "para", "pra")
    private val trocas = mapOf(
        "polia" to "cabo", "inverso" to "invertido", "halteres" to "halter", "sentada" to "sentado",
        "deitada" to "deitado", "maquinas" to "maquina", "barras" to "barra",
    )

    /** Chave usada nas associacoes salvas ("nome do PDF" -> exercicio). */
    fun chave(nome: String): String = CadastroExercicio.chave(nome)

    fun sugerir(nome: String, exercicios: Collection<Exercicio>, apelidos: Map<String, String> = emptyMap()): Resultado {
        val k = chave(nome)
        val equipamento = equipamento(k)
        val musculo = musculo(k)
        val ativos = exercicios.filter { !it.arquivado }

        apelidos[k]?.let { id -> if (ativos.any { it.id == id }) return Resultado(Tipo.IGUAL, id, musculo, equipamento) }

        val alvo = tokens(k)
        var melhor: Exercicio? = null
        var melhorNota = 0.0
        for (e in ativos) {
            val nomes = listOf(e.nome) + e.sinonimos
            if (nomes.any { chave(it) == k || tokens(chave(it)) == alvo }) return Resultado(Tipo.IGUAL, e.id, musculo, equipamento)
            val nota = nomes.maxOf { nota(alvo, tokens(chave(it))) } -
                (if (equipamento != Equipamento.OUTRO && e.equipamento != equipamento) 0.3 else 0.0) +
                (if (musculo != null && e.musculoPrincipal == musculo) 0.05 else 0.0)
            if (nota > melhorNota) {
                melhorNota = nota
                melhor = e
            }
        }
        return if (melhor != null && melhorNota >= MINIMO_PARECIDO) {
            Resultado(Tipo.PARECIDO, melhor.id, musculo, equipamento)
        } else {
            Resultado(Tipo.NOVO, null, musculo, equipamento)
        }
    }

    private fun tokens(chave: String): Set<String> =
        chave.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() && it !in palavrasVazias }.map { trocas[it] ?: it }.toSet()

    /** Semelhanca entre os conjuntos de palavras, com bonus quando um contem o outro. */
    private fun nota(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val comuns = a.intersect(b).size.toDouble()
        val jaccard = comuns / a.union(b).size
        val contem = a.containsAll(b) || b.containsAll(a)
        return jaccard + if (contem) 0.3 else 0.0
    }

    private fun equipamento(k: String): Equipamento = when {
        "maquina" in k || "articulad" in k || "smith" in k || "hack" in k || "leg press" in k || "cadeira" in k || "mesa" in k -> Equipamento.MAQUINA
        "polia" in k || "cabo" in k || "cross" in k -> Equipamento.CABO
        "halter" in k -> Equipamento.HALTER
        "barra" in k -> Equipamento.BARRA
        "kettlebell" in k -> Equipamento.KETTLEBELL
        "dead bug" in k || "prancha" in k || "flexao" in k || "step" in k -> Equipamento.PESO_CORPORAL
        else -> Equipamento.OUTRO
    }

    /** Musculo provavel pelo nome; a ordem importa (o mais especifico primeiro). */
    private val musculos = listOf(
        "panturrilha" to "panturrilhas",
        "rosca de punho" to "antebracos", "punho" to "antebracos",
        "crucifixo inv" to "deltoides", "elevacao lateral" to "deltoides", "elevacao frontal" to "deltoides",
        "desenvolvimento" to "deltoides", "face pull" to "deltoides",
        "encolhimento" to "trapezio",
        "elevacao pelvica" to "gluteos", "hip thrust" to "gluteos", "gluteo" to "gluteos", "abdutora" to "gluteos",
        "extensao de quadril" to "gluteos", "coice" to "gluteos",
        "adutora" to "adutores",
        "flexora" to "posteriores", "romeno" to "posteriores", "stiff" to "posteriores", "terra" to "posteriores",
        "agach" to "quadriceps", "hack" to "quadriceps", "leg press" to "quadriceps", "extensora" to "quadriceps",
        "afundo" to "quadriceps", "bulgaro" to "quadriceps", "step" to "quadriceps",
        "abdominal" to "abdomen", "dead bug" to "abdomen", "pallof" to "abdomen", "prancha" to "abdomen", "crunch" to "abdomen",
        "obliquo" to "obliquos", "lombar" to "lombar",
        "puxada" to "dorsais", "remada" to "dorsais", "pulldown" to "dorsais", "barra fixa" to "dorsais",
        "supino" to "peitoral", "crucifixo" to "peitoral", "voador" to "peitoral", "crossover" to "peitoral", "flexao" to "peitoral",
        "triceps" to "triceps", "frances" to "triceps", "testa" to "triceps", "mergulho" to "triceps",
        "rosca" to "biceps",
    )

    private fun musculo(k: String): String? = musculos.firstOrNull { (termo, _) -> termo in k }?.second
}
