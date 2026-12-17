package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FichaTest {
    private val ficha = Ficha(
        id = "f",
        nome = "Ciclo",
        treinos = listOf(
            Treino(id = "a", nome = "A", itens = listOf(ItemTreino("supino"), ItemTreino("crucifixo"))),
            Treino(id = "b", nome = "B", itens = listOf(ItemTreino("agachamento"))),
        ),
    )

    @Test
    fun exercicioIncluidoEntraNoFimDoTreinoComAPrescricao() {
        val item = ItemTreino("esteira", series = 1, repsAlvo = null, descansoS = 0)
        val nova = ficha.comExercicio("a", item)!!
        assertEquals(listOf("supino", "crucifixo", "esteira"), nova.treinos[0].itens.map { it.exercicioId })
        assertEquals(item, nova.treinos[0].itens.last())
        // Os outros treinos e os ids ficam como estavam.
        assertEquals(ficha.treinos[1], nova.treinos[1])
        assertEquals(listOf("a", "b"), nova.treinos.map { it.id })
    }

    @Test
    fun naoIncluiNaFichaSeOTreinoNaoExisteOuJaTemOExercicio() {
        assertNull(ficha.comExercicio("x", ItemTreino("esteira")))
        assertNull(ficha.comExercicio("a", ItemTreino("supino")))
    }
}
