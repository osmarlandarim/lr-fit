package app.lrfit.shared.domain

import app.lrfit.shared.domain.Circuito.TipoFase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CircuitoTest {

    @Test
    fun `tabata alterna esforco e descanso e roda a lista de exercicios`() {
        val config = Circuito.padrao(FormatoCircuito.TABATA, 3)
        val fases = Circuito.fases(config, 3)
        // Preparo + 8 esforcos + 7 descansos (sem descanso no fim).
        assertEquals(16, fases.size)
        assertEquals(TipoFase.PREPARO, fases[0].tipo)
        assertEquals(listOf(0, 1, 2, 0, 1, 2, 0, 1), fases.filter { it.tipo == TipoFase.TRABALHO }.map { it.exercicio })
        // O descanso mostra o proximo exercicio.
        assertEquals(1, fases[2].exercicio)
        assertEquals(TipoFase.TRABALHO, fases.last().tipo)
        assertEquals(10 + 8 * 20 + 7 * 10, Circuito.duracaoTotalS(fases))
        assertEquals("8 rodadas de 20s / 10s · 3 min 50s", Circuito.resumo(config, 3))
        assertEquals(20, Circuito.segundosDoEsforco(config))
    }

    @Test
    fun `emom e um intervalo por exercicio sem descanso separado`() {
        val config = Circuito.padrao(FormatoCircuito.EMOM, 4)
        assertEquals(12, config.rodadas)
        val fases = Circuito.fases(config.copy(rodadas = 5), 2)
        assertEquals(listOf(0, 1, 0, 1, 0), fases.drop(1).map { it.exercicio })
        assertTrue(fases.drop(1).all { it.tipo == TipoFase.TRABALHO && it.duracaoS == 60 })
        assertEquals("5 intervalos de 1 min · 5 min", Circuito.resumo(config.copy(rodadas = 5), 2))
        assertNull(Circuito.segundosDoEsforco(config))
        // Poucos exercicios: pelo menos 5 minutos.
        assertEquals(5, Circuito.padrao(FormatoCircuito.EMOM, 1).rodadas)
    }

    @Test
    fun `amrap e um bloco so de tempo`() {
        val config = Circuito.padrao(FormatoCircuito.AMRAP, 5)
        val fases = Circuito.fases(config, 5)
        assertEquals(2, fases.size)
        assertNull(fases[1].exercicio)
        assertEquals(720, fases[1].duracaoS)
        assertEquals("AMRAP de 12 min", Circuito.resumo(config, 5))
    }

    @Test
    fun `posicao arredonda para cima e termina no fim`() {
        val fases = Circuito.fases(ConfigCircuito(FormatoCircuito.TABATA, 20, 10, 2), 1)
        assertEquals(Circuito.Posicao(0, 10, false), Circuito.posicao(fases, 0))
        assertEquals(Circuito.Posicao(0, 1, false), Circuito.posicao(fases, 9_001))
        assertEquals(Circuito.Posicao(1, 20, false), Circuito.posicao(fases, 10_000))
        assertEquals(Circuito.Posicao(2, 10, false), Circuito.posicao(fases, 30_000))
        val fim = Circuito.posicao(fases, 60_000)
        assertTrue(fim.terminou)
        assertFalse(Circuito.posicao(fases, 59_999).terminou)
    }

    @Test
    fun `esforcos concluidos so contam os terminados`() {
        val fases = Circuito.fases(ConfigCircuito(FormatoCircuito.TABATA, 20, 10, 3), 2)
        assertEquals(emptyList(), Circuito.esforcosConcluidos(fases, 29_999))
        assertEquals(listOf(1), Circuito.esforcosConcluidos(fases, 30_000))
        assertEquals(listOf(1, 3), Circuito.esforcosConcluidos(fases, 60_000))
        assertEquals(listOf(1, 3, 5), Circuito.esforcosConcluidos(fases, 999_000))
    }

    @Test
    fun `ajustes respeitam os limites`() {
        assertEquals(5, Circuito.TRABALHO_TABATA.ajustar(5, -1))
        assertEquals(25, Circuito.TRABALHO_TABATA.ajustar(20, 1))
        assertEquals(300, Circuito.INTERVALO_EMOM.ajustar(300, 1))
        assertEquals("1 min 30s", Circuito.tempo(90))
    }
}
