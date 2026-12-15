package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LeitorFichaPdfTest {

    /** Monta uma linha a partir de pares (x, texto); cada texto pode ter varias palavras. */
    private fun linha(pagina: Int, vararg trechos: Pair<Int, String>) = LinhaPdf(
        pagina,
        trechos.flatMap { (x, t) -> t.split(" ").mapIndexed { i, p -> PalavraPdf(p, x + i * 8f) } },
    )

    private fun cabecalho(pagina: Int) =
        linha(pagina, 40 to "Exercício", 200 to "Sér.", 240 to "Reps", 290 to "Pausa", 340 to "Execução / foco")

    @Test
    fun `le as fichas com letra, titulo, nome quebrado em duas linhas e supersérie`() {
        val linhas = listOf(
            linha(1, 40 to "Programa de treino · Ciclo 04"),
            linha(2, 40 to "01 / FICHA A"),
            linha(2, 40 to "Pernas"),
            cabecalho(2),
            linha(2, 40 to "Hack squat", 200 to "3", 240 to "8–12", 290 to "120–150 s", 340 to "Pés firmes."),
            linha(2, 40 to "Leg press unilateral", 200 to "2", 240 to "10 – 12/lado", 290 to "2 min", 340 to "Sem girar"),
            linha(2, 340 to "a pelve."),
            linha(2, 40 to "Observações: aqueça antes."),
            linha(3, 40 to "02 / FICHA B"),
            linha(3, 40 to "Costas"),
            cabecalho(3),
            linha(3, 40 to "Remada alta articulada com", 200 to "3", 240 to "8-12", 290 to "120 s", 340 to "Cotovelos abertos;"),
            linha(3, 40 to "apoio", 340 to "não puxe com a lombar."),
            linha(3, 40 to "Rosca Scott máquina", 200 to "2", 240 to "10-15", 290 to "SS", 340 to "Braço apoiado."),
            linha(3, 40 to "Tríceps barra na polia", 200 to "2", 240 to "10-15", 290 to "75 s após par", 340 to "Após a rosca."),
        )

        val ficha = LeitorFichaPdf.ler(linhas)

        assertEquals("Ciclo 04", ficha.nome)
        assertEquals(listOf("A", "B"), ficha.treinos.map { it.nome })
        assertEquals(listOf("Pernas", "Costas"), ficha.treinos.map { it.titulo })

        val (hack, leg) = ficha.treinos[0].itens
        assertEquals(ItemImportado("Hack squat", 3, "8-12", 120, "Pés firmes."), hack)
        assertEquals("Leg press unilateral", leg.nome)
        assertEquals("10-12/lado", leg.repsAlvo)
        assertEquals(120, leg.descansoS)
        assertEquals("Sem girar a pelve.", leg.observacao)
        assertEquals(2, ficha.treinos[0].itens.size)

        val (remada, rosca, triceps) = ficha.treinos[1].itens
        assertEquals("Remada alta articulada com apoio", remada.nome)
        assertEquals("Cotovelos abertos; não puxe com a lombar.", remada.observacao)
        assertTrue(rosca.superserie)
        assertEquals(0, rosca.descansoS)
        assertTrue(rosca.observacao!!.startsWith("Supersérie com o próximo exercício."))
        assertEquals(75, triceps.descansoS)
    }

    @Test
    fun `sem marca de ficha usa A, B, C e ignora texto que so cita as colunas`() {
        val linhas = listOf(
            linha(1, 40 to "Faça o exercício com as séries e reps indicadas, sem pressa nenhuma hoje, ok"),
            cabecalho(1),
            linha(1, 40 to "Supino", 200 to "3", 240 to "10", 290 to "90 s"),
            cabecalho(2),
            linha(2, 40 to "Puxada", 200 to "3", 240 to "10", 290 to "90 s"),
            linha(2, 40 to "RODAPÉ DO DOCUMENTO", 200 to "13"),
        )

        val ficha = LeitorFichaPdf.ler(linhas)

        assertNull(ficha.nome)
        assertEquals(listOf("A", "B"), ficha.treinos.map { it.nome })
        assertEquals(listOf("Supino"), ficha.treinos[0].itens.map { it.nome })
        // Linha sem reps (rodape com numero de pagina) nao vira exercicio.
        assertEquals(listOf("Puxada"), ficha.treinos[1].itens.map { it.nome })
    }

    @Test
    fun `pdf sem tabela nao gera treinos`() {
        val ficha = LeitorFichaPdf.ler(listOf(linha(1, 40 to "Apenas um texto qualquer")))
        assertTrue(ficha.treinos.isEmpty())
    }
}
