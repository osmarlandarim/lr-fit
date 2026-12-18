package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuplementosTest {
    private fun dia(texto: String) = CicloTreino.diaDe(texto)!!

    private val creatina = Suplemento("c", "Creatina", dose = 5.0, unidade = "g", inicio = "2026-12-01")

    @Test
    fun diaDaSemanaComecaNaSegunda() {
        assertEquals(4, Suplementos.diaDaSemana(0)) // 1970-01-01, quinta
        assertEquals(5, Suplementos.diaDaSemana(dia("2026-12-18"))) // sexta
        assertEquals(1, Suplementos.diaDaSemana(dia("2026-12-14"))) // segunda
        assertEquals(7, Suplementos.diaDaSemana(dia("2026-12-20"))) // domingo
        assertEquals(3, Suplementos.diaDaSemana(-1)) // 1969-12-31, quarta
    }

    @Test
    fun previstoRespeitaPeriodoEFrequencia() {
        assertFalse(Suplementos.previsto(creatina, dia("2026-11-30"), false))
        assertTrue(Suplementos.previsto(creatina, dia("2026-12-01"), false))
        val arquivada = creatina.copy(arquivadoEm = "2026-12-10")
        assertTrue(Suplementos.previsto(arquivada, dia("2026-12-09"), false))
        assertFalse(Suplementos.previsto(arquivada, dia("2026-12-10"), false))

        val pre = creatina.copy(frequencia = FrequenciaSuplemento.TREINO)
        assertFalse(Suplementos.previsto(pre, dia("2026-12-05"), false))
        assertTrue(Suplementos.previsto(pre, dia("2026-12-05"), true))

        val segQuaSex = creatina.copy(frequencia = FrequenciaSuplemento.DIAS, diasSemana = setOf(1, 3, 5))
        assertTrue(Suplementos.previsto(segQuaSex, dia("2026-12-18"), false)) // sexta
        assertFalse(Suplementos.previsto(segQuaSex, dia("2026-12-19"), true)) // sabado
    }

    @Test
    fun adesaoContaSoOsDiasPrevistos() {
        val tomados = listOf("2026-12-01", "2026-12-02", "2026-12-04", "2026-11-20").map { SuplementoTomado("c", it) } +
            SuplementoTomado("outro", "2026-12-03")
        val a = Suplementos.adesao(creatina, dia("2026-11-28"), dia("2026-12-05"), tomados, emptySet())
        // Previsto de 01 a 05 (5 dias); tomado em 3 deles.
        assertEquals(5, a.previstos)
        assertEquals(3, a.cumpridos)
        assertEquals(60, a.percentual)

        val pre = creatina.copy(frequencia = FrequenciaSuplemento.TREINO)
        val treinos = setOf(dia("2026-12-02"), dia("2026-12-03"))
        val b = Suplementos.adesao(pre, dia("2026-12-01"), dia("2026-12-05"), tomados, treinos)
        assertEquals(2, b.previstos)
        assertEquals(1, b.cumpridos)

        assertNull(Suplementos.adesao(pre, dia("2026-12-01"), dia("2026-12-05"), tomados, emptySet()).percentual)
    }

    @Test
    fun estoqueDescontaDosesDesdeQueOPoteFoiAberto() {
        val pote = creatina.copy(quantidadePote = 50.0, poteAbertoEm = "2026-12-03")
        val tomados = listOf("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05").map { SuplementoTomado("c", it) }
        val e = Suplementos.estoque(pote, tomados, 3.0)!!
        assertEquals(35.0, e.restante)
        assertEquals(7, e.diasRestantes)
        assertTrue(e.acabando)

        val cheio = Suplementos.estoque(pote.copy(quantidadePote = 300.0), tomados, 3.0)!!
        assertEquals(57, cheio.diasRestantes)
        assertFalse(cheio.acabando)

        // So em dia de treino, 3 treinos por semana: 5 g x 3/7 por dia.
        val pre = pote.copy(frequencia = FrequenciaSuplemento.TREINO)
        assertEquals(16, Suplementos.estoque(pre, tomados, 3.0)!!.diasRestantes)
        assertNull(Suplementos.estoque(pre, tomados, 0.0)!!.diasRestantes)

        assertNull(Suplementos.estoque(creatina, tomados, 3.0))
        assertEquals(0.0, Suplementos.estoque(pote.copy(quantidadePote = 10.0), tomados, 3.0)!!.restante)
    }

    @Test
    fun textos() {
        assertEquals("5 g", Suplementos.textoDose(5.0, "g"))
        assertEquals("2,5 g", Suplementos.textoDose(2.5, "g"))
        assertEquals("1 cápsula", Suplementos.textoDose(1.0, "cápsula"))
        assertEquals("2 cápsulas", Suplementos.textoDose(2.0, "cápsula"))
        assertEquals("", Suplementos.textoDose(null, "g"))
        val dias = creatina.copy(frequencia = FrequenciaSuplemento.DIAS, diasSemana = setOf(5, 1, 3))
        assertEquals("Seg, Qua e Sex", Suplementos.textoFrequencia(dias))
        assertEquals("Todo dia", Suplementos.textoFrequencia(creatina))
    }
}
