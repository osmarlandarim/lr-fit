package app.lrfit.shared.domain

/**
 * RF14 — Mapa dos musculos trabalhados.
 *
 * Cada serie feita conta 1 para o musculo principal do exercicio executado e
 * 0,5 para cada musculo secundario. A intensidade da cor vai de 0 (nao
 * trabalhado) a 4, relativa ao musculo mais trabalhado na sessao.
 */
object MapaMuscular {

    const val PESO_PRINCIPAL = 1.0
    const val PESO_SECUNDARIO = 0.5
    const val NIVEIS = 4

    data class Carga(
        val musculoId: String,
        val series: Double,
        val volumeKg: Double,
        /** 0 = nao trabalhado; 1..[NIVEIS] = intensidade relativa. */
        val nivel: Int,
    )

    /**
     * @param series series feitas (de uma sessao ou de uma semana inteira).
     * @param catalogo exercicios indexados por id.
     * @return cargas por musculo, da mais alta para a mais baixa.
     */
    fun calcular(series: List<Serie>, catalogo: Map<String, Exercicio>): List<Carga> {
        val contagem = mutableMapOf<String, Double>()
        val volume = mutableMapOf<String, Double>()

        fun soma(musculo: String, peso: Double, serie: Serie) {
            contagem[musculo] = (contagem[musculo] ?: 0.0) + peso
            volume[musculo] = (volume[musculo] ?: 0.0) + serie.volumeKg * peso
        }

        for (serie in series) {
            // Trocas (RF03) contam pelo exercicio executado.
            val exercicio = catalogo[serie.exercicioId] ?: continue
            soma(exercicio.musculoPrincipal, PESO_PRINCIPAL, serie)
            exercicio.musculosSecundarios
                .filter { it != exercicio.musculoPrincipal }
                .distinct()
                .forEach { soma(it, PESO_SECUNDARIO, serie) }
        }

        val maximo = contagem.values.maxOrNull() ?: return emptyList()
        return contagem.map { (musculo, qtd) ->
            Carga(
                musculoId = musculo,
                series = qtd,
                volumeKg = volume[musculo] ?: 0.0,
                nivel = nivel(qtd, maximo),
            )
        }.sortedWith(compareByDescending<Carga> { it.series }.thenBy { it.musculoId })
    }

    private fun nivel(qtd: Double, maximo: Double): Int {
        if (qtd <= 0.0 || maximo <= 0.0) return 0
        val proporcao = qtd / maximo
        return kotlin.math.ceil(proporcao * NIVEIS).toInt().coerceIn(1, NIVEIS)
    }
}
