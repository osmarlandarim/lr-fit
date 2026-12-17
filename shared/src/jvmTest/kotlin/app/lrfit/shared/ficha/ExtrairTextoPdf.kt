package app.lrfit.shared.ficha

import app.lrfit.shared.domain.LeitorFichaPdf
import app.lrfit.shared.domain.LinhaPdf
import app.lrfit.shared.domain.PalavraPdf
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.io.File
import kotlin.test.Test

/**
 * Ferramenta de desenvolvimento: com LRFIT_PDF apontando para um PDF de ficha, le o PDF como o
 * app faz e grava o resultado em build/pdf-ficha.txt (e as linhas com a posicao de cada palavra
 * em build/pdf-linhas.txt). Sem a variavel, nao faz nada
 * (o PDF real tem dados pessoais e nao entra no repositorio).
 */
class ExtrairTextoPdf {
    @Test
    fun extrair() {
        val caminho = System.getenv("LRFIT_PDF") ?: return
        val linhas = PDDocument.load(File(caminho)).use { LinhasPdfJvm().ler(it) }
        File("build/pdf-linhas.txt").writeText(
            linhas.joinToString("\n") { l -> "p${l.pagina}: " + l.palavras.joinToString(" ") { "${it.texto}@${it.x.toInt()}" } },
        )
        val ficha = LeitorFichaPdf.ler(linhas)
        File("build/pdf-ficha.txt").writeText(
            buildString {
                appendLine("Ficha: ${ficha.nome}")
                for (t in ficha.treinos) {
                    appendLine("== Treino ${t.nome} — ${t.titulo} — dias ${t.diasSemana}")
                    for (i in t.itens) appendLine("  ${i.nome} | ${i.series} | ${i.repsAlvo} | ${i.descansoS} | ${i.observacao}")
                }
            },
        )
    }
}

/**
 * Com LRFIT_GERAR_EXEMPLO, grava build/ficha-exemplo.pdf: ficha ficticia no formato de tabela
 * (para testar a importacao no aparelho sem usar um PDF real) e confere que o leitor a entende.
 */
class GerarFichaExemplo {
    @Test
    fun gerar() {
        System.getenv("LRFIT_GERAR_EXEMPLO") ?: return
        val fichas = listOf(
            Triple("A", "Pernas", listOf(
                listOf("Cadeira extensora", "3", "10–12", "90 s", "Suba firme, desça controlando."),
                listOf("Leg press 45°", "3", "8–12", "2 min", "Pés na largura do quadril."),
                listOf("Hip thrust máquina", "3", "8–12", "120 s", "Sem arquear a lombar."),
                listOf("Panturrilha sentada", "2", "12–20", "60 s", "Pausa no alongamento."),
            )),
            Triple("B", "Costas e braços", listOf(
                listOf("Puxada alta pegada fechada", "3", "8–12", "90 s", "Cotovelos para baixo."),
                listOf("Remada baixa articulada com", "3", "8–12", "90 s", "Peito apoiado,"),
                listOf("apoio no peito", "", "", "", "sem impulso."),
                listOf("Rosca Scott máquina", "2", "10–15", "SS", "Braço apoiado."),
                listOf("Tríceps na polia (corda)", "2", "10–15", "75 s", "Após a rosca."),
                listOf("Dead bug", "2", "8–10/lado", "45 s", "Lombar no chão."),
            )),
        )
        val xs = floatArrayOf(40f, 230f, 270f, 330f, 390f)
        PDDocument().use { doc ->
            val fonte = PDType1Font.HELVETICA
            fun texto(cs: PDPageContentStream, x: Float, y: Float, t: String, tam: Float = 10f) {
                if (t.isEmpty()) return
                cs.beginText(); cs.setFont(fonte, tam); cs.newLineAtOffset(x, y); cs.showText(t); cs.endText()
            }
            val capa = PDPage().also(doc::addPage)
            PDPageContentStream(doc, capa).use { texto(it, 40f, 700f, "Ficha de exemplo · Ciclo 01", 18f) }
            fichas.forEachIndexed { n, (letra, titulo, linhas) ->
                val pagina = PDPage().also(doc::addPage)
                PDPageContentStream(doc, pagina).use { cs ->
                    texto(cs, 40f, 720f, "0" + (n + 1) + " / FICHA " + letra, 12f)
                    texto(cs, 40f, 700f, titulo, 16f)
                    listOf("Exercício", "Sér.", "Reps", "Pausa", "Execução / foco").forEachIndexed { i, t -> texto(cs, xs[i], 670f, t) }
                    var y = 650f
                    for (l in linhas) {
                        l.forEachIndexed { i, t -> texto(cs, xs[i], y, t) }
                        y -= if (l[1].isEmpty()) 20f else 14f
                    }
                    texto(cs, 40f, y - 20f, "Observações: aqueça 5 minutos antes.")
                }
            }
            doc.save(File("build/ficha-exemplo.pdf"))
        }
        val linhas = PDDocument.load(File("build/ficha-exemplo.pdf")).use { LinhasPdfJvm().ler(it) }
        val ficha = LeitorFichaPdf.ler(linhas)
        check(ficha.treinos.map { it.itens.size } == listOf(4, 5)) { ficha.toString() }
    }
}

/** Mesmo extrator do app (pdfbox-android), na versao JVM do PDFBox. */
private class LinhasPdfJvm : PDFTextStripper() {
    private val linhas = mutableListOf<LinhaPdf>()
    private val atual = mutableListOf<PalavraPdf>()

    init {
        sortByPosition = true
    }

    fun ler(doc: PDDocument): List<LinhaPdf> {
        getText(doc)
        fecharLinha()
        return linhas
    }

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        // Um trecho do PDFBox pode ter espacos; separa as palavras pela posicao de cada letra.
        var inicio = -1
        val sb = StringBuilder()
        for ((i, p) in textPositions.withIndex()) {
            val c = p.unicode
            if (c.isBlank()) {
                if (sb.isNotEmpty()) atual += PalavraPdf(sb.toString(), textPositions[inicio].xDirAdj)
                sb.clear()
                inicio = -1
            } else {
                if (inicio < 0) inicio = i
                sb.append(c)
            }
        }
        if (sb.isNotEmpty()) atual += PalavraPdf(sb.toString(), textPositions[inicio].xDirAdj)
    }

    override fun writeLineSeparator() = fecharLinha()

    override fun writePageEnd() {
        fecharLinha()
        super.writePageEnd()
    }

    private fun fecharLinha() {
        if (atual.isNotEmpty()) linhas += LinhaPdf(currentPageNo, atual.toList())
        atual.clear()
    }
}
