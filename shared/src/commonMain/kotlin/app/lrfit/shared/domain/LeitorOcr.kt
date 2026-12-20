package app.lrfit.shared.domain

/**
 * RF01 — PDF escaneado: o reconhecimento de texto do aparelho devolve palavras soltas, com a caixa
 * de cada uma. Aqui elas viram linhas, como as do PDF com texto, para o mesmo [LeitorFichaPdf].
 * Uma tabela costuma vir em blocos separados por coluna; por isso as palavras sao juntadas pela
 * altura na pagina, e nao pelos blocos.
 */
object LeitorOcr {

    /** Palavra reconhecida: [x] e [y] (centro vertical) e [altura] na mesma unidade da pagina do PDF. */
    data class PalavraOcr(val texto: String, val x: Float, val y: Float, val altura: Float)

    /** Abaixo disso de palavras com texto, o PDF e tratado como escaneado. */
    const val MINIMO_PALAVRAS_TEXTO = 15

    fun linhas(pagina: Int, palavras: List<PalavraOcr>): List<LinhaPdf> {
        val validas = palavras.filter { it.texto.isNotBlank() && it.altura > 0f }
        if (validas.isEmpty()) return emptyList()
        // Duas palavras estao na mesma linha se os centros ficam a menos de metade da altura tipica.
        val tolerancia = validas.map { it.altura }.sorted()[validas.size / 2] * 0.5f
        val grupos = mutableListOf<MutableList<PalavraOcr>>()
        for (p in validas.sortedBy { it.y }) {
            val grupo = grupos.lastOrNull()
            if (grupo != null && p.y - grupo.map { it.y }.average() <= tolerancia) grupo += p else grupos += mutableListOf(p)
        }
        return grupos.map { g -> LinhaPdf(pagina, g.sortedBy { it.x }.map { PalavraPdf(it.texto, it.x) }) }
    }
}
