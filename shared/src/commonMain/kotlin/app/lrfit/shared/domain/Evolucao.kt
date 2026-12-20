package app.lrfit.shared.domain

import kotlin.math.roundToInt

/**
 * RF07 / RF08 / RF15 — Calculos de historico e evolucao a partir das sessoes finalizadas.
 * Datas de calendario (dia, semana) dependem do fuso do aparelho: quem chama passa a funcao
 * que converte o instante em dia ou inicio de semana.
 * Trocas (RF03) contam para o exercicio executado, nao para o previsto.
 */
object Evolucao {

    enum class Metrica {
        /** Maior peso levantado na sessao (padrao). */
        CARGA,
        /** Soma de peso x repeticoes de todas as series do exercicio na sessao. */
        VOLUME,
        /** Maior 1RM estimado (Epley) da sessao. */
        UM_RM,
    }

    /** Um ponto do grafico de um exercicio: uma sessao. */
    data class Ponto(val sessaoId: String, val dataMillis: Long, val valor: Double)

    /** RF07 — Valor da [metrica] em cada sessao em que o exercicio foi feito, da mais antiga para a mais nova. */
    fun pontos(historico: List<Sessao>, exercicioId: String, metrica: Metrica, desdeMillis: Long? = null): List<Ponto> =
        historico
            .filter { desdeMillis == null || it.inicioMillis >= desdeMillis }
            .mapNotNull { s ->
                val series = s.series.filter { it.exercicioId == exercicioId }
                if (series.isEmpty()) return@mapNotNull null
                val valor = when (metrica) {
                    Metrica.CARGA -> series.maxOf { it.pesoKg }
                    Metrica.VOLUME -> series.sumOf { it.volumeKg }
                    Metrica.UM_RM -> series.maxOf { Recordes.umRmEpley(it.pesoKg, it.reps) }
                }
                Ponto(s.id, s.inicioMillis, valor)
            }
            .sortedBy { it.dataMillis }

    /** Uma marca pessoal com a sessao e a data em que foi atingida (a primeira vez). */
    data class Marca(val valor: Double, val sessaoId: String, val dataMillis: Long, val pesoKg: Double, val reps: Int)

    data class RecordesExercicio(
        val exercicioId: String,
        val maiorCarga: Marca,
        val maiorVolumeSerie: Marca,
        val maiorUmRm: Marca,
    )

    /** RF15 — Melhores marcas de um exercicio, com a data. Nulo se nunca foi feito. */
    fun recordes(historico: List<Sessao>, exercicioId: String): RecordesExercicio? {
        val series = historico
            .flatMap { s -> s.series.filter { it.exercicioId == exercicioId }.map { s to it } }
            .sortedBy { (s, serie) -> serie.feitaEmMillis.takeIf { it > 0 } ?: s.inicioMillis }
        if (series.isEmpty()) return null
        fun melhor(valor: (Serie) -> Double): Marca {
            var escolhida = series.first()
            for (par in series) if (valor(par.second) > valor(escolhida.second)) escolhida = par
            val (s, serie) = escolhida
            return Marca(valor(serie), s.id, s.inicioMillis, serie.pesoKg, serie.reps)
        }
        return RecordesExercicio(
            exercicioId = exercicioId,
            maiorCarga = melhor { it.pesoKg },
            maiorVolumeSerie = melhor { it.volumeKg },
            maiorUmRm = melhor { Recordes.umRmEpley(it.pesoKg, it.reps) },
        )
    }

    data class RecordeRecente(val sessaoId: String, val dataMillis: Long, val serie: Serie)

    /** RF15 — Series que bateram recorde, da mais recente para a mais antiga. */
    fun recordesRecentes(historico: List<Sessao>, limite: Int = 10): List<RecordeRecente> =
        historico
            .flatMap { s -> s.series.filter { it.recorde }.map { RecordeRecente(s.id, s.inicioMillis, it) } }
            .sortedByDescending { it.serie.feitaEmMillis.takeIf { m -> m > 0 } ?: it.dataMillis }
            .take(limite)

    data class ExercicioFeito(val exercicioId: String, val sessoes: Int, val ultimaMillis: Long)

    /** Exercicios ja feitos, do mais recente para o mais antigo (lista da evolucao). */
    fun exerciciosFeitos(historico: List<Sessao>): List<ExercicioFeito> =
        historico
            .flatMap { s -> s.series.map { it.exercicioId to s }.distinct() }
            .groupBy({ it.first }, { it.second })
            .map { (id, sessoes) -> ExercicioFeito(id, sessoes.distinctBy { it.id }.size, sessoes.maxOf { it.inicioMillis }) }
            .sortedByDescending { it.ultimaMillis }

    data class ResumoPeriodo(
        val treinos: Int,
        val series: Int,
        val volumeKg: Double,
        val recordes: Int,
        val duracaoMillis: Long,
        /** Tempo de cardio no periodo. */
        val cardioMillis: Long = 0,
        /** RF13 — Media da frequencia cardiaca media dos treinos que tem batimentos; nulo se nenhum tem. */
        val fcMedia: Int? = null,
        /** Quantos treinos do periodo tem batimentos (relogio ou cinta). */
        val treinosComFc: Int = 0,
    )

    /** RF15 — Totais das sessoes iniciadas em [inicioMillis, fimMillis). */
    fun resumo(historico: List<Sessao>, inicioMillis: Long, fimMillis: Long, catalogo: Map<String, Exercicio> = emptyMap()): ResumoPeriodo {
        val sessoes = historico.filter { it.inicioMillis in inicioMillis until fimMillis }
        val comFc = sessoes.mapNotNull { it.fcMedia }
        return ResumoPeriodo(
            treinos = sessoes.size,
            series = sessoes.sumOf { it.series.size },
            volumeKg = sessoes.sumOf { it.volumeTotalKg },
            recordes = sessoes.sumOf { s -> s.series.count { it.recorde } },
            duracaoMillis = sessoes.sumOf { s -> s.fimMillis?.let { (it - s.inicioMillis).coerceAtLeast(0) } ?: 0 },
            cardioMillis = sessoes.sumOf { Cardio.tempoMillis(it.series, catalogo) },
            fcMedia = comFc.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            treinosComFc = comFc.size,
        )
    }

    /**
     * RF15 — Treinos esperados pela meta semanal ate agora no periodo: a meta vezes as semanas ja
     * comecadas (a semana em curso conta inteira). Ex.: meta 3, 10 dias de periodo = 2 semanas = 6.
     */
    fun metaNoPeriodo(metaSemanal: Int, inicioMillis: Long, agoraMillis: Long): Int {
        val dias = ((agoraMillis - inicioMillis) / DIA_MS + 1).coerceAtLeast(1)
        return metaSemanal * ((dias + 6) / 7).toInt()
    }

    /**
     * RF15 — Musculos principais com volume desde [desdeMillis], do mais treinado para o menos
     * (opcoes do filtro do volume por semana).
     */
    fun musculosComVolume(historico: List<Sessao>, desdeMillis: Long, musculoPrincipal: (exercicioId: String) -> String?): List<String> =
        historico
            .filter { it.inicioMillis >= desdeMillis }
            .flatMap { it.series }
            .filter { it.volumeKg > 0 }
            .groupBy { musculoPrincipal(it.exercicioId) }
            .filterKeys { it != null }
            .mapValues { (_, s) -> s.sumOf { it.volumeKg } }
            .entries.sortedByDescending { it.value }
            .map { it.key!! }

    /** Cardio — minutos do exercicio em cada sessao, da mais antiga para a mais nova. */
    fun minutosCardio(historico: List<Sessao>, exercicioId: String, desdeMillis: Long? = null): List<Ponto> =
        historico
            .filter { desdeMillis == null || it.inicioMillis >= desdeMillis }
            .mapNotNull { s ->
                val series = s.series.filter { it.exercicioId == exercicioId && it.duracaoS != null }
                if (series.isEmpty()) null else Ponto(s.id, s.inicioMillis, series.sumOf { it.duracaoS ?: 0 } / 60.0)
            }
            .sortedBy { it.dataMillis }

    /**
     * Funcional sem carga: a melhor serie de cada treino, em repeticoes ([TipoMedida.REPS]) ou
     * em segundos ([TipoMedida.TEMPO]).
     */
    fun melhorSerieSemCarga(historico: List<Sessao>, exercicioId: String, medida: TipoMedida, desdeMillis: Long? = null): List<Ponto> =
        historico
            .filter { desdeMillis == null || it.inicioMillis >= desdeMillis }
            .mapNotNull { s ->
                val valores = s.series.filter { it.exercicioId == exercicioId }.map {
                    if (medida == TipoMedida.TEMPO) it.duracaoS ?: 0 else it.reps
                }
                valores.maxOrNull()?.takeIf { it > 0 }?.let { Ponto(s.id, s.inicioMillis, it.toDouble()) }
            }
            .sortedBy { it.dataMillis }

    /** Variacao percentual de [atual] sobre [anterior]; nulo quando nao ha base para comparar. */
    fun variacaoPct(atual: Double, anterior: Double): Double? =
        if (anterior <= 0.0) null else (atual - anterior) / anterior * 100.0

    data class VolumeSemana(val inicioSemanaMillis: Long, val volumeKg: Double, val treinos: Int)

    /**
     * RF15 — Volume por semana, incluindo semanas sem treino (para mostrar as quedas).
     * @param inicioDaSemana converte um instante no inicio (segunda 00:00, fuso local) da semana dele.
     * @param semanas quantas semanas ate a de [agoraMillis], inclusive.
     * @param musculo quando informado, so as series cujo musculo principal e esse.
     */
    fun volumeSemanal(
        historico: List<Sessao>,
        agoraMillis: Long,
        semanas: Int,
        inicioDaSemana: (Long) -> Long,
        musculoPrincipal: ((exercicioId: String) -> String?)? = null,
        musculo: String? = null,
    ): List<VolumeSemana> {
        val semanaAtual = inicioDaSemana(agoraMillis)
        val inicios = (semanas - 1 downTo 0).map { inicioDaSemana(semanaAtual - it * SEMANA_MS + SEMANA_MS / 2) }
        val porSemana = historico.groupBy { inicioDaSemana(it.inicioMillis) }
        return inicios.map { inicio ->
            val sessoes = porSemana[inicio].orEmpty()
            val series = sessoes.flatMap { it.series }
                .filter { musculo == null || musculoPrincipal?.invoke(it.exercicioId) == musculo }
            VolumeSemana(inicio, series.sumOf { it.volumeKg }, sessoes.size)
        }
    }

    /** RF08 — Sessoes agrupadas por dia (chave = [diaDe], ex.: epoch day local). */
    fun porDia(historico: List<Sessao>, diaDe: (Long) -> Long): Map<Long, List<Sessao>> =
        historico.groupBy { diaDe(it.inicioMillis) }.mapValues { (_, s) -> s.sortedBy { it.inicioMillis } }

    /** RF08 — Quantas vezes cada treino (A, B...) foi feito; chave nula = sessao sem treino da ficha. */
    fun frequenciaPorTreino(sessoes: List<Sessao>): Map<String?, Int> =
        sessoes.groupingBy { it.treinoId }.eachCount()

    /**
     * RF08 — Semanas seguidas, ate a atual, com pelo menos [minimo] treinos. A semana atual so
     * quebra a sequencia depois de terminar.
     */
    fun semanasSeguidas(historico: List<Sessao>, agoraMillis: Long, inicioDaSemana: (Long) -> Long, minimo: Int = 1): Int {
        val porSemana = historico.groupingBy { inicioDaSemana(it.inicioMillis) }.eachCount()
        var semana = inicioDaSemana(agoraMillis)
        var total = 0
        if ((porSemana[semana] ?: 0) >= minimo) total++
        while (true) {
            semana = inicioDaSemana(semana - SEMANA_MS / 2)
            if ((porSemana[semana] ?: 0) >= minimo) total++ else break
        }
        return total
    }

    private const val DIA_MS = 86_400_000L
    private const val SEMANA_MS = 7 * DIA_MS
}
