package app.lrfit.shared.domain

/**
 * RF15 — Relatorio de evolucao de um periodo (PDF para a treinadora): totais dos treinos,
 * frequencia, peso e medidas do comeco ao fim do periodo, exercicios e recordes.
 * O desenho do PDF fica no app; aqui so os numeros, para poder testar.
 */
object RelatorioEvolucao {

    /** Quantos exercicios entram na tabela (os mais feitos no periodo). */
    const val MAX_EXERCICIOS = 15
    const val MAX_RECORDES = 10

    /**
     * Um exercicio no periodo. Para carga e repeticoes, [inicio]/[fim]/[melhor] sao a maior carga
     * do primeiro treino, do ultimo e do periodo; sem carga, repeticoes ou segundos da melhor serie;
     * no cardio, [melhor] e o total de minutos (sem inicio e fim).
     */
    data class Exercicio(
        val exercicioId: String,
        val nome: String,
        val medida: TipoMedida,
        val treinos: Int,
        val inicio: Double?,
        val fim: Double?,
        val melhor: Double,
    ) {
        val diferenca: Double? get() = if (inicio != null && fim != null) fim - inicio else null
    }

    data class Relatorio(
        val inicio: String,
        val fim: String,
        val resumo: Evolucao.ResumoPeriodo,
        /** Treinos por semana no periodo. */
        val porSemana: Double,
        /** Nome do treino -> vezes, do mais feito para o menos. */
        val frequencia: List<Pair<String, Int>>,
        /** Primeira e ultima data com medida no periodo (iguais se houver uma so). */
        val datasMedidas: Pair<String, String>?,
        val medidas: List<Comparacao.Linha>,
        val exercicios: List<Exercicio>,
        val recordes: List<Evolucao.RecordeRecente>,
        /** Primeira e ultima data com foto no periodo. */
        val datasFotos: Pair<String, String>?,
    ) {
        val vazio: Boolean get() = resumo.treinos == 0 && medidas.isEmpty() && datasFotos == null
    }

    /**
     * [inicioMillis] e [fimMillis] (exclusivo) delimitam os treinos; [inicio] e [fim] (inclusivo,
     * ISO) as medidas e fotos. [nomeSessao] da o nome do treino de cada sessao.
     */
    fun montar(
        historico: List<Sessao>,
        catalogo: Map<String, app.lrfit.shared.domain.Exercicio>,
        nomeSessao: (Sessao) -> String,
        medidas: List<Medida>,
        fotos: List<FotoProgresso>,
        inicio: String,
        fim: String,
        inicioMillis: Long,
        fimMillis: Long,
    ): Relatorio {
        val sessoes = historico.filter { it.inicioMillis in inicioMillis until fimMillis }.sortedBy { it.inicioMillis }
        val dias = ((fimMillis - inicioMillis) / DIA_MS).coerceAtLeast(1)
        val datasMedidas = medidas.filter { !it.vazia && it.data in inicio..fim }.map { it.data }.distinct().sorted()
        val datasFotos = fotos.filter { it.data in inicio..fim }.map { it.data }.distinct().sorted()
        val parMedidas = datasMedidas.takeIf { it.isNotEmpty() }?.let { it.first() to it.last() }
        return Relatorio(
            inicio = inicio,
            fim = fim,
            resumo = Evolucao.resumo(historico, inicioMillis, fimMillis, catalogo),
            porSemana = sessoes.size * 7.0 / dias,
            frequencia = sessoes.groupingBy(nomeSessao).eachCount().toList().sortedByDescending { it.second },
            datasMedidas = parMedidas,
            medidas = parMedidas?.let { (a, b) -> Comparacao.linhas(medidas, a, b) }.orEmpty(),
            exercicios = exercicios(sessoes, catalogo),
            recordes = Evolucao.recordesRecentes(sessoes, MAX_RECORDES),
            datasFotos = datasFotos.takeIf { it.isNotEmpty() }?.let { it.first() to it.last() },
        )
    }

    private fun exercicios(sessoes: List<Sessao>, catalogo: Map<String, app.lrfit.shared.domain.Exercicio>): List<Exercicio> =
        Evolucao.exerciciosFeitos(sessoes)
            .sortedWith(compareByDescending<Evolucao.ExercicioFeito> { it.sessoes }.thenByDescending { it.ultimaMillis })
            .take(MAX_EXERCICIOS)
            .mapNotNull { feito ->
                val id = feito.exercicioId
                val medida = Funcional.medida(catalogo[id])
                val nome = catalogo[id]?.nome ?: "Exercício"
                if (medida == TipoMedida.TEMPO_DISTANCIA) {
                    val minutos = Evolucao.minutosCardio(sessoes, id).sumOf { it.valor }
                    return@mapNotNull Exercicio(id, nome, medida, feito.sessoes, null, null, minutos)
                }
                val pontos = when (medida) {
                    TipoMedida.CARGA_REPS -> Evolucao.pontos(sessoes, id, Evolucao.Metrica.CARGA)
                    else -> Evolucao.melhorSerieSemCarga(sessoes, id, medida)
                }
                if (pontos.isEmpty()) return@mapNotNull null
                Exercicio(id, nome, medida, feito.sessoes, pontos.first().valor, pontos.last().valor, pontos.maxOf { it.valor })
            }

    private const val DIA_MS = 24 * 60 * 60 * 1000L
}
