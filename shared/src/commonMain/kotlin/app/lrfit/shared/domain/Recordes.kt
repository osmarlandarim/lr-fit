package app.lrfit.shared.domain

/**
 * RF04 / RF07 / RF15 — Recordes pessoais e 1RM estimado.
 */
object Recordes {

    /** 1RM estimado pela formula de Epley: peso x (1 + reps / 30). Uma repeticao = o proprio peso. */
    fun umRmEpley(pesoKg: Double, reps: Int): Double = when {
        reps <= 0 || pesoKg <= 0.0 -> 0.0
        reps == 1 -> pesoKg
        else -> pesoKg * (1 + reps / 30.0)
    }

    data class Marcas(
        val maiorCargaKg: Double,
        val maiorVolumeSerieKg: Double,
        val maiorUmRmKg: Double,
    ) {
        companion object {
            val VAZIO = Marcas(0.0, 0.0, 0.0)
        }
    }

    enum class Tipo { CARGA, VOLUME_SERIE, UM_RM }

    /** Melhores marcas de um exercicio em todo o historico informado. */
    fun marcas(historico: List<Sessao>, exercicioId: String): Marcas =
        historico.flatMap { it.series }
            .filter { it.exercicioId == exercicioId }
            .fold(Marcas.VAZIO) { acc, s ->
                Marcas(
                    maiorCargaKg = maxOf(acc.maiorCargaKg, s.pesoKg),
                    maiorVolumeSerieKg = maxOf(acc.maiorVolumeSerieKg, s.volumeKg),
                    maiorUmRmKg = maxOf(acc.maiorUmRmKg, umRmEpley(s.pesoKg, s.reps)),
                )
            }

    /**
     * Quais recordes a nova [serie] bate em relacao as [marcasAnteriores].
     * Sem historico (marcas zeradas), a primeira serie nao conta como recorde.
     */
    fun recordesBatidos(serie: Serie, marcasAnteriores: Marcas): Set<Tipo> {
        if (marcasAnteriores == Marcas.VAZIO) return emptySet()
        return buildSet {
            if (serie.pesoKg > marcasAnteriores.maiorCargaKg) add(Tipo.CARGA)
            if (serie.volumeKg > marcasAnteriores.maiorVolumeSerieKg) add(Tipo.VOLUME_SERIE)
            if (umRmEpley(serie.pesoKg, serie.reps) > marcasAnteriores.maiorUmRmKg) add(Tipo.UM_RM)
        }
    }
}
