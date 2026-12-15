package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CaloriasTest {

    @Test
    fun `MET vezes peso vezes horas`() {
        assertEquals(210, Calorias.estimar(60 * 60_000L, 60.0))
        assertEquals(158, Calorias.estimar(45 * 60_000L, 60.0))
        assertNull(Calorias.estimar(60 * 60_000L, null))
        assertNull(Calorias.estimar(0, 60.0))
        // Duracao limitada a 5 horas (treino esquecido aberto).
        assertEquals(Calorias.estimar(5 * 3_600_000L, 60.0), Calorias.estimar(9 * 3_600_000L, 60.0))
    }

    @Test
    fun `usa o peso da ultima medida ate o dia do treino`() {
        val medidas = listOf(
            Medida("1", "2026-11-01", pesoKg = 62.0),
            Medida("2", "2026-12-01", pesoKg = 60.0),
            Medida("3", "2026-12-10", gorduraPct = 25.0),
        )
        assertEquals(60.0, Calorias.pesoEm(medidas, "2026-12-15"))
        assertEquals(62.0, Calorias.pesoEm(medidas, "2026-11-20"))
        assertEquals(62.0, Calorias.pesoEm(medidas, "2026-10-01"))
        assertNull(Calorias.pesoEm(emptyList(), "2026-12-15"))
    }
}
