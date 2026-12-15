package app.lrfit.shared.domain

import kotlinx.serialization.Serializable

/** RF02 — Tipo de dia (ex.: "Costas e bíceps") com os musculos que ele trabalha. */
@Serializable
data class TipoDia(
    val id: String,
    val nome: String,
    /** Cor em hex (#RRGGBB) para identificar o tipo. */
    val cor: String = "#888888",
    /** Musculos do tipo, do mais importante para o menos. */
    val musculos: List<String> = emptyList(),
    /** Criado pela usuaria (os padrao do app vem com usuario nulo). */
    val proprio: Boolean = false,
)

/**
 * RF02 — Monta o treino do dia a partir dos musculos escolhidos.
 *
 * Regras:
 * - So entram exercicios cujo musculo principal e um dos escolhidos (arquivados nao).
 * - Em cada musculo, prioridade: (1) exercicios da ficha, (2) ja feitos (mais recente primeiro),
 *   (3) catalogo; compostos antes de isolados como desempate.
 * - Distribuicao: um exercicio por musculo, na ordem do tipo; depois mais um para cada, ate
 *   completar a quantidade (padrao [QUANTIDADE_PADRAO], entre [MINIMO] e [MAXIMO]).
 * - Ordem final: compostos antes de isolados, mantendo a ordem dos musculos.
 * - Series e repeticoes: as da ficha; senao as do ultimo registro; senao 3 x 10-12.
 */
object Sugestao {

    const val MINIMO = 5
    const val MAXIMO = 7
    const val QUANTIDADE_PADRAO = 6

    /** Padroes de movimento multiarticulares (envolvem mais de uma articulacao). */
    private val COMPOSTOS = setOf(
        "empurrar_horizontal", "empurrar_vertical", "puxar_horizontal", "puxar_vertical",
        "agachar", "afundar", "dobrar_quadril",
    )

    fun composto(e: Exercicio): Boolean =
        e.padraoMovimento?.let { it in COMPOSTOS } ?: (e.musculosSecundarios.size >= 2)

    fun montar(
        musculos: List<String>,
        catalogo: Collection<Exercicio>,
        ficha: Ficha?,
        historico: List<Sessao>,
        quantidade: Int = QUANTIDADE_PADRAO,
    ): List<ItemTreino> {
        val alvo = musculos.distinct()
        val naFicha = ficha?.treinos.orEmpty().flatMap { it.itens }.distinctBy { it.exercicioId }.associateBy { it.exercicioId }
        val ultimaVez = mutableMapOf<String, Long>()
        for (s in historico) for (serie in s.series) {
            ultimaVez[serie.exercicioId] = maxOf(ultimaVez[serie.exercicioId] ?: 0L, s.inicioMillis)
        }

        val prioridade = compareBy<Exercicio>(
            { if (it.id in naFicha) 0 else if (it.id in ultimaVez) 1 else 2 },
            { -(ultimaVez[it.id] ?: 0L) },
            { if (composto(it)) 0 else 1 },
            { it.nome.lowercase() },
        )
        val candidatos = alvo.associateWith { m ->
            catalogo.filter { !it.arquivado && it.musculoPrincipal == m }.sortedWith(prioridade).toMutableList()
        }

        val escolhidos = mutableListOf<Exercicio>()
        while (escolhidos.size < quantidade) {
            var escolheu = false
            for (m in alvo) {
                if (escolhidos.size >= quantidade) break
                val lista = candidatos.getValue(m)
                if (lista.isEmpty()) continue
                escolhidos += lista.removeAt(0)
                escolheu = true
            }
            if (!escolheu) break
        }

        val ordemMusculo = alvo.withIndex().associate { it.value to it.index }
        return escolhidos
            .withIndex()
            .sortedWith(compareBy({ if (composto(it.value)) 0 else 1 }, { ordemMusculo[it.value.musculoPrincipal] }, { it.index }))
            .map { (_, e) -> naFicha[e.id] ?: itemPeloHistorico(e.id, historico) }
    }

    /** Series e repeticoes da ultima vez; sem historico, 3 x 10-12. */
    fun itemPeloHistorico(exercicioId: String, historico: List<Sessao>): ItemTreino {
        val ultima = UltimaCarga.buscar(historico, exercicioId)?.series.orEmpty()
        if (ultima.isEmpty()) return ItemTreino(exercicioId)
        return ItemTreino(
            exercicioId = exercicioId,
            series = ultima.size.coerceIn(1, 6),
            repsAlvo = ultima.maxOf { it.reps }.toString(),
        )
    }
}
