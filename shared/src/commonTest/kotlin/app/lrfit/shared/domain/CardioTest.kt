package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardioTest {

    private val esteira = Exercicio("esteira", "Esteira (caminhada)", Cardio.MUSCULO)
    private val supino = Exercicio("supino", "Supino", "peitoral")
    private val catalogo = mapOf(esteira.id to esteira, supino.id to supino)

    private fun cardio(minutos: Int, km: Double? = null, n: Int = 1) =
        Cardio.serie(Serie("esteira", n, 0.0, 0, 1_000L * n), minutos, km)

    @Test
    fun `exercicio de cardio pelo musculo`() {
        assertTrue(esteira.cardio)
        assertFalse(supino.cardio)
    }

    @Test
    fun `serie de cardio guarda tempo e distancia sem carga`() {
        val s = cardio(25, 3.456)
        assertEquals(1500, s.duracaoS)
        assertEquals(3.46, s.distanciaKm)
        assertEquals(0.0, s.volumeKg)
        assertNull(cardio(25, 0.0).distanciaKm)
    }

    @Test
    fun `preenche com a ultima vez ou o padrao`() {
        assertEquals(Cardio.MINUTOS_PADRAO to null, Cardio.preenchimento(null, 1))
        val ultima = UltimaCarga.Resultado("s", 0, listOf(cardio(30, 4.0)))
        assertEquals(30 to 4.0, Cardio.preenchimento(ultima, 1))
        // Serie 2 sem par na ultima vez: repete a ultima
        assertEquals(30 to 4.0, Cardio.preenchimento(ultima, 2))
    }

    @Test
    fun `valida tempo e distancia`() {
        assertNull(Cardio.validar(20, null))
        assertNull(Cardio.validar(20, 2.5))
        assertNotNull(Cardio.validar(null, null))
        assertNotNull(Cardio.validar(0, null))
        assertNotNull(Cardio.validar(301, null))
        assertNotNull(Cardio.validar(20, 500.0))
    }

    @Test
    fun `cardio entra no resumo e fica fora do mapa muscular`() {
        val series = listOf(Serie("supino", 1, 40.0, 10, 1), cardio(20, n = 1))
        val resumo = Execucao.resumo(series, 0, 3_600_000, catalogo)
        assertEquals(20 * 60_000L, resumo.cardioMillis)
        assertEquals(400.0, resumo.volumeKg)
        assertEquals(listOf("peitoral"), resumo.musculos.map { it.musculoId })
    }

    @Test
    fun `cardio nao bate recorde de carga`() {
        val anterior = Sessao("a", 0, series = listOf(cardio(20)))
        assertTrue(Execucao.recordes(cardio(40), listOf(anterior), emptyList()).isEmpty())
    }

    @Test
    fun `tempo de cardio gasta mais calorias`() {
        // 60 kg: 1 h de musculacao = 210 kcal; com 30 min de cardio = 105 + 210 = 315
        assertEquals(210, Calorias.estimar(3_600_000, 60.0))
        assertEquals(315, Calorias.estimar(3_600_000, 60.0, cardioMillis = 1_800_000))
        // Cardio maior que o treino conta so ate a duracao do treino
        assertEquals(420, Calorias.estimar(3_600_000, 60.0, cardioMillis = 9_000_000))
    }

    @Test
    fun `distancia anda de 0,1 em 0,1 km`() {
        assertEquals(2.6, Cardio.ajustarDistancia(2.5, 1))
        assertEquals(0.0, Cardio.ajustarDistancia(0.0, -1))
    }
}
