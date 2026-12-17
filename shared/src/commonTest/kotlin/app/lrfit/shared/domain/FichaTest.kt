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

    @Test
    fun exercicioTrocadoEntraNaMesmaPosicaoDaFicha() {
        val nova = ficha.comTroca("a", "supino", ItemTreino("supino-halteres", series = 4, repsAlvo = "8-10"))!!
        assertEquals(listOf("supino-halteres", "crucifixo"), nova.treinos[0].itens.map { it.exercicioId })
        assertEquals(4, nova.treinos[0].itens[0].series)
        assertEquals(ficha.treinos[1], nova.treinos[1])
    }

    @Test
    fun naoTrocaNaFichaSemOAntigoOuSeONovoJaEstaNoTreino() {
        assertNull(ficha.comTroca("a", "agachamento", ItemTreino("leg-press")))
        assertNull(ficha.comTroca("a", "supino", ItemTreino("crucifixo")))
        assertNull(ficha.comTroca("x", "supino", ItemTreino("leg-press")))
    }

    @Test
    fun trocaMantemAPrescricaoSoQuandoAnotaDoMesmoJeito() {
        val antigo = ItemTreino("supino", series = 4, repsAlvo = "8-10", cargaAlvoKg = 30.0, descansoS = 90, observacao = "Pegada aberta", nomeExibicao = "Supino reto")
        assertEquals(
            ItemTreino("supino-halteres", series = 4, repsAlvo = "8-10", descansoS = 90),
            antigo.trocadoPor("supino-halteres", mesmaMedida = true, seDiferente = ItemTreino("x")),
        )
        // Prancha (tempo) no lugar: prescricao padrao dela, com o descanso do antigo.
        assertEquals(
            ItemTreino("prancha", series = 3, repsAlvo = null, descansoS = 90),
            antigo.trocadoPor("prancha", mesmaMedida = false, seDiferente = ItemTreino("prancha", repsAlvo = null)),
        )
    }
}
