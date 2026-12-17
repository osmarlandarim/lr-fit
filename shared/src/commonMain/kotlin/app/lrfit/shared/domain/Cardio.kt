package app.lrfit.shared.domain

import kotlin.math.round

/**
 * Cardio (esteira, bicicleta, eliptico...): medido por tempo e, se quiser, distancia, em vez de
 * carga x repeticoes. O exercicio de cardio e o que tem "cardio" como musculo principal; a serie
 * de cardio grava [Serie.duracaoS] (e [Serie.distanciaKm]) com carga e repeticoes zeradas.
 */
object Cardio {

    const val MUSCULO = "cardio"
    const val MINUTOS_PADRAO = 20
    const val MINUTOS_MAXIMO = 300
    const val DISTANCIA_MAXIMA_KM = 300.0

    fun eh(exercicio: Exercicio?): Boolean = exercicio?.cardio == true

    /** Minutos e km da serie [numero] da ultima vez (ou da ultima serie); sem historico, [MINUTOS_PADRAO]. */
    fun preenchimento(ultima: UltimaCarga.Resultado?, numero: Int): Pair<Int, Double?> {
        val series = ultima?.series.orEmpty().filter { it.duracaoS != null }
        val base = series.firstOrNull { it.numero == numero } ?: series.lastOrNull()
            ?: return MINUTOS_PADRAO to null
        return minutos(base.duracaoS!!) to base.distanciaKm
    }

    /** Mensagem para a tela, ou nulo se estiver tudo certo. A distancia e opcional. */
    fun validar(minutos: Int?, distanciaKm: Double?): String? = when {
        minutos == null || minutos < 1 -> "Informe o tempo em minutos."
        minutos > MINUTOS_MAXIMO -> "O tempo pode ser de no máximo 5 horas."
        distanciaKm != null && (distanciaKm < 0 || distanciaKm > DISTANCIA_MAXIMA_KM) -> "Confira a distância."
        else -> null
    }

    /** Serie de cardio: carga e repeticoes zeradas, tempo em segundos, distancia so se informada. */
    fun serie(base: Serie, minutos: Int, distanciaKm: Double?): Serie = base.copy(
        pesoKg = 0.0,
        reps = 0,
        duracaoS = minutos * 60,
        distanciaKm = distanciaKm?.takeIf { it > 0 }?.let { round(it * 100) / 100 },
    )

    fun minutos(duracaoS: Int): Int = (duracaoS + 30) / 60

    /**
     * Tempo de cardio das series. O funcional por tempo (prancha, corda naval) tambem grava
     * duracao, mas nao e cardio: o [catalogo] diz quais exercicios sao cardio.
     */
    fun tempoMillis(series: List<Serie>, catalogo: Map<String, Exercicio>): Long =
        series.filter { catalogo[it.exercicioId]?.cardio ?: true }.sumOf { (it.duracaoS ?: 0) * 1000L }

    /** Distancia +/- passo de 0,1 km. */
    fun ajustarDistancia(km: Double, sinal: Int): Double =
        (round((km + sinal * 0.1) * 10) / 10).coerceIn(0.0, DISTANCIA_MAXIMA_KM)
}
