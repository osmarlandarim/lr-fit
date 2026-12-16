package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CorrecaoSeriesTest {

    private val dia = 86_400_000L
    private val ontem = Sessao(
        id = "ontem",
        inicioMillis = 10 * dia,
        fimMillis = 10 * dia + 3_600_000L,
        series = listOf(Serie("supino", 1, 40.0, 10, 10 * dia + 1, id = "o1")),
    )
    private val hoje = Sessao(
        id = "hoje",
        inicioMillis = 11 * dia,
        fimMillis = 11 * dia + 3_600_000L,
        series = listOf(
            Serie("supino", 1, 40.0, 10, 11 * dia + 1_000, id = "a"),
            Serie("remada", 1, 30.0, 12, 11 * dia + 2_000, id = "b"),
            Serie("supino", 2, 40.0, 8, 11 * dia + 3_000, id = "c"),
        ),
    )

    @Test
    fun `valida carga e repeticoes`() {
        assertNull(CorrecaoSeries.validar(0.0, 12))
        assertNull(CorrecaoSeries.validar(42.5, 10))
        assertNotNull(CorrecaoSeries.validar(null, 10))
        assertNotNull(CorrecaoSeries.validar(1001.0, 10))
        assertNotNull(CorrecaoSeries.validar(40.0, 0))
        assertNotNull(CorrecaoSeries.validar(40.0, null))
        assertNotNull(CorrecaoSeries.validar(40.0, 201))
    }

    @Test
    fun `serie incluida entra depois da ultima do exercicio`() {
        assertEquals(11 * dia + 4_000, CorrecaoSeries.horarioNova(hoje.series, "supino", hoje.inicioMillis))
        assertEquals(11 * dia + 3_000, CorrecaoSeries.horarioNova(hoje.series, "remada", hoje.inicioMillis))
        // Exercicio novo no treino: depois da ultima serie
        assertEquals(11 * dia + 4_000, CorrecaoSeries.horarioNova(hoje.series, "agachamento", hoje.inicioMillis))
        assertEquals(11 * dia + 1_000, CorrecaoSeries.horarioNova(emptyList(), "supino", 11 * dia))
    }

    @Test
    fun `renumera por exercicio e recalcula recorde contra treinos anteriores`() {
        // Apagou a serie "a" e corrigiu "c" para 45 kg: vira a serie 1 e bate recorde de carga.
        val corrigidas = listOf(hoje.series[1], hoje.series[2].copy(pesoKg = 45.0))
        val prontas = CorrecaoSeries.preparar(hoje, corrigidas, listOf(hoje, ontem))
        val supino = prontas.single { it.exercicioId == "supino" }
        assertEquals(1, supino.numero)
        assertTrue(supino.recorde)
        // Remada nunca feita antes: sem recorde.
        assertFalse(prontas.single { it.exercicioId == "remada" }.recorde)
    }

    @Test
    fun `treinos depois deste nao contam para o recorde`() {
        val amanha = Sessao("amanha", 12 * dia, series = listOf(Serie("supino", 1, 100.0, 10, 12 * dia + 1, id = "x")))
        val prontas = CorrecaoSeries.preparar(hoje, listOf(hoje.series[0].copy(pesoKg = 50.0)), listOf(amanha, hoje, ontem))
        assertTrue(prontas.single().recorde)
    }

    @Test
    fun `separa series novas, alteradas e removidas`() {
        val corrigidas = listOf(
            hoje.series[0],
            hoje.series[2].copy(reps = 10),
            Serie("remada", 2, 30.0, 12, 11 * dia + 2_500, id = "nova"),
        )
        val m = CorrecaoSeries.mudancas(hoje.series, corrigidas)
        assertEquals(listOf("nova"), m.novas.map { it.id })
        assertEquals(listOf("c"), m.alteradas.map { it.id })
        assertEquals(listOf("b"), m.removidas)
        assertTrue(CorrecaoSeries.mudancas(hoje.series, hoje.series).vazia)
    }
}
