package app.lrfit.shared.domain

/**
 * RF08 — Corrigir as series de um treino ja feito: mudar carga e repeticoes, apagar uma serie
 * lancada por engano ou incluir uma que faltou.
 */
object CorrecaoSeries {

    const val PESO_MAXIMO_KG = 1000.0
    const val REPS_MAXIMO = 200

    /** Distancia de uma serie incluida para a anterior (so para manter a ordem). */
    private const val INTERVALO_MS = 1_000L

    /** Mensagem para a tela, ou nulo se estiver tudo certo. */
    fun validar(pesoKg: Double?, reps: Int?): String? = when {
        pesoKg == null -> "Informe a carga (0 para peso do corpo)."
        pesoKg > PESO_MAXIMO_KG -> "A carga pode ser de no máximo 1000 kg."
        reps == null || reps < 1 -> "Informe as repetições."
        reps > REPS_MAXIMO -> "As repetições podem ser no máximo $REPS_MAXIMO."
        else -> null
    }

    /**
     * Horario de uma serie incluida em [exercicioId]: logo depois da ultima dele; exercicio
     * novo no treino entra depois da ultima serie (ou no inicio, se nao houver nenhuma).
     */
    fun horarioNova(series: List<Serie>, exercicioId: String, inicioMillis: Long): Long {
        val ultimaDoExercicio = series.filter { it.exercicioId == exercicioId }.maxOfOrNull { it.feitaEmMillis }
        return (ultimaDoExercicio ?: series.maxOfOrNull { it.feitaEmMillis } ?: inicioMillis) + INTERVALO_MS
    }

    /**
     * Series prontas para salvar: numeradas de novo por exercicio (na ordem em que foram feitas)
     * e com o recorde recalculado contra os treinos anteriores a este.
     */
    fun preparar(sessao: Sessao, series: List<Serie>, historico: List<Sessao>): List<Serie> {
        val anteriores = historico.filter { it.id != sessao.id && it.inicioMillis < sessao.inicioMillis }
        val contagem = mutableMapOf<String, Int>()
        val feitas = mutableListOf<Serie>()
        return series.sortedBy { it.feitaEmMillis }.map { s ->
            val numero = (contagem[s.exercicioId] ?: 0) + 1
            contagem[s.exercicioId] = numero
            val numerada = s.copy(numero = numero)
            numerada.copy(recorde = Execucao.recordes(numerada, anteriores, feitas).isNotEmpty())
                .also { feitas += it }
        }
    }

    data class Mudancas(
        val novas: List<Serie>,
        val alteradas: List<Serie>,
        val removidas: List<String>,
    ) {
        val vazia: Boolean get() = novas.isEmpty() && alteradas.isEmpty() && removidas.isEmpty()
    }

    /** O que mudou de [originais] para [corrigidas] (todas com id; id que nao existia = nova). */
    fun mudancas(originais: List<Serie>, corrigidas: List<Serie>): Mudancas {
        val porId = originais.associateBy { requireNotNull(it.id) { "Série sem id" } }
        val ids = corrigidas.map { requireNotNull(it.id) { "Série sem id" } }.toSet()
        return Mudancas(
            novas = corrigidas.filter { it.id !in porId },
            alteradas = corrigidas.filter { s -> porId[s.id]?.let { it != s } == true },
            removidas = porId.keys.filter { it !in ids },
        )
    }
}
