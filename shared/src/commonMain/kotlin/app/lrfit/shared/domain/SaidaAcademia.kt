package app.lrfit.shared.domain

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * RF11 / RF12 — Saida da academia durante o treino. O lugar onde o treino comecou e a academia;
 * se a usuaria se afasta dele com o treino aberto, o app pergunta se quer finalizar.
 *
 * A precisao do GPS dentro da academia costuma ser ruim, entao a regra e conservadora:
 * - a origem so vale com precisao de ate [PRECISAO_MAXIMA_M];
 * - leituras piores que isso sao ignoradas;
 * - a distancia descontada das duas precisoes precisa passar de [RAIO_M];
 * - e isso em [LEITURAS_FORA] leituras seguidas (uma leitura errada nao dispara).
 */
object SaidaAcademia {

    const val RAIO_M = 150.0
    const val PRECISAO_MAXIMA_M = 100.0
    const val LEITURAS_FORA = 2

    private const val RAIO_TERRA_M = 6_371_000.0

    data class Ponto(val latitude: Double, val longitude: Double, val precisaoM: Double)

    data class Estado(
        /** Onde o treino comecou; nulo ate a primeira leitura boa. */
        val origem: Ponto? = null,
        val seguidasFora: Int = 0,
        /** Ja perguntou neste treino (nao pergunta de novo). */
        val avisou: Boolean = false,
    )

    /** Distancia em metros entre dois pontos (haversine). */
    fun distanciaM(a: Ponto, b: Ponto): Double {
        fun rad(g: Double) = g * PI / 180
        val dLat = rad(b.latitude - a.latitude)
        val dLon = rad(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) + cos(rad(a.latitude)) * cos(rad(b.latitude)) * sin(dLon / 2).pow(2)
        return 2 * RAIO_TERRA_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** A leitura esta com certeza fora do raio da [origem]. */
    fun fora(origem: Ponto, leitura: Ponto): Boolean =
        distanciaM(origem, leitura) - origem.precisaoM - leitura.precisaoM > RAIO_M

    /** Novo estado depois da [leitura]; [Estado.avisou] vira true quando e hora de perguntar. */
    fun registrar(estado: Estado, leitura: Ponto): Estado {
        if (estado.avisou || leitura.precisaoM > PRECISAO_MAXIMA_M) return estado
        val origem = estado.origem ?: return estado.copy(origem = leitura)
        if (!fora(origem, leitura)) return estado.copy(seguidasFora = 0)
        val seguidas = estado.seguidasFora + 1
        return estado.copy(seguidasFora = seguidas, avisou = seguidas >= LEITURAS_FORA)
    }
}
