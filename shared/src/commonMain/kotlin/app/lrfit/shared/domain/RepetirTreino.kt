package app.lrfit.shared.domain

/**
 * Fazer de novo um treino do historico: os exercicios que foram feitos, na ordem em que foram feitos,
 * com o mesmo numero de series. Repeticoes alvo, descanso e observacao vem do plano original
 * (ficha ou treino sugerido), quando o exercicio estava nele.
 */
object RepetirTreino {

    fun itens(sessao: Sessao, planejados: List<ItemTreino>): List<ItemTreino> =
        sessao.series
            .sortedBy { it.feitaEmMillis }
            .groupBy { it.exercicioId }
            .map { (exercicioId, series) ->
                val previsto = series.firstNotNullOfOrNull { it.exercicioPrevistoId }
                val mesmo = planejados.firstOrNull { it.exercicioId == exercicioId }
                val base = mesmo
                    // Exercicio trocado: segue o item da ficha, mas sem o nome dela (era de outro exercicio).
                    ?: planejados.firstOrNull { it.exercicioId == previsto }?.copy(nomeExibicao = null)
                    ?: ItemTreino(exercicioId)
                base.copy(exercicioId = exercicioId, series = series.size)
            }
}
