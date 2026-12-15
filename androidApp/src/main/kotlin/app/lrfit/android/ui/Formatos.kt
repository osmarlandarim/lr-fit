package app.lrfit.android.ui

import java.util.Locale

/** Formatacao em portugues usada nas telas. */
object Formatos {

    private val ptBr = Locale.forLanguageTag("pt-BR")

    /** 22.5 -> "22,5"; 20.0 -> "20". */
    fun numero(v: Double): String =
        if (v % 1.0 == 0.0) v.toLong().toString()
        else String.format(ptBr, "%.2f", v).trimEnd('0').trimEnd(',')

    fun kg(v: Double): String = "${numero(v)} kg"

    /** Aceita "22,5" ou "22.5". Nulo se nao for numero valido. */
    fun lerNumero(texto: String): Double? = texto.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

    /** 75 -> "1:15". */
    fun cronometro(segundos: Long): String {
        val s = segundos.coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
    }

    /** 3_900_000 -> "1 h 05 min"; 300_000 -> "5 min". */
    fun duracao(millis: Long): String {
        val minutos = millis / 60_000
        return if (minutos >= 60) "%d h %02d min".format(minutos / 60, minutos % 60) else "$minutos min"
    }

    /** Carga da ultima vez: "25 kg × 10". */
    fun cargaReps(kg: Double, reps: Int): String = "${kg(kg)} × $reps"
}
