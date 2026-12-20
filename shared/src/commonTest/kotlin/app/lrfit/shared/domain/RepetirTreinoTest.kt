package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepetirTreinoTest {

    private fun serie(ex: String, n: Int, t: Long, previsto: String? = null) =
        Serie(ex, n, 20.0, 10, t, exercicioPrevistoId = previsto)

    @Test
    fun mesmaOrdemEMesmoNumeroDeSeries() {
        val sessao = Sessao(
            id = "s", inicioMillis = 0,
            series = listOf(
                serie("remada", 1, 300), serie("puxada", 1, 100), serie("puxada", 2, 200),
                serie("remada", 2, 400), serie("rosca", 1, 500),
            ),
        )
        val itens = RepetirTreino.itens(sessao, emptyList())
        assertEquals(listOf("puxada", "remada", "rosca"), itens.map { it.exercicioId })
        assertEquals(listOf(2, 2, 1), itens.map { it.series })
    }

    @Test
    fun usaOAlvoDaFichaQuandoOExercicioEstavaNela() {
        val ficha = listOf(ItemTreino("puxada", series = 4, repsAlvo = "8-10", descansoS = 90, nomeExibicao = "Pulley frente"))
        val sessao = Sessao(id = "s", inicioMillis = 0, series = listOf(serie("puxada", 1, 1), serie("puxada", 2, 2), serie("puxada", 3, 3)))
        val item = RepetirTreino.itens(sessao, ficha).single()
        assertEquals(3, item.series)
        assertEquals("8-10", item.repsAlvo)
        assertEquals(90, item.descansoS)
        assertEquals("Pulley frente", item.nomeExibicao)
    }

    @Test
    fun exercicioTrocadoRepeteOQueFoiFeitoSemONomeDaFicha() {
        val ficha = listOf(ItemTreino("puxada", repsAlvo = "12", nomeExibicao = "Pulley frente"))
        val sessao = Sessao(id = "s", inicioMillis = 0, series = listOf(serie("barra", 1, 1, previsto = "puxada")))
        val item = RepetirTreino.itens(sessao, ficha).single()
        assertEquals("barra", item.exercicioId)
        assertEquals("12", item.repsAlvo)
        assertNull(item.nomeExibicao)
    }

    @Test
    fun treinoSemSeriesNaoTemExercicios() {
        assertTrue(RepetirTreino.itens(Sessao(id = "s", inicioMillis = 0), emptyList()).isEmpty())
    }
}
