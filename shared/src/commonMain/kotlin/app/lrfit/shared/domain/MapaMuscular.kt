package app.lrfit.shared.domain

/**
 * RF14 — Mapa dos musculos trabalhados.
 *
 * Cada serie feita conta 1 para o musculo principal do exercicio executado e
 * 0,5 para cada musculo secundario. A intensidade da cor vai de 0 (nao
 * trabalhado) a 4, relativa ao musculo mais trabalhado no periodo.
 */
object MapaMuscular {

    const val PESO_PRINCIPAL = 1.0
    const val PESO_SECUNDARIO = 0.5
    const val NIVEIS = 4

    /** Quanto um exercicio contribuiu para um musculo. */
    data class Participacao(
        val exercicioId: String,
        /** Series feitas do exercicio. */
        val series: Int,
        /** O musculo e o principal do exercicio (senao, secundario). */
        val principal: Boolean,
    )

    data class Carga(
        val musculoId: String,
        /** Series ponderadas: diretas + metade das indiretas. */
        val series: Double,
        val volumeKg: Double,
        /** 0 = nao trabalhado; 1..[NIVEIS] = intensidade relativa. */
        val nivel: Int,
        /** Series em que o musculo era o principal do exercicio. */
        val seriesDiretas: Int = 0,
        /** Series em que o musculo era secundario. */
        val seriesIndiretas: Int = 0,
        /** Exercicios que trabalharam o musculo: diretos primeiro, depois por numero de series. */
        val exercicios: List<Participacao> = emptyList(),
    )

    /**
     * @param series series feitas (de uma sessao ou de uma semana inteira).
     * @param catalogo exercicios indexados por id.
     * @return cargas por musculo, da mais alta para a mais baixa.
     */
    fun calcular(series: List<Serie>, catalogo: Map<String, Exercicio>): List<Carga> {
        val contagem = mutableMapOf<String, Double>()
        val volume = mutableMapOf<String, Double>()
        val diretas = mutableMapOf<String, Int>()
        val indiretas = mutableMapOf<String, Int>()
        // musculo -> exercicio -> series
        val porExercicio = mutableMapOf<String, MutableMap<String, Int>>()
        val principalDe = mutableMapOf<Pair<String, String>, Boolean>()

        fun soma(musculo: String, principal: Boolean, serie: Serie) {
            val peso = if (principal) PESO_PRINCIPAL else PESO_SECUNDARIO
            contagem[musculo] = (contagem[musculo] ?: 0.0) + peso
            volume[musculo] = (volume[musculo] ?: 0.0) + serie.volumeKg * peso
            val alvo = if (principal) diretas else indiretas
            alvo[musculo] = (alvo[musculo] ?: 0) + 1
            val exercicios = porExercicio.getOrPut(musculo) { mutableMapOf() }
            exercicios[serie.exercicioId] = (exercicios[serie.exercicioId] ?: 0) + 1
            principalDe[musculo to serie.exercicioId] = principal
        }

        for (serie in series) {
            // Trocas (RF03) contam pelo exercicio executado.
            val exercicio = catalogo[serie.exercicioId] ?: continue
            // Cardio nao e musculo da figura: fica de fora do mapa.
            if (exercicio.cardio) continue
            soma(exercicio.musculoPrincipal, true, serie)
            exercicio.musculosSecundarios
                .filter { it != exercicio.musculoPrincipal }
                .distinct()
                .forEach { soma(it, false, serie) }
        }

        val maximo = contagem.values.maxOrNull() ?: return emptyList()
        return contagem.map { (musculo, qtd) ->
            Carga(
                musculoId = musculo,
                series = qtd,
                volumeKg = volume[musculo] ?: 0.0,
                nivel = nivel(qtd, maximo),
                seriesDiretas = diretas[musculo] ?: 0,
                seriesIndiretas = indiretas[musculo] ?: 0,
                exercicios = porExercicio[musculo].orEmpty()
                    .map { (id, n) -> Participacao(id, n, principalDe.getValue(musculo to id)) }
                    .sortedWith(compareByDescending<Participacao> { it.principal }.thenByDescending { it.series }),
            )
        }.sortedWith(compareByDescending<Carga> { it.series }.thenBy { it.musculoId })
    }

    /**
     * Visao semanal: soma das series por musculo das sessoes que comecaram entre
     * [inicioMillis] (inclusive) e [fimMillis] (exclusive).
     */
    fun periodo(
        sessoes: List<Sessao>,
        inicioMillis: Long,
        fimMillis: Long,
        catalogo: Map<String, Exercicio>,
    ): List<Carga> = calcular(
        sessoes.filter { it.inicioMillis in inicioMillis until fimMillis }.flatMap { it.series },
        catalogo,
    )

    /** Musculos de [todos] que ficaram sem nenhuma serie, na ordem recebida. */
    fun naoTrabalhados(cargas: List<Carga>, todos: List<String>): List<String> {
        val feitos = cargas.map { it.musculoId }.toSet()
        return todos.filter { it !in feitos }
    }

    private fun nivel(qtd: Double, maximo: Double): Int {
        if (qtd <= 0.0 || maximo <= 0.0) return 0
        val proporcao = qtd / maximo
        return kotlin.math.ceil(proporcao * NIVEIS).toInt().coerceIn(1, NIVEIS)
    }
}
