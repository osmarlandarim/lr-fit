package app.lrfit.shared.domain

import kotlinx.serialization.Serializable

/**
 * RF01 — Ficha de treino (prescricao da treinadora).
 * Uma ficha tem treinos (A, B, C...) e cada treino tem exercicios com series, repeticoes,
 * carga e descanso prescritos. So uma ficha fica ativa por vez; a anterior e arquivada.
 */
@Serializable
data class Ficha(
    /** Nulo = ficha nova, ainda nao salva. */
    val id: String? = null,
    val nome: String,
    val treinos: List<Treino> = emptyList(),
    /** De onde veio a ficha nova: [ORIGEM_MANUAL] ou [ORIGEM_PDF] (so usado ao criar). */
    val origem: String = ORIGEM_MANUAL,
    /** Ciclo de treino: inicio ("2026-12-18"); nulo = dia em que a ficha foi criada ([criadaEm]). */
    val inicio: String? = null,
    /** Duracao do ciclo em semanas; nulo = sem duracao definida. */
    val semanas: Int? = null,
    /** Dia em que a ficha foi criada ("2026-12-18"); nulo = ainda nao salva. */
    val criadaEm: String? = null,
    /** RF01 — PDF original da ficha no bucket privado fichas-pdf; nulo = sem PDF guardado. */
    val arquivoPdf: String? = null,
) {
    /** Dia de inicio do ciclo: o escolhido ou o da criacao. */
    val inicioCiclo: String? get() = inicio ?: criadaEm

    companion object {
        const val ORIGEM_MANUAL = "manual"
        const val ORIGEM_PDF = "pdf"
    }
}

@Serializable
data class Treino(
    val id: String? = null,
    val nome: String,
    /** 1 = segunda ... 7 = domingo. */
    val diasSemana: Set<Int> = emptySet(),
    val itens: List<ItemTreino> = emptyList(),
    val tipoDiaId: String? = null,
)

/**
 * Ficha com [item] no fim do treino [treinoId] (exercicio incluido durante o treino e levado
 * para a ficha). Nulo se o treino nao estiver na ficha ou ja tiver esse exercicio.
 */
fun Ficha.comExercicio(treinoId: String, item: ItemTreino): Ficha? {
    val treino = treinos.firstOrNull { it.id == treinoId } ?: return null
    if (treino.itens.any { it.exercicioId == item.exercicioId }) return null
    return copy(treinos = treinos.map { if (it.id == treinoId) it.copy(itens = it.itens + item) else it })
}

/**
 * Ficha com [novo] no lugar de [antigoId] no treino [treinoId], na mesma posicao (exercicio
 * trocado durante o treino e levado para a ficha). Nulo se o treino nao tiver [antigoId] ou ja
 * tiver o exercicio novo.
 */
fun Ficha.comTroca(treinoId: String, antigoId: String, novo: ItemTreino): Ficha? {
    val treino = treinos.firstOrNull { it.id == treinoId } ?: return null
    if (treino.itens.none { it.exercicioId == antigoId }) return null
    if (treino.itens.any { it.exercicioId == novo.exercicioId }) return null
    return copy(
        treinos = treinos.map { t ->
            if (t.id != treinoId) t else t.copy(itens = t.itens.map { if (it.exercicioId == antigoId) novo else it })
        },
    )
}

/**
 * Item da ficha com [novoId] no lugar deste exercicio. Anotado do mesmo jeito ([mesmaMedida]):
 * mantem series, repeticoes e descanso. Senao: [seDiferente] (prescricao padrao do novo) com o
 * descanso deste. Nome da treinadora, carga alvo e observacao eram do exercicio antigo e saem.
 */
fun ItemTreino.trocadoPor(novoId: String, mesmaMedida: Boolean, seDiferente: ItemTreino): ItemTreino =
    if (mesmaMedida) {
        copy(exercicioId = novoId, cargaAlvoKg = null, observacao = null, nomeExibicao = null)
    } else {
        seDiferente.copy(exercicioId = novoId, descansoS = descansoS)
    }

/** Um exercicio prescrito dentro de um treino. */
@Serializable
data class ItemTreino(
    val exercicioId: String,
    val series: Int = SERIES_PADRAO,
    /** Texto livre da treinadora: "10-12", "15", "ate a falha". */
    val repsAlvo: String? = REPS_PADRAO,
    val cargaAlvoKg: Double? = null,
    /** Nulo = usa o descanso padrao da usuaria. */
    val descansoS: Int? = null,
    val observacao: String? = null,
    /** Nome como esta na ficha da treinadora; nulo = nome do exercicio (RF01). */
    val nomeExibicao: String? = null,
) {
    companion object {
        const val SERIES_PADRAO = 3
        const val REPS_PADRAO = "10-12"
    }
}

object DiasSemana {
    val NOMES_CURTOS = mapOf(1 to "Seg", 2 to "Ter", 3 to "Qua", 4 to "Qui", 5 to "Sex", 6 to "Sáb", 7 to "Dom")

    /** "Seg · Qui" para mostrar na tela; vazio quando o treino nao tem dia fixo. */
    fun resumo(dias: Set<Int>): String = dias.sorted().mapNotNull { NOMES_CURTOS[it] }.joinToString(" · ")
}

/** Qual treino fazer hoje (RF06). */
object Agenda {

    enum class Motivo {
        /** O treino esta marcado para o dia da semana de hoje. */
        AGENDADO,
        /** Nenhum treino marcado hoje: sugere o seguinte ao ultimo feito, na ordem da ficha. */
        PROXIMO_DA_SEQUENCIA,
    }

    data class Sugestao(val treino: Treino, val motivo: Motivo)

    /**
     * @param diaSemana dia de hoje, 1 = segunda ... 7 = domingo.
     * @param ultimoTreinoId treino da sessao finalizada mais recente (nulo = nunca treinou).
     */
    fun treinoDoDia(treinos: List<Treino>, diaSemana: Int, ultimoTreinoId: String?): Sugestao? {
        if (treinos.isEmpty()) return null
        treinos.firstOrNull { diaSemana in it.diasSemana }?.let { return Sugestao(it, Motivo.AGENDADO) }
        val ultimo = treinos.indexOfFirst { it.id != null && it.id == ultimoTreinoId }
        val proximo = if (ultimo < 0) treinos.first() else treinos[(ultimo + 1) % treinos.size]
        return Sugestao(proximo, Motivo.PROXIMO_DA_SEQUENCIA)
    }
}
