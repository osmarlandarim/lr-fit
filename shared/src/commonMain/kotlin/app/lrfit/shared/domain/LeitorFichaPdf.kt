package app.lrfit.shared.domain

/** Uma palavra do PDF com a posicao horizontal (pontos a partir da margem esquerda). */
data class PalavraPdf(val texto: String, val x: Float)

/** Uma linha do PDF, na ordem de leitura. */
data class LinhaPdf(val pagina: Int, val palavras: List<PalavraPdf>) {
    val texto: String get() = palavras.joinToString(" ") { it.texto }
}

/** RF01 — O que foi lido do PDF, antes da revisao. */
data class FichaImportada(
    /** Ex.: "Ciclo 04"; nulo se o PDF nao trouxer. */
    val nome: String?,
    val treinos: List<TreinoImportado>,
)

data class TreinoImportado(
    /** Letra do treino (A, B, C...). */
    val nome: String,
    /** Titulo da ficha no PDF, ex.: "Quadríceps & glúteos". */
    val titulo: String?,
    val itens: List<ItemImportado>,
    /** Dias da semana do PDF (1 = segunda ... 7 = domingo); vazio se nao trouxer ou for opcional. */
    val diasSemana: Set<Int> = emptySet(),
)

data class ItemImportado(
    /** Nome como esta no PDF. */
    val nome: String,
    val series: Int,
    val repsAlvo: String?,
    val descansoS: Int?,
    val observacao: String?,
    /** "SS" no PDF: feito em sequencia com o proximo, sem descanso. */
    val superserie: Boolean = false,
)

/**
 * RF01 — Le as tabelas de treino de um PDF de ficha.
 *
 * Procura o cabecalho "Exercício · Sér. · Reps · Pausa · Execução" e usa a posicao horizontal
 * de cada palavra para saber a coluna (nomes longos quebram em duas linhas misturados com a
 * coluna de execucao). "FICHA A" / "TREINO B" antes da tabela da a letra; sem isso, A, B, C...
 * Sem tabela, tenta o formato de lista ("Leg press 45°  3 × 8–12"), em [LeitorListaPdf].
 */
object LeitorFichaPdf {

    private enum class Coluna { EXERCICIO, SERIES, REPS, PAUSA, EXECUCAO }

    /** Folga para palavras que comecam um pouco antes do titulo da coluna. */
    private const val FOLGA = 4f

    internal val marcaTreino = Regex("""^(?:\d+\s*/\s*)?(?:FICHA|TREINO)\s+([A-Za-z])$""", RegexOption.IGNORE_CASE)
    private val ciclo = Regex("""\bCICLO\s+(\d+)\b""", RegexOption.IGNORE_CASE)
    private val numero = Regex("""\d+""")

    fun ler(linhas: List<LinhaPdf>): FichaImportada {
        val treinos = mutableListOf<TreinoImportado>()
        var letra: String? = null
        var titulo: String? = null
        var esperandoTitulo = false
        var colunas: List<Pair<Float, Coluna>>? = null
        var paginaTabela = -1
        val linhasTabela = mutableListOf<MutableMap<Coluna, String>>()

        fun fecharTabela() {
            if (colunas == null) return
            colunas = null
            val itens = linhasTabela.mapNotNull(::item)
            linhasTabela.clear()
            if (itens.isEmpty()) return
            val usadas = treinos.map { it.nome }.toSet()
            val nome = letra?.uppercase()?.takeIf { it !in usadas }
                ?: ('A'..'Z').map { it.toString() }.first { it !in usadas }
            treinos += TreinoImportado(nome, titulo, itens)
            letra = null
            titulo = null
        }

        for (linha in linhas) {
            if (linha.palavras.isEmpty()) continue
            val texto = linha.texto.trim()

            val marca = marcaTreino.find(texto)
            if (marca != null) {
                fecharTabela()
                letra = marca.groupValues[1]
                titulo = null
                esperandoTitulo = true
                continue
            }

            val cabecalho = cabecalho(linha)
            if (cabecalho != null) {
                fecharTabela()
                colunas = cabecalho
                paginaTabela = linha.pagina
                esperandoTitulo = false
                continue
            }

            val cols = colunas
            if (cols == null) {
                if (esperandoTitulo && linha.palavras.size <= 8) {
                    titulo = texto
                    esperandoTitulo = false
                }
                continue
            }

            // Fim da tabela: outra pagina, "Observações", "RIR:" etc.
            val primeira = CadastroExercicio.chave(linha.palavras.first().texto)
            if (linha.pagina != paginaTabela || primeira.startsWith("observa") || primeira.startsWith("rir")) {
                fecharTabela()
                continue
            }

            val porColuna = mutableMapOf<Coluna, String>()
            for (p in linha.palavras) {
                val c = cols.lastOrNull { (x, _) -> p.x >= x - FOLGA }?.second ?: Coluna.EXERCICIO
                porColuna[c] = listOfNotNull(porColuna[c], p.texto).joinToString(" ")
            }
            val novaLinha = porColuna[Coluna.SERIES]?.let { numero.matchesAt(it.trim(), 0) } == true
            if (novaLinha) {
                linhasTabela += porColuna
            } else {
                // Continuacao: nome ou execucao que quebrou de linha.
                val atual = linhasTabela.lastOrNull() ?: continue
                for ((c, t) in porColuna) atual[c] = listOfNotNull(atual[c], t).joinToString(" ")
            }
        }
        fecharTabela()
        if (treinos.isEmpty()) treinos += LeitorListaPdf.ler(linhas)

        val nome = linhas.firstNotNullOfOrNull { ciclo.find(it.texto) }?.let { "Ciclo ${it.groupValues[1]}" }
        return FichaImportada(nome, treinos)
    }

    /** Colunas pelo cabecalho da tabela; nulo se a linha nao for um cabecalho. */
    private fun cabecalho(linha: LinhaPdf): List<Pair<Float, Coluna>>? {
        val achadas = mutableListOf<Pair<Float, Coluna>>()
        for (p in linha.palavras) {
            val k = CadastroExercicio.chave(p.texto)
            val c = when {
                k.startsWith("exerc") -> Coluna.EXERCICIO
                k.startsWith("ser") -> Coluna.SERIES
                k.startsWith("rep") -> Coluna.REPS
                k.startsWith("pausa") || k.startsWith("descanso") || k.startsWith("interv") -> Coluna.PAUSA
                k.startsWith("exec") || k.startsWith("observ") || k.startsWith("tecnica") -> Coluna.EXECUCAO
                else -> null
            } ?: continue
            if (achadas.none { it.second == c }) achadas += p.x to c
        }
        val tem = achadas.map { it.second }.toSet()
        if (Coluna.EXERCICIO !in tem || Coluna.SERIES !in tem || Coluna.REPS !in tem) return null
        // Cabecalho e uma linha curta, quase so com os titulos (nao um paragrafo que cita "séries").
        if (tem.size < 4 || linha.palavras.size > achadas.size * 2 + 2) return null
        return achadas.sortedBy { it.first }
    }

    private fun item(linha: Map<Coluna, String>): ItemImportado? {
        val nome = linha[Coluna.EXERCICIO]?.let(CadastroExercicio::normalizarNome)?.takeIf { it.length in 2..80 } ?: return null
        val series = linha[Coluna.SERIES]?.let { numero.find(it)?.value?.toIntOrNull() }?.coerceIn(1, 20) ?: return null
        val reps = linha[Coluna.REPS]?.let(::traco)?.replace(Regex("""\s*-\s*"""), "-")?.trim()?.takeIf { numero.containsMatchIn(it) } ?: return null
        val pausa = linha[Coluna.PAUSA]?.trim().orEmpty()
        val superserie = CadastroExercicio.chave(pausa).let { it == "ss" || it.startsWith("ss ") }
        val descanso = when {
            superserie -> 0
            else -> numero.find(pausa)?.value?.toIntOrNull()?.let { if (CadastroExercicio.chave(pausa).contains("min")) it * 60 else it }
        }?.coerceIn(0, 900)
        val execucao = linha[Coluna.EXECUCAO]?.trim()?.takeIf { it.isNotEmpty() }
        val observacao = listOfNotNull("Supersérie com o próximo exercício.".takeIf { superserie }, execucao)
            .joinToString(" ").takeIf { it.isNotEmpty() }?.take(300)
        return ItemImportado(nome, series, reps, descanso, observacao, superserie)
    }

    internal fun traco(texto: String) = texto.replace('–', '-').replace('—', '-')
}
