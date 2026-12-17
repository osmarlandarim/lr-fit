package app.lrfit.shared.domain

/**
 * Exercicios que nao sao anotados por carga x repeticoes (o funcional e parte da musculacao):
 * - [TipoMedida.REPS]: so repeticoes, peso do corpo (burpee, flexao). Grava reps com carga 0.
 * - [TipoMedida.TEMPO]: tempo em segundos (prancha, corda naval). Grava [Serie.duracaoS] com
 *   carga e repeticoes 0 e sem distancia.
 * O cardio (tempo e distancia) fica em [Cardio].
 */
object Funcional {

    const val SEGUNDOS_PADRAO = 30
    const val SEGUNDOS_MAXIMO = 3600
    const val PASSO_S = 5
    const val REPS_MAXIMO = 200

    /** Como anotar as series do exercicio (sem cadastro: carga e repeticoes). */
    fun medida(exercicio: Exercicio?): TipoMedida = exercicio?.medidaEfetiva ?: TipoMedida.CARGA_REPS

    /**
     * Segundos da serie [numero]: os da ultima vez (ou da ultima serie feita); sem historico,
     * o tempo da ficha ("30s", "45 seg", "1 min") ou [SEGUNDOS_PADRAO].
     */
    fun segundosIniciais(ultima: UltimaCarga.Resultado?, numero: Int, alvo: String?): Int {
        val series = ultima?.series.orEmpty().filter { it.duracaoS != null }
        val base = series.firstOrNull { it.numero == numero } ?: series.lastOrNull()
        return base?.duracaoS ?: segundosDoAlvo(alvo) ?: SEGUNDOS_PADRAO
    }

    /** Le o tempo escrito na ficha. "10-12" (repeticoes) nao e tempo: nulo. */
    fun segundosDoAlvo(alvo: String?): Int? {
        val texto = alvo?.lowercase() ?: return null
        Regex("""(\d+)\s*min""").find(texto)?.let { return it.groupValues[1].toInt() * 60 }
        Regex("""(\d+)\s*(s|seg|segundos)\b""").find(texto)?.let { return it.groupValues[1].toInt() }
        return null
    }

    /** Repeticoes da serie [numero]: as da ultima vez, as da ficha ou o padrao. */
    fun repsIniciais(ultima: UltimaCarga.Resultado?, numero: Int, repsAlvo: String?): Int =
        Execucao.preenchimento(ultima, numero, repsAlvo, null).second

    fun validarSegundos(segundos: Int?): String? = when {
        segundos == null || segundos < 1 -> "Informe o tempo em segundos."
        segundos > SEGUNDOS_MAXIMO -> "O tempo pode ser de no máximo 1 hora."
        else -> null
    }

    fun validarReps(reps: Int?): String? = when {
        reps == null || reps < 1 -> "Informe as repetições."
        reps > REPS_MAXIMO -> "Confira as repetições."
        else -> null
    }

    fun serieTempo(base: Serie, segundos: Int): Serie =
        base.copy(pesoKg = 0.0, reps = 0, duracaoS = segundos, distanciaKm = null)

    fun serieReps(base: Serie, reps: Int): Serie =
        base.copy(pesoKg = 0.0, reps = reps, duracaoS = null, distanciaKm = null)

    /** +/- [PASSO_S] segundos. */
    fun ajustarSegundos(segundos: Int, sinal: Int): Int = (segundos + sinal * PASSO_S).coerceIn(0, SEGUNDOS_MAXIMO)
}
