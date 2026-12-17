package app.lrfit.shared.domain

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** RF13 — Uma leitura de frequencia cardiaca. */
@Serializable
data class AmostraFc(val momentoMillis: Long, val bpm: Int)

/**
 * RF13 — Frequencia cardiaca do treino: resumo (media e maxima) e calorias pelos batimentos.
 */
object Batimentos {

    /** Faixa aceita (a mesma do Supabase); fora dela e erro de leitura do sensor. */
    const val BPM_MINIMO = 25
    const val BPM_MAXIMO = 250

    /** De onde vieram os batimentos (coluna sessao.fonte_fc). */
    const val FONTE_GALAXY_WATCH = "galaxy_watch"

    data class Resumo(val media: Int, val maxima: Int)

    fun valida(a: AmostraFc): Boolean = a.bpm in BPM_MINIMO..BPM_MAXIMO

    /** Media e maxima das leituras validas; nulo sem nenhuma. */
    fun resumo(amostras: List<AmostraFc>): Resumo? {
        val validas = amostras.filter(::valida)
        if (validas.isEmpty()) return null
        return Resumo(validas.map { it.bpm }.average().roundToInt(), validas.maxOf { it.bpm })
    }

    /**
     * Calorias pela frequencia cardiaca media (Keytel et al., 2005), em kcal por minuto:
     * homens (-55,0969 + 0,6309·FC + 0,1988·peso + 0,2017·idade) / 4,184;
     * mulheres (-20,4022 + 0,4472·FC - 0,1263·peso + 0,074·idade) / 4,184.
     * "Outro" usa a media das duas. Nulo sem peso, idade, sexo ou duracao.
     */
    fun calorias(duracaoMillis: Long, fcMedia: Int?, pesoKg: Double?, idade: Int?, sexo: Sexo?): Int? {
        if (fcMedia == null || pesoKg == null || pesoKg <= 0 || idade == null || sexo == null || duracaoMillis <= 0) return null
        val minutos = duracaoMillis.coerceAtMost(5 * 3_600_000L) / 60_000.0
        val homem = (-55.0969 + 0.6309 * fcMedia + 0.1988 * pesoKg + 0.2017 * idade) / 4.184
        val mulher = (-20.4022 + 0.4472 * fcMedia - 0.1263 * pesoKg + 0.074 * idade) / 4.184
        val porMinuto = when (sexo) {
            Sexo.MASCULINO -> homem
            Sexo.FEMININO -> mulher
            else -> (homem + mulher) / 2
        }
        return (porMinuto * minutos).coerceAtLeast(0.0).roundToInt()
    }
}
