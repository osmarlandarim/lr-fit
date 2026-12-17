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

    @Test
    fun `le fichas em cartoes, ignora o resumo repetido e usa o dia da semana`() {
        val linhas = listOf(
            linha(1, 20 to "ANA / FORÇA", 358 to "FICHA 1/2"),
            linha(1, 20 to "Segunda-feira"),
            linha(1, 20 to "Quadríceps · Costas · Panturrilhas"),
            linha(1, 202 to "Agachamento livre"),
            linha(1, 202 to "3 × 8–12 reps"),
            linha(1, 202 to "Remada curvada com"),
            linha(1, 202 to "barra"),
            linha(1, 202 to "4 × 6–10 reps"),
            linha(1, 20 to "Na sessão"),
            linha(1, 20 to "Aqueça bem antes."),
            linha(2, 20 to "Quarta opcional"),
            linha(2, 20 to "Ombros · Abdômen / 20–30 min"),
            linha(2, 202 to "Elevação lateral"),
            linha(2, 202 to "2 × 15–20 reps"),
            // Resumo da semana com os mesmos treinos (nomes um pouco diferentes).
            linha(3, 20 to "Primeira metade da semana"),
            linha(3, 26 to "Segunda-feira"),
            linha(3, 26 to "Quadríceps, costas e panturrilhas"),
            linha(3, 26 to "Agachamento livre", 347 to "3 × 8–12"),
            linha(3, 26 to "Remada curvada", 347 to "4 × 6–10"),
            linha(3, 20 to "Exemplo no supino de 3 × 8–12: mantenha a carga."),
        )

        val ficha = LeitorFichaPdf.ler(linhas)

        assertEquals(listOf("A", "B"), ficha.treinos.map { it.nome })
        assertEquals(listOf("Quadríceps, costas e panturrilhas", "Ombros e abdômen"), ficha.treinos.map { it.titulo })
        assertEquals(listOf(setOf(1), emptySet()), ficha.treinos.map { it.diasSemana })
        val (agachamento, remada) = ficha.treinos[0].itens
        assertEquals(ItemImportado("Agachamento livre", 3, "8-12", null, null), agachamento)
        assertEquals("Remada curvada com barra", remada.nome)
        assertEquals(4, remada.series)
        assertEquals("6-10", remada.repsAlvo)
        assertEquals(1, ficha.treinos[1].itens.size)
    }

    @Test
    fun `le fichas em lista com letra, dia, descanso e nome quebrado`() {
        val linhas = listOf(
            linha(1, 72 to "Treino A | Segunda-feira"),
            linha(1, 72 to "Peitoral | Aproximadamente 45 minutos"),
            linha(1, 127 to "Exercício", 264 to "Séries ×", 344 to "Descans"),
            linha(1, 257 to "repetições", 364 to "o"),
            linha(1, 77 to "Supino reto", 237 to "3 × 8–10", 343 to "90 s"),
            linha(1, 72 to "Treino B | Terça-feira"),
            linha(1, 72 to "Costas | Aproximadamente 50 minutos"),
            linha(1, 77 to "Remada sentada na", 231 to "3 × 8–12", 336 to "2 min"),
            linha(1, 77 to "Máquina"),
            // O treino continua na outra pagina.
            linha(2, 77 to "Avanço com halteres", 231 to "2 × 8–10 por perna", 336 to "75 s"),
            linha(2, 72 to "Execução: sem impulso."),
            linha(3, 72 to "Dia Modalidade Duração"),
            linha(3, 72 to "Quarta Bicicleta leve 30 min"),
        )

        val ficha = LeitorFichaPdf.ler(linhas)

        assertEquals(listOf("A", "B"), ficha.treinos.map { it.nome })
        assertEquals(listOf("Peitoral", "Costas"), ficha.treinos.map { it.titulo })
        assertEquals(listOf(setOf(1), setOf(2)), ficha.treinos.map { it.diasSemana })
        assertEquals(ItemImportado("Supino reto", 3, "8-10", 90, null), ficha.treinos[0].itens.single())
        val (remada, avanco) = ficha.treinos[1].itens
        assertEquals("Remada sentada na Máquina", remada.nome)
        assertEquals(120, remada.descansoS)
        assertEquals("8-10/perna", avanco.repsAlvo)
        assertEquals(75, avanco.descansoS)
        assertEquals(2, ficha.treinos[1].itens.size)
    }
}
