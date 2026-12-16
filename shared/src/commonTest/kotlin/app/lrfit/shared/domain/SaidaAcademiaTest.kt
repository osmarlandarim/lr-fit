package app.lrfit.shared.domain

import app.lrfit.shared.domain.SaidaAcademia.Estado
import app.lrfit.shared.domain.SaidaAcademia.Ponto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaidaAcademiaTest {

    // ~0,001 grau de latitude = ~111 m
    private val academia = Ponto(-23.5500, -46.6300, 20.0)
    private fun aoNorte(metros: Double, precisao: Double = 20.0) =
        Ponto(academia.latitude + metros / 111_195.0, academia.longitude, precisao)

    private fun registrar(vararg leituras: Ponto): Estado =
        leituras.fold(Estado()) { e, p -> SaidaAcademia.registrar(e, p) }

    @Test
    fun `distancia em metros`() {
        assertEquals(500.0, SaidaAcademia.distanciaM(academia, aoNorte(500.0)), 1.0)
    }

    @Test
    fun `primeira leitura boa vira a origem`() {
        assertNull(registrar(aoNorte(0.0, precisao = 300.0)).origem)
        assertEquals(academia, registrar(academia).origem)
    }

    @Test
    fun `pergunta so depois de duas leituras seguidas fora do raio`() {
        assertFalse(registrar(academia, aoNorte(400.0)).avisou)
        assertTrue(registrar(academia, aoNorte(400.0), aoNorte(450.0)).avisou)
    }

    @Test
    fun `leitura dentro do raio zera a contagem`() {
        assertFalse(registrar(academia, aoNorte(400.0), aoNorte(30.0), aoNorte(400.0)).avisou)
    }

    @Test
    fun `andar pela academia ou leitura imprecisa nao dispara`() {
        // 120 m da origem: dentro do raio
        assertFalse(registrar(academia, aoNorte(120.0), aoNorte(120.0)).avisou)
        // 250 m, mas com precisao de 80 m: 250 - 20 - 80 = 150, nao passa do raio
        assertFalse(registrar(academia, aoNorte(250.0, 80.0), aoNorte(250.0, 80.0)).avisou)
        // Precisao pior que 100 m e ignorada
        assertFalse(registrar(academia, aoNorte(2_000.0, 500.0), aoNorte(2_000.0, 500.0)).avisou)
    }

    @Test
    fun `depois de perguntar nao muda mais`() {
        val avisou = registrar(academia, aoNorte(400.0), aoNorte(400.0))
        assertEquals(avisou, SaidaAcademia.registrar(avisou, academia))
    }
}
