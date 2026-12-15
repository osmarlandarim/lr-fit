package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SugestaoTest {

    private fun ex(id: String, musculo: String, padrao: String?, vararg sec: String, arquivado: Boolean = false) =
        Exercicio(id, id, musculo, sec.toList(), Equipamento.OUTRO, padraoMovimento = padrao, arquivado = arquivado)

    private val catalogo = listOf(
        ex("puxada", "dorsais", "puxar_vertical", "biceps"),
        ex("remada", "dorsais", "puxar_horizontal", "biceps"),
        ex("pulldown", "dorsais", "extensao_ombro"),
        ex("serrote", "dorsais", "puxar_horizontal"),
        ex("encolhimento", "trapezio", "elevacao_escapula"),
        ex("rosca", "biceps", "flexao_cotovelo"),
        ex("martelo", "biceps", "flexao_cotovelo"),
        ex("scott", "biceps", "flexao_cotovelo"),
        ex("punho", "antebracos", "flexao_punho"),
        ex("velho", "biceps", "flexao_cotovelo", arquivado = true),
        ex("supino", "peitoral", "empurrar_horizontal"),
    )
    private val costasEBiceps = listOf("dorsais", "trapezio", "biceps", "antebracos")

    private fun ids(itens: List<ItemTreino>) = itens.map { it.exercicioId }

    @Test
    fun `um por musculo e depois completa a quantidade, compostos primeiro`() {
        val itens = Sugestao.montar(costasEBiceps, catalogo, ficha = null, historico = emptyList(), quantidade = 6)

        assertEquals(6, itens.size)
        // Rodada 1: puxada, encolhimento, martelo, punho; rodada 2: remada, rosca (trapezio e antebraco acabaram).
        assertEquals(listOf("puxada", "remada", "encolhimento", "martelo", "rosca", "punho"), ids(itens))
        assertTrue("velho" !in ids(itens))
        assertTrue("supino" !in ids(itens))
    }

    @Test
    fun `prioriza a ficha e depois o que ja foi feito`() {
        val ficha = Ficha(nome = "F", treinos = listOf(Treino(nome = "A", itens = listOf(ItemTreino("scott", series = 4, repsAlvo = "8")))))
        val historico = listOf(
            Sessao("s1", inicioMillis = 100, series = listOf(Serie("serrote", 1, 20.0, 12, 100), Serie("serrote", 2, 20.0, 10, 100))),
        )
        val itens = Sugestao.montar(listOf("dorsais", "biceps"), catalogo, ficha, historico, quantidade = 2)

        assertEquals(listOf("serrote", "scott"), ids(itens))
        // Da ficha: copia a prescricao. Do historico: series e maior repeticao da ultima vez.
        assertEquals(ItemTreino("scott", series = 4, repsAlvo = "8"), itens[1])
        assertEquals(ItemTreino("serrote", series = 2, repsAlvo = "12"), itens[0])
    }

    @Test
    fun `sem historico usa 3 x 10-12 e para quando faltam exercicios`() {
        val itens = Sugestao.montar(listOf("trapezio"), catalogo, null, emptyList(), quantidade = 6)
        assertEquals(listOf(ItemTreino("encolhimento", series = 3, repsAlvo = "10-12")), itens)
    }

    @Test
    fun `composto pelo padrao de movimento ou, sem padrao, por ter dois secundarios`() {
        assertTrue(Sugestao.composto(ex("a", "dorsais", "puxar_vertical")))
        assertTrue(!Sugestao.composto(ex("b", "biceps", "flexao_cotovelo", "antebracos", "deltoides")))
        assertTrue(Sugestao.composto(ex("c", "dorsais", null, "biceps", "trapezio")))
    }
}
