package app.lrfit.shared.domain

import kotlinx.serialization.Serializable

/** RF04 (funcional, etapa 2) — Formatos do modo circuito. */
@Serializable
enum class FormatoCircuito(val rotulo: String, val descricao: String) {
    TABATA("Tabata", "Esforço e descanso curtos; a cada rodada, o próximo exercício da lista."),
    EMOM("EMOM", "A cada intervalo, um exercício: faça as repetições e descanse o que sobrar."),
    AMRAP("AMRAP", "O máximo de voltas pela lista no tempo escolhido."),
}

/**
 * Configuracao do circuito. O significado dos numeros muda com o formato:
 * - Tabata: [trabalhoS] de esforco, [descansoS] de descanso, [rodadas] rodadas.
 * - EMOM: um intervalo de [trabalhoS] por exercicio, [rodadas] intervalos.
 * - AMRAP: [trabalhoS] de tempo total, uma rodada so.
 */
@Serializable
data class ConfigCircuito(val formato: FormatoCircuito, val trabalhoS: Int, val descansoS: Int, val rodadas: Int)

/**
 * Linha do tempo do circuito (preparo, esforco e descanso) e o que ja foi concluido. O tempo
 * corre pelo relogio (decorrido desde o inicio, menos as pausas), entao a tela pode sair e
 * voltar sem perder a posicao.
 */
object Circuito {

    /** Contagem antes do primeiro esforco. */
    const val PREPARO_S = 10

    enum class TipoFase { PREPARO, TRABALHO, DESCANSO }

    /**
     * Uma fase. [exercicio] e o indice na lista do circuito (no descanso, o que vem a seguir;
     * nulo no AMRAP, que percorre a lista toda). [rodada] comeca em 1 (0 no preparo).
     */
    data class Fase(val tipo: TipoFase, val duracaoS: Int, val rodada: Int, val exercicio: Int?)

    /** Onde o circuito esta: fase atual e segundos que faltam nela. */
    data class Posicao(val indice: Int, val restanteS: Int, val terminou: Boolean)

    /** Limites dos ajustes: (minimo, maximo, passo). */
    data class Faixa(val minimo: Int, val maximo: Int, val passo: Int) {
        fun ajustar(valor: Int, sinal: Int) = (valor + sinal * passo).coerceIn(minimo, maximo)
    }

    val TRABALHO_TABATA = Faixa(5, 300, 5)
    val DESCANSO_TABATA = Faixa(0, 300, 5)
    val RODADAS_TABATA = Faixa(1, 50, 1)
    val INTERVALO_EMOM = Faixa(30, 300, 15)
    val RODADAS_EMOM = Faixa(1, 60, 1)
    /** AMRAP em minutos. */
    val MINUTOS_AMRAP = Faixa(1, 90, 1)

    fun padrao(formato: FormatoCircuito, exercicios: Int): ConfigCircuito = when (formato) {
        FormatoCircuito.TABATA -> ConfigCircuito(formato, trabalhoS = 20, descansoS = 10, rodadas = 8)
        // Tres voltas pela lista, entre 5 e 30 minutos.
        FormatoCircuito.EMOM -> ConfigCircuito(formato, trabalhoS = 60, descansoS = 0, rodadas = (exercicios * 3).coerceIn(5, 30))
        FormatoCircuito.AMRAP -> ConfigCircuito(formato, trabalhoS = 12 * 60, descansoS = 0, rodadas = 1)
    }

    fun fases(config: ConfigCircuito, exercicios: Int): List<Fase> {
        require(exercicios > 0)
        val amrap = config.formato == FormatoCircuito.AMRAP
        val lista = mutableListOf(Fase(TipoFase.PREPARO, PREPARO_S, 0, if (amrap) null else 0))
        if (amrap) {
            lista += Fase(TipoFase.TRABALHO, config.trabalhoS, 1, null)
            return lista
        }
        repeat(config.rodadas) { r ->
            lista += Fase(TipoFase.TRABALHO, config.trabalhoS, r + 1, r % exercicios)
            val ultima = r == config.rodadas - 1
            if (config.formato == FormatoCircuito.TABATA && config.descansoS > 0 && !ultima) {
                lista += Fase(TipoFase.DESCANSO, config.descansoS, r + 1, (r + 1) % exercicios)
            }
        }
        return lista
    }

    fun duracaoTotalS(fases: List<Fase>): Int = fases.sumOf { it.duracaoS }

    fun posicao(fases: List<Fase>, decorridoMs: Long): Posicao {
        var inicioMs = 0L
        fases.forEachIndexed { i, f ->
            val fimMs = inicioMs + f.duracaoS * 1000L
            if (decorridoMs < fimMs) {
                // Arredonda para cima: "3, 2, 1" e nao "2, 1, 0".
                return Posicao(i, ((fimMs - decorridoMs + 999) / 1000).toInt(), terminou = false)
            }
            inicioMs = fimMs
        }
        return Posicao(fases.lastIndex, 0, terminou = true)
    }

    /**
     * Avisos por vibracao (relogio): tempo desde o inicio, em ms, e se e o aviso longo (troca de
     * fase e fim) ou um toque curto dos 3 ultimos segundos. Fases curtas (menos de 6 s) so tem o longo.
     */
    fun avisos(fases: List<Fase>): List<Pair<Long, Boolean>> {
        val lista = mutableListOf<Pair<Long, Boolean>>()
        var fimMs = 0L
        fases.forEach { f ->
            fimMs += f.duracaoS * 1000L
            if (f.duracaoS >= 6) (3 downTo 1).forEach { s -> lista += (fimMs - s * 1000L) to false }
            lista += fimMs to true
        }
        return lista
    }

    /** Indices das fases de esforco ja terminadas ate [decorridoMs], na ordem. */
    fun esforcosConcluidos(fases: List<Fase>, decorridoMs: Long): List<Int> {
        var fimMs = 0L
        return fases.indices.filter { i ->
            fimMs += fases[i].duracaoS * 1000L
            fases[i].tipo == TipoFase.TRABALHO && fimMs <= decorridoMs
        }
    }

    /**
     * Segundos a gravar num exercicio por tempo (prancha): no Tabata, o tempo de esforco; nos
     * outros, nulo (vale o tempo ja preenchido na serie).
     */
    fun segundosDoEsforco(config: ConfigCircuito): Int? =
        if (config.formato == FormatoCircuito.TABATA) config.trabalhoS else null

    /** "8 rodadas de 20s / 10s · 4 min", "12 intervalos de 1 min", "AMRAP de 12 min". */
    fun resumo(config: ConfigCircuito, exercicios: Int): String {
        val total = duracaoTotalS(fases(config, exercicios)) - PREPARO_S
        return when (config.formato) {
            FormatoCircuito.TABATA ->
                "${config.rodadas} rodadas de ${config.trabalhoS}s / ${config.descansoS}s · ${tempo(total)}"
            FormatoCircuito.EMOM -> "${config.rodadas} intervalos de ${tempo(config.trabalhoS)} · ${tempo(total)}"
            FormatoCircuito.AMRAP -> "AMRAP de ${tempo(config.trabalhoS)}"
        }
    }

    /** "45s", "1 min", "1 min 30s", "4 min". */
    fun tempo(segundos: Int): String {
        val m = segundos / 60
        val s = segundos % 60
        return when {
            m == 0 -> "${s}s"
            s == 0 -> "$m min"
            else -> "$m min ${s}s"
        }
    }
}
