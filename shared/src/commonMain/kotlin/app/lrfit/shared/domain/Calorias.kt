package app.lrfit.shared.domain

import kotlin.math.roundToInt

/**
 * Estimativa de calorias do treino pela duracao e pelo peso (equivalente metabolico, MET):
 * kcal = MET × peso (kg) × horas. Musculacao em esforco leve a moderado ≈ 3,5 MET; o tempo de
 * cardio (esteira, bicicleta...) conta como esforco moderado, ≈ 7 MET.
 * E so uma estimativa (nao sabe o esforco real); quando houver frequencia cardiaca (RF13),
 * o calculo pelos batimentos substitui este.
 */
object Calorias {

    const val MET_MUSCULACAO = 3.5
    const val MET_CARDIO = 7.0
    private const val HORA_MS = 3_600_000.0
    private const val DURACAO_MAXIMA_MS = 5 * 3_600_000L

    /** Nulo sem peso registrado ou sem duracao. */
    fun estimar(duracaoMillis: Long, pesoKg: Double?, cardioMillis: Long = 0): Int? {
        if (pesoKg == null || pesoKg <= 0 || duracaoMillis <= 0) return null
        val total = duracaoMillis.coerceAtMost(DURACAO_MAXIMA_MS)
        val cardio = cardioMillis.coerceIn(0, total)
        val horasMusculacao = (total - cardio) / HORA_MS
        val horasCardio = cardio / HORA_MS
        return ((MET_MUSCULACAO * horasMusculacao + MET_CARDIO * horasCardio) * pesoKg).roundToInt()
    }

    /**
     * Peso na data do treino ("yyyy-MM-dd"): a ultima medida ate esse dia; antes da primeira
     * medida, usa a primeira.
     */
    fun pesoEm(medidas: List<Medida>, dataIso: String): Double? {
        val comPeso = medidas.filter { it.pesoKg != null }.sortedBy { it.data }
        return (comPeso.lastOrNull { it.data <= dataIso } ?: comPeso.firstOrNull())?.pesoKg
    }
}
