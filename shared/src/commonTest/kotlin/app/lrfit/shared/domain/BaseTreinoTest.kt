package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BaseTreinoTest {

    private fun serie(ex: String, n: Int, peso: Double) = Serie(ex, n, peso, 10, feitaEmMillis = n.toLong())

    private val historico = listOf(
        Sessao("b-recente", 40, 50, "b", series = listOf(serie("supino", 1, 30.0))),
        Sessao("a-recente", 30, 35, "a", series = listOf(serie("rosca", 1, 12.0), serie("rosca", 2, 14.0))),
        Sessao("aberta", 25, null, "a", series = listOf(serie("rosca", 1, 99.0))),
        Sessao("so-tempo", 20, 25, "a"),
        Sessao("a-antiga", 10, 15, "a", series = listOf(serie("rosca", 1, 10.0), serie("triceps", 1, 20.0))),
        Sessao("c", 5, 8, "c", series = listOf(serie("agachamento", 1, 40.0))),
    )

    @Test
    fun `mesmo treino primeiro e so sessoes finalizadas com exercicio em comum`() {
        val opcoes = BaseTreino.opcoes(historico, "a", listOf("rosca", "triceps", "supino"))
        assertEquals(listOf("a-recente", "a-antiga", "b-recente"), opcoes.map { it.sessao.id })
        assertEquals(2, opcoes[1].exerciciosEmComum)
    }

    @Test
    fun `series da sessao base alimentam o preenchimento`() {
        val base = BaseTreino.doExercicio(historico[4], "rosca")
        assertEquals(10.0 to 10, Execucao.preenchimento(base, 1, "8-10", null))
        // Serie que nao existia na base repete a ultima dela
        assertEquals(10.0 to 10, Execucao.preenchimento(base, 3, "8-10", null))
        assertNull(BaseTreino.doExercicio(historico[4], "supino"))
    }
}
