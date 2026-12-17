package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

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

    @Test
    fun `comparacao do primeiro com o ultimo registro de cada medida`() {
        val medidas = listOf(
            Medida("2", "2026-12-01", bracoCm = 33.5, antebracoCm = 28.0),
            Medida("1", "2026-10-01", bracoCm = 32.0, pescocoCm = 37.0),
            Medida("3", "2026-11-01", pesoKg = 80.0),
        )
        assertEquals(("2026-10-01" to 32.0) to ("2026-12-01" to 33.5), Corpo.comparacao(medidas, CampoMedida.BRACO))
        assertEquals(("2026-12-01" to 28.0) to ("2026-12-01" to 28.0), Corpo.comparacao(medidas, CampoMedida.ANTEBRACO))
        assertNull(Corpo.comparacao(medidas, CampoMedida.OMBROS))
        assertEquals("2026-12-01", Corpo.ultimaData(medidas))
        assertNull(Corpo.ultimaData(listOf(Medida("x", "2026-12-20"))))
    }

    @Test
    fun `lembrete de medidas vence depois das semanas escolhidas e pode ser adiado`() {
        val hoje = 1000L
        assertNull(LembreteMedidas.vencimento(990, 0, hoje))
        assertFalse(LembreteMedidas.devido(900, 0, hoje, null))
        assertEquals(1018L, LembreteMedidas.vencimento(990, 4, hoje))
        assertFalse(LembreteMedidas.devido(990, 4, hoje, null))
        assertTrue(LembreteMedidas.devido(972, 4, hoje, null))
        // Sem nenhum registro, vence hoje.
        assertTrue(LembreteMedidas.devido(null, 2, hoje, null))
        // "Depois" esconde ate o dia escolhido.
        assertFalse(LembreteMedidas.devido(972, 4, hoje, adiadoAte = 1002))
        assertTrue(LembreteMedidas.devido(972, 4, hoje, adiadoAte = 999))
    }

    @Test
    fun `comparacao entre duas datas junta medidas e fotos`() {
        val ms = listOf(
            Medida("a", "2026-10-01", pesoKg = 82.0, cinturaCm = 90.0),
            Medida("b", "2026-12-01", pesoKg = 80.5),
            Medida("c", "2026-12-01", bracoCm = 36.0),
            Medida("vazia", "2026-12-10"),
        )
        val fotos = listOf(
            FotoProgresso("f1", "2026-09-15", AnguloFoto.FRENTE, "u/1.jpg"),
            FotoProgresso("f2", "2026-12-01", AnguloFoto.LADO, "u/2.jpg"),
        )
        val datas = Comparacao.datas(ms, fotos)
        assertEquals(listOf("2026-12-01", "2026-10-01", "2026-09-15"), datas)
        assertEquals("2026-09-15" to "2026-12-01", Comparacao.padrao(datas))
        assertNull(Comparacao.padrao(listOf("2026-12-01")))

        val linhas = Comparacao.linhas(ms, "2026-10-01", "2026-12-01")
        assertEquals(listOf(CampoMedida.PESO, CampoMedida.BRACO, CampoMedida.CINTURA), linhas.map { it.campo })
        assertEquals(-1.5, linhas[0].diferenca)
        assertNull(linhas[1].diferenca)
        assertEquals(90.0, linhas[2].antes)
        assertEquals("f2", Comparacao.foto(fotos, "2026-12-01", AnguloFoto.LADO)?.id)
        assertNull(Comparacao.foto(fotos, "2026-12-01", AnguloFoto.FRENTE))
    }

    @Test
    fun `medidas dos dois lados`() {
        assertEquals(CampoMedida.BRACO_ESQ, CampoMedida.BRACO.esquerdo)
        assertTrue(CampoMedida.COXA_ESQ.ladoEsquerdo)
        assertFalse(CampoMedida.CINTURA.ladoEsquerdo)
        assertEquals("Braço dir.", CampoMedida.BRACO.rotulo(doisLados = true))
        assertEquals("Cintura", CampoMedida.CINTURA.rotulo(doisLados = true))
        assertEquals("Braço", CampoMedida.BRACO.rotulo(doisLados = false))
        val ms = listOf(Medida("1", "2026-12-01", bracoCm = 33.0), Medida("2", "2026-12-15", bracoCm = 33.5, bracoEsqCm = 33.0))
        assertFalse(CampoMedida.usaDoisLados(ms.take(1)))
        assertTrue(CampoMedida.usaDoisLados(ms))
        val l = Comparacao.linhas(ms, "2026-12-01", "2026-12-15").map { it.campo }
        assertEquals(listOf(CampoMedida.BRACO, CampoMedida.BRACO_ESQ), l)
        assertEquals(33.0, CampoMedida.PANTURRILHA_ESQ.com(Medida("x", "2026-12-01"), 33.0).panturrilhaEsqCm)
    }
}
