package app.lrfit.android.ui

import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.Serie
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

    /** Cardio: "20 min", "20 min · 2,5 km" ou, de 1 hora para cima, "1 h 12 min · 28,4 km". */
    fun cardio(duracaoS: Int, distanciaKm: Double?): String {
        val min = Cardio.minutos(duracaoS)
        val tempo = if (min < 60) "$min min" else if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} min"
        return tempo + (distanciaKm?.let { " · ${numero(it)} km" } ?: "")
    }

    /** Tempo de uma serie: 45 -> "45 s"; 90 -> "1 min 30 s"; 1200 -> "20 min". */
    fun segundos(s: Int): String = when {
        s < 60 -> "$s s"
        s % 60 == 0 -> "${s / 60} min"
        else -> "${s / 60} min ${s % 60} s"
    }

    /**
     * Uma serie feita: cardio por tempo e distancia, funcional por tempo ("45 s") ou so
     * repeticoes ("15 reps"), o resto por carga e repeticoes.
     */
    fun serie(s: Serie): String = when {
        s.duracaoS != null && s.distanciaKm != null -> cardio(s.duracaoS!!, s.distanciaKm)
        s.duracaoS != null -> segundos(s.duracaoS!!)
        s.pesoKg == 0.0 && s.reps > 0 -> "${s.reps} reps"
        else -> cargaReps(s.pesoKg, s.reps)
    }
}
