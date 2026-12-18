package app.lrfit.shared.domain

import kotlinx.serialization.Serializable

/** Quando o suplemento e tomado. */
@Serializable
enum class FrequenciaSuplemento(val chave: String, val rotulo: String) {
    DIARIO("diario", "Todo dia"),
    TREINO("treino", "Só em dia de treino"),
    DIAS("dias", "Dias da semana"),
    ;

    companion object {
        fun de(chave: String?) = entries.firstOrNull { it.chave == chave } ?: DIARIO
    }
}

/**
 * Um suplemento que a usuaria usa ou que um profissional prescreveu. O app so registra:
 * nao sugere produto, dose nem protocolo. Datas em "aaaa-mm-dd"; horario em "HH:mm".
 */
@Serializable
data class Suplemento(
    val id: String,
    val nome: String,
    val dose: Double? = null,
    val unidade: String = "g",
    val frequencia: FrequenciaSuplemento = FrequenciaSuplemento.DIARIO,
    /** 1 = segunda ... 7 = domingo (so em [FrequenciaSuplemento.DIAS]). */
    val diasSemana: Set<Int> = emptySet(),
    val horario: String? = null,
    val lembrete: Boolean = false,
    /** Quantidade do pote, na mesma unidade da dose. */
    val quantidadePote: Double? = null,
    val poteAbertoEm: String? = null,
    val inicio: String,
    val arquivadoEm: String? = null,
) {
    val ativo: Boolean get() = arquivadoEm == null
}

/** Um dia em que o suplemento foi marcado como tomado. */
@Serializable
data class SuplementoTomado(val suplementoId: String, val data: String, val tomadoEmMillis: Long? = null)

object Suplementos {

    val UNIDADES = listOf("g", "mg", "ml", "cápsula", "comprimido", "scoop", "dose", "gota")

    /** Dia da semana de um epoch day: 1 = segunda ... 7 = domingo (1970-01-01 foi quinta). */
    fun diaDaSemana(dia: Long): Int = (((dia + 3) % 7 + 7) % 7).toInt() + 1

    /**
     * Se o suplemento estava previsto no [dia] (epoch day). Fora do periodo de uso (antes do
     * inicio ou depois de arquivado) nunca esta. Em [FrequenciaSuplemento.TREINO], so nos dias
     * em que houve treino.
     */
    fun previsto(s: Suplemento, dia: Long, treinou: Boolean): Boolean {
        val inicio = CicloTreino.diaDe(s.inicio) ?: return false
        if (dia < inicio) return false
        val arquivado = s.arquivadoEm?.let(CicloTreino::diaDe)
        if (arquivado != null && dia >= arquivado) return false
        return when (s.frequencia) {
            FrequenciaSuplemento.DIARIO -> true
            FrequenciaSuplemento.TREINO -> treinou
            FrequenciaSuplemento.DIAS -> diaDaSemana(dia) in s.diasSemana
        }
    }

    data class Adesao(val previstos: Int, val cumpridos: Int) {
        /** De 0 a 100; nulo quando nada estava previsto. */
        val percentual: Int? get() = if (previstos == 0) null else (cumpridos * 100 + previstos / 2) / previstos
    }

    /**
     * Quantos dias o suplemento estava previsto entre [deDia] e [ateDia] (inclusive) e em
     * quantos deles foi tomado. [diasTreino] sao os epoch days com treino.
     */
    fun adesao(s: Suplemento, deDia: Long, ateDia: Long, tomados: Collection<SuplementoTomado>, diasTreino: Set<Long>): Adesao {
        val dias = tomados.asSequence().filter { it.suplementoId == s.id }.mapNotNull { CicloTreino.diaDe(it.data) }.toHashSet()
        var previstos = 0
        var cumpridos = 0
        for (d in deDia..ateDia) {
            if (!previsto(s, d, d in diasTreino)) continue
            previstos++
            if (d in dias) cumpridos++
        }
        return Adesao(previstos, cumpridos)
    }

    data class Estoque(
        /** O que sobra no pote, na unidade da dose. */
        val restante: Double,
        /** Dias ate acabar, pelo uso medio; nulo quando nao ha uso para estimar. */
        val diasRestantes: Int?,
    ) {
        val acabando: Boolean get() = restante <= 0.0 || (diasRestantes != null && diasRestantes <= DIAS_AVISO_POTE)
    }

    const val DIAS_AVISO_POTE = 7

    /**
     * Quanto sobra no pote: a quantidade do pote menos uma dose por dia tomado desde que foi
     * aberto. [treinosPorSemana] estima o uso dos que sao so em dia de treino. Nulo sem pote ou dose.
     */
    fun estoque(s: Suplemento, tomados: Collection<SuplementoTomado>, treinosPorSemana: Double): Estoque? {
        val pote = s.quantidadePote ?: return null
        val dose = s.dose ?: return null
        val aberto = s.poteAbertoEm?.let(CicloTreino::diaDe) ?: CicloTreino.diaDe(s.inicio) ?: return null
        val usados = tomados.count { it.suplementoId == s.id && (CicloTreino.diaDe(it.data) ?: -1) >= aberto }
        val restante = (pote - usados * dose).coerceAtLeast(0.0)
        val porSemana = when (s.frequencia) {
            FrequenciaSuplemento.DIARIO -> 7.0
            FrequenciaSuplemento.DIAS -> s.diasSemana.size.toDouble()
            FrequenciaSuplemento.TREINO -> treinosPorSemana
        }
        val porDia = porSemana / 7.0 * dose
        val dias = if (porDia <= 0.0) null else (restante / porDia).toInt()
        return Estoque(restante, dias)
    }

    /** "5 g", "1 cápsula", "2 cápsulas", "30 ml"; vazio sem dose. */
    fun textoDose(dose: Double?, unidade: String): String {
        if (dose == null) return ""
        val numero = if (dose == dose.toLong().toDouble()) dose.toLong().toString() else dose.toString().replace('.', ',')
        val plural = dose > 1 && unidade in PLURAIS
        return "$numero ${if (plural) PLURAIS.getValue(unidade) else unidade}"
    }

    private val PLURAIS = mapOf("cápsula" to "cápsulas", "comprimido" to "comprimidos", "scoop" to "scoops", "dose" to "doses", "gota" to "gotas")

    /** "Todo dia", "Só em dia de treino", "Seg, Qua e Sex". */
    fun textoFrequencia(s: Suplemento): String = when (s.frequencia) {
        FrequenciaSuplemento.DIAS -> {
            val nomes = s.diasSemana.sorted().map { NOMES_DIAS[it - 1] }
            when (nomes.size) {
                0 -> "Nenhum dia"
                7 -> "Todo dia"
                1 -> nomes[0]
                else -> nomes.dropLast(1).joinToString(", ") + " e " + nomes.last()
            }
        }
        else -> s.frequencia.rotulo
    }

    val NOMES_DIAS = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
}
