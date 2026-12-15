package app.lrfit.shared.domain

/**
 * RF06 — Treino anterior como base do pre-preenchimento.
 * Por padrao cada exercicio vem com os valores da ultima vez em que foi feito (RF04); aqui a
 * usuaria escolhe uma sessao especifica e todos os exercicios em comum vem dela.
 */
object BaseTreino {

    data class Opcao(val sessao: Sessao, val exerciciosEmComum: Int)

    /**
     * Sessoes finalizadas que tem algum dos [exercicioIds]: primeiro as do mesmo treino,
     * depois as demais, das mais recentes para as mais antigas.
     */
    fun opcoes(historico: List<Sessao>, treinoId: String?, exercicioIds: Collection<String>, limite: Int = 12): List<Opcao> {
        val ids = exercicioIds.toSet()
        return historico
            .filter { it.fimMillis != null }
            .map { s -> Opcao(s, s.series.map { it.exercicioId }.distinct().count { it in ids }) }
            .filter { it.exerciciosEmComum > 0 }
            .sortedWith(
                compareByDescending<Opcao> { treinoId != null && it.sessao.treinoId == treinoId }
                    .thenByDescending { it.sessao.inicioMillis },
            )
            .take(limite)
    }

    /** Series do exercicio na sessao escolhida, no formato usado pelo pre-preenchimento. */
    fun doExercicio(base: Sessao, exercicioId: String): UltimaCarga.Resultado? {
        val series = base.series.filter { it.exercicioId == exercicioId }.sortedBy { it.numero }
        return if (series.isEmpty()) null else UltimaCarga.Resultado(base.id, base.inicioMillis, series)
    }
}
