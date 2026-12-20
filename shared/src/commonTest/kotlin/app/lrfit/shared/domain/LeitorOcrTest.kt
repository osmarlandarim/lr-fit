package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class LeitorOcrTest {

    private fun p(t: String, x: Float, y: Float) = LeitorOcr.PalavraOcr(t, x, y, 10f)

    @Test
    fun juntaColunasDaMesmaAlturaNumaLinhaDaEsquerdaParaADireita() {
        // Blocos por coluna, fora de ordem, com pequenas diferencas de altura.
        val palavras = listOf(
            p("Séries", 300f, 100f), p("Exercício", 50f, 101f), p("Reps", 380f, 99f), p("Pausa", 450f, 100f), p("Execução", 520f, 102f),
            p("3", 305f, 130f), p("Supino", 50f, 131f), p("reto", 95f, 129f), p("10-12", 380f, 130f), p("60s", 450f, 131f),
        )
        val linhas = LeitorOcr.linhas(1, palavras)
        assertEquals(listOf("Exercício Séries Reps Pausa Execução", "Supino reto 3 10-12 60s"), linhas.map { it.texto })
        assertEquals(1, linhas.first().pagina)
    }

    @Test
    fun tabelaReconhecidaPassaPeloMesmoLeitorDaFicha() {
        val palavras = listOf(
            p("FICHA", 50f, 60f), p("A", 100f, 60f),
            p("Exercício", 50f, 100f), p("Séries", 300f, 100f), p("Reps", 380f, 100f), p("Pausa", 450f, 100f), p("Execução", 520f, 100f),
            p("Supino", 50f, 130f), p("reto", 95f, 130f), p("3", 305f, 130f), p("10-12", 380f, 130f), p("60s", 450f, 130f),
            p("Remada", 50f, 160f), p("baixa", 110f, 160f), p("4", 305f, 160f), p("8", 380f, 160f), p("90s", 450f, 160f),
        )
        val ficha = LeitorFichaPdf.ler(LeitorOcr.linhas(1, palavras))
        val itens = ficha.treinos.single().itens
        assertEquals(listOf("Supino reto", "Remada baixa"), itens.map { it.nome })
        assertEquals(listOf(3, 4), itens.map { it.series })
        assertEquals(listOf(60, 90), itens.map { it.descansoS })
    }
}
