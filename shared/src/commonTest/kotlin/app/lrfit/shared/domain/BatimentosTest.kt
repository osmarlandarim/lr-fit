package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BatimentosTest {

    @Test
    fun resumoIgnoraLeiturasImpossiveis() {
        val amostras = listOf(AmostraFc(1, 100), AmostraFc(2, 141), AmostraFc(3, 10), AmostraFc(4, 260))
        assertEquals(Batimentos.Resumo(121, 141), Batimentos.resumo(amostras))
        assertNull(Batimentos.resumo(listOf(AmostraFc(1, 0))))
        assertNull(Batimentos.resumo(emptyList()))
    }

    @Test
    fun caloriasPelaFormulaDeKeytel() {
        val hora = 3_600_000L
        // Mulher, 35 anos, 60 kg, FC media 120: (-20,4022 + 53,664 - 7,578 + 2,59) / 4,184 = 6,758 kcal/min
        assertEquals(405, Batimentos.calorias(hora, 120, 60.0, 35, Sexo.FEMININO))
        // Homem, 40 anos, 80 kg, FC media 130: (-55,0969 + 82,017 + 15,904 + 8,068) / 4,184 = 12,16 kcal/min
        assertEquals(730, Batimentos.calorias(hora, 130, 80.0, 40, Sexo.MASCULINO))
        // Outro: media das duas formulas.
        val outro = Batimentos.calorias(hora, 120, 60.0, 35, Sexo.OUTRO)!!
        val homem = Batimentos.calorias(hora, 120, 60.0, 35, Sexo.MASCULINO)!!
        assertEquals((405 + homem) / 2.0, outro.toDouble(), 1.0)
    }

    @Test
    fun caloriasPrecisamDeTodosOsDados() {
        assertNull(Batimentos.calorias(3_600_000, null, 60.0, 35, Sexo.FEMININO))
        assertNull(Batimentos.calorias(3_600_000, 120, null, 35, Sexo.FEMININO))
        assertNull(Batimentos.calorias(3_600_000, 120, 60.0, null, Sexo.FEMININO))
        assertNull(Batimentos.calorias(3_600_000, 120, 60.0, 35, null))
        assertNull(Batimentos.calorias(0, 120, 60.0, 35, Sexo.FEMININO))
    }
}
