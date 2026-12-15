package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CorpoTest {

    @Test
    fun `imc e classe`() {
        val imc = Corpo.imc(70.0, 175.0)!!
        assertEquals(22.86, kotlin.math.round(imc * 100) / 100)
        assertEquals(Corpo.ClasseImc.NORMAL, Corpo.classeImc(imc))
        assertEquals(Corpo.ClasseImc.SOBREPESO, Corpo.classeImc(27.0))
        assertNull(Corpo.imc(70.0, null))
    }

    @Test
    fun `idade conta o aniversario`() {
        assertEquals(30, Corpo.idade("1996-12-15", "2026-12-15"))
        assertEquals(29, Corpo.idade("1996-12-16", "2026-12-15"))
        assertNull(Corpo.idade("15/12/1996", "2026-12-15"))
    }

    private val medidas = listOf(
        Medida("1", "2026-10-01", pesoKg = 82.0, cinturaCm = 90.0),
        Medida("2", "2026-11-01", pesoKg = 81.0),
        Medida("3", "2026-12-10", pesoKg = 79.5, cinturaCm = 86.0),
    )

    @Test
    fun `atual e variacao`() {
        assertEquals("2026-12-10" to 79.5, Corpo.atual(medidas, CampoMedida.PESO))
        assertEquals(-1.5, Corpo.variacao(medidas, CampoMedida.PESO, "2026-11-15"))
        assertEquals(-4.0, Corpo.variacao(medidas, CampoMedida.CINTURA, "2026-11-15"))
        assertNull(Corpo.variacao(medidas, CampoMedida.PESO, "2026-09-01"))
        assertEquals(listOf(81.0, 79.5), Corpo.serie(medidas, CampoMedida.PESO, "2026-10-15").map { it.second })
    }

    @Test
    fun `validacoes`() {
        val hoje = "2026-12-15"
        assertNull(Corpo.validar(Perfil(alturaCm = 175.0, nascimento = "1990-01-01"), hoje))
        assertNotNull(Corpo.validar(Perfil(alturaCm = 30.0), hoje))
        assertNotNull(Corpo.validar(Perfil(nascimento = "2027-01-01"), hoje))
        assertNotNull(Corpo.validar(Perfil(metaTreinosSemana = 20), hoje))
        assertNull(Corpo.validar(Perfil(objetivos = listOf(Objetivo.HIPERTROFIA, Objetivo.EMAGRECIMENTO)), hoje))
        assertNotNull(Corpo.validar(Perfil(objetivos = listOf(Objetivo.HIPERTROFIA, Objetivo.HIPERTROFIA)), hoje))
        assertNull(Corpo.validar(Medida("x", hoje, pesoKg = 80.0), hoje))
        assertNotNull(Corpo.validar(Medida("x", hoje), hoje))
        assertNotNull(Corpo.validar(Medida("x", hoje, pesoKg = 10.0), hoje))
        assertNotNull(Corpo.validar(Medida("x", "2026-12-16", pesoKg = 80.0), hoje))
    }
}
