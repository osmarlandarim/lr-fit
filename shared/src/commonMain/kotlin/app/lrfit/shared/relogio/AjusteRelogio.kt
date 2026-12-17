package app.lrfit.shared.relogio

import app.lrfit.shared.domain.TipoMedida
import kotlin.math.round

/** Campos que o relogio mostra para cada medida e o efeito dos botoes +/-. */
object AjusteRelogio {

    /** Um campo editavel: qual valor da serie (1 ou 2) e a unidade mostrada. */
    data class Campo(val indice: Int, val unidade: String)

    fun campos(medida: TipoMedida): List<Campo> = when (medida) {
        TipoMedida.CARGA_REPS -> listOf(Campo(1, "kg"), Campo(2, "reps"))
        TipoMedida.REPS -> listOf(Campo(2, "reps"))
        TipoMedida.TEMPO -> listOf(Campo(1, "s"))
        TipoMedida.TEMPO_DISTANCIA -> listOf(Campo(1, "min"), Campo(2, "km"))
    }

    /** Novo texto do campo [indice] depois de um toque em + ([sinal] 1) ou - ([sinal] -1). */
    fun ajustar(medida: TipoMedida, indice: Int, texto: String, passo: Double, sinal: Int): String {
        val atual = ler(texto) ?: 0.0
        val (delta, maximo) = when {
            indice == 2 && medida == TipoMedida.TEMPO_DISTANCIA -> 0.1 to 300.0
            indice == 2 -> 1.0 to 200.0
            medida == TipoMedida.TEMPO -> passo to 3600.0
            medida == TipoMedida.TEMPO_DISTANCIA -> 1.0 to 300.0
            else -> passo to 1000.0
        }
        val novo = (round((atual + sinal * delta) * 100) / 100).coerceIn(0.0, maximo)
        return formatar(novo)
    }

    /** Aceita "22,5" ou "22.5". */
    fun ler(texto: String): Double? = texto.trim().replace(',', '.').toDoubleOrNull()

    /** 22.5 -> "22,5"; 20.0 -> "20". */
    fun formatar(v: Double): String {
        if (v % 1.0 == 0.0) return v.toLong().toString()
        val centesimos = round(v * 100).toLong()
        val decimais = (centesimos % 100).toString().padStart(2, '0').trimEnd('0')
        return "${centesimos / 100},$decimais"
    }

    /** "20 kg × 10", "15 reps", "45 s" ou "20 min · 2,5 km". */
    fun resumo(medida: TipoMedida, valor1: String, valor2: String): String = when (medida) {
        TipoMedida.CARGA_REPS -> "$valor1 kg × $valor2"
        TipoMedida.REPS -> "$valor2 reps"
        TipoMedida.TEMPO -> "$valor1 s"
        TipoMedida.TEMPO_DISTANCIA -> "$valor1 min" + (valor2.takeIf { it.isNotBlank() }?.let { " · $it km" } ?: "")
    }
}
