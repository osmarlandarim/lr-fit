package app.lrfit.shared.domain

/**
 * RF04 — Carga da ultima vez.
 * Retorna as series do exercicio na sessao mais recente em que ele foi feito.
 */
object UltimaCarga {

    data class Resultado(
        val sessaoId: String,
        val dataMillis: Long,
        val series: List<Serie>,
    )

    fun buscar(historico: List<Sessao>, exercicioId: String, antesDeMillis: Long? = null): Resultado? =
        historico
            .asSequence()
            .filter { antesDeMillis == null || it.inicioMillis < antesDeMillis }
            .sortedByDescending { it.inicioMillis }
            .mapNotNull { sessao ->
                val series = sessao.series.filter { it.exercicioId == exercicioId }.sortedBy { it.numero }
                if (series.isEmpty()) null else Resultado(sessao.id, sessao.inicioMillis, series)
            }
            .firstOrNull()

    /**
     * Valores pre-preenchidos para a serie [numero] (RF04): repete a serie de mesmo numero
     * da ultima vez; se nao existir, repete a ultima serie feita.
     */
    fun sugestao(ultima: Resultado?, numero: Int): Pair<Double, Int>? {
        val series = ultima?.series ?: return null
        val base = series.firstOrNull { it.numero == numero } ?: series.last()
        return base.pesoKg to base.reps
    }
}
