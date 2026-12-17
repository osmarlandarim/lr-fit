package app.lrfit.shared.domain

/**
 * RF03 / RF04 / RF06 — Regras da execucao de um treino.
 * Funcoes puras: a tela guarda o estado e chama estas regras.
 */
object Execucao {

    const val REPS_SEM_PRESCRICAO = 10

    /** Primeiro numero do texto prescrito ("10-12" -> 10, "15" -> 15, "ate a falha" -> nulo). */
    fun repsIniciais(repsAlvo: String?): Int? =
        repsAlvo?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() }?.takeIf { it > 0 }

    /**
     * Valores pre-preenchidos da serie [numero] (RF04): os da ultima vez em que o exercicio foi
     * feito; sem historico, a carga e as repeticoes prescritas na ficha.
     */
    fun preenchimento(
        ultima: UltimaCarga.Resultado?,
        numero: Int,
        repsAlvo: String?,
        cargaAlvoKg: Double?,
    ): Pair<Double, Int> =
        UltimaCarga.sugestao(ultima, numero)
            ?: ((cargaAlvoKg ?: 0.0) to (repsIniciais(repsAlvo) ?: REPS_SEM_PRESCRICAO))

    /** Arredonda o peso para evitar 22.499999 depois de varios toques em +/-. */
    fun ajustarPeso(pesoKg: Double, deltaKg: Double): Double =
        (kotlin.math.round((pesoKg + deltaKg) * 100) / 100).coerceAtLeast(0.0)

    fun ajustarReps(reps: Int, delta: Int): Int = (reps + delta).coerceAtLeast(0)

    /**
     * Recordes da nova [serie] em relacao ao historico anterior e as series ja feitas nesta sessao.
     */
    fun recordes(serie: Serie, historico: List<Sessao>, feitasNaSessao: List<Serie>): Set<Recordes.Tipo> {
        // Primeira vez no exercicio: nao ha marca a bater, nem entre as series desta sessao.
        if (Recordes.marcas(historico, serie.exercicioId) == Recordes.Marcas.VAZIO) return emptySet()
        val anteriores = historico + Sessao(id = "_atual", inicioMillis = Long.MAX_VALUE, series = feitasNaSessao)
        return Recordes.recordesBatidos(serie, Recordes.marcas(anteriores, serie.exercicioId))
    }

    /**
     * RF03 — Alternativas para trocar [previsto] (mesmo musculo principal), na ordem:
     * 1) ja feitas pela usuaria, 2) mesmo padrao de movimento, 3) mesmo musculo com outro equipamento.
     */
    fun alternativas(previsto: Exercicio, catalogo: Collection<Exercicio>, historico: List<Sessao>): List<Exercicio> {
        val feitos = historico.flatMapTo(mutableSetOf()) { s -> s.series.map { it.exercicioId } }
        fun grupo(e: Exercicio) = when {
            e.id in feitos -> 0
            previsto.padraoMovimento != null && e.padraoMovimento == previsto.padraoMovimento -> 1
            else -> 2
        }
        return catalogo
            .filter { it.id != previsto.id && !it.arquivado && it.musculoPrincipal == previsto.musculoPrincipal }
            .sortedWith(compareBy<Exercicio>({ grupo(it) }, { it.nome.lowercase() }))
    }

    data class Resumo(
        val duracaoMillis: Long,
        val exercicios: Int,
        val series: Int,
        val volumeKg: Double,
        val recordes: Int,
        val musculos: List<MapaMuscular.Carga>,
        /** Tempo de cardio (esteira, bicicleta...) dentro do treino. */
        val cardioMillis: Long = 0,
        /** RF13 — Frequencia cardiaca do treino (relogio). */
        val fcMedia: Int? = null,
        val fcMax: Int? = null,
    )

    /** RF06 / RF14 — Resumo mostrado ao finalizar. */
    fun resumo(series: List<Serie>, inicioMillis: Long, fimMillis: Long, catalogo: Map<String, Exercicio>) = Resumo(
        duracaoMillis = (fimMillis - inicioMillis).coerceAtLeast(0),
        exercicios = series.map { it.exercicioId }.distinct().size,
        series = series.size,
        volumeKg = series.sumOf { it.volumeKg },
        recordes = series.count { it.recorde },
        musculos = MapaMuscular.calcular(series, catalogo),
        cardioMillis = Cardio.tempoMillis(series, catalogo),
    )
}
