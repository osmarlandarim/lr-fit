package app.lrfit.shared.domain

/**
 * RF08 — Ajustar data, hora e duracao de um treino ja feito (ex.: o treino de ontem registrado
 * hoje). As series andam junto com o inicio, para continuarem dentro do treino.
 */
object AjusteSessao {

    const val DURACAO_MAXIMA_MIN = 300
    private const val MINUTO_MS = 60_000L

    /** Mensagem para a tela, ou nulo se estiver tudo certo. */
    fun validar(inicioMillis: Long, duracaoMin: Int?, agoraMillis: Long): String? = when {
        duracaoMin == null || duracaoMin < 1 -> "Informe a duração em minutos."
        duracaoMin > DURACAO_MAXIMA_MIN -> "A duração pode ser de no máximo 5 horas."
        inicioMillis + duracaoMin * MINUTO_MS > agoraMillis + MINUTO_MS -> "O treino não pode terminar depois de agora."
        else -> null
    }

    fun fim(inicioMillis: Long, duracaoMin: Int): Long = inicioMillis + duracaoMin * MINUTO_MS

    /** Series com o horario deslocado junto com o novo inicio. */
    fun deslocar(sessao: Sessao, novoInicio: Long, novoFim: Long): Sessao {
        val delta = novoInicio - sessao.inicioMillis
        return sessao.copy(
            inicioMillis = novoInicio,
            fimMillis = novoFim,
            series = sessao.series.map { it.copy(feitaEmMillis = it.feitaEmMillis + delta) },
        )
    }
}
