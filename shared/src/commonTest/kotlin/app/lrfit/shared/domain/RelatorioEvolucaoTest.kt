package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelatorioEvolucaoTest {

    private val dia = 24 * 60 * 60 * 1000L
    private val catalogo = mapOf(
        "agacho" to Exercicio("agacho", "Agachamento", "quadriceps"),
        "prancha" to Exercicio("prancha", "Prancha", "abdomen", medida = TipoMedida.TEMPO),
        "esteira" to Exercicio("esteira", "Esteira", Cardio.MUSCULO),
    )

    private fun sessao(id: String, diaN: Int, treinoId: String?, vararg series: Serie) =
        Sessao(id, inicioMillis = diaN * dia, fimMillis = diaN * dia + 3_600_000, treinoId = treinoId, series = series.toList())

    private val historico = listOf(
        sessao("antes", 0, "A", Serie("agacho", 1, 100.0, 10, 0)),
        sessao("s1", 10, "A", Serie("agacho", 1, 60.0, 10, 10 * dia), Serie("prancha", 1, 0.0, 0, 10 * dia, duracaoS = 30)),
        sessao("s2", 12, "B", Serie("esteira", 1, 0.0, 0, 12 * dia, duracaoS = 1200)),
        sessao("s3", 17, "A", Serie("agacho", 1, 70.0, 8, 17 * dia, recorde = true), Serie("prancha", 1, 0.0, 0, 17 * dia, duracaoS = 45)),
        sessao("depois", 40, "A", Serie("agacho", 1, 90.0, 10, 40 * dia)),
    )

    @Test
    fun `relatorio do periodo so conta os treinos de dentro`() {
        val r = RelatorioEvolucao.montar(
            historico = historico,
            catalogo = catalogo,
            nomeSessao = { "Treino ${it.treinoId}" },
            medidas = listOf(
                Medida("m0", "1970-01-01", pesoKg = 99.0),
                Medida("m1", "1970-01-11", pesoKg = 82.0, bracoCm = 33.0),
                Medida("m2", "1970-01-20", pesoKg = 80.0, bracoCm = 34.0),
            ),
            fotos = listOf(FotoProgresso("f", "1970-01-15", AnguloFoto.FRENTE, "x")),
            inicio = "1970-01-08",
            fim = "1970-01-21",
            inicioMillis = 7 * dia,
            fimMillis = 21 * dia,
        )
        assertEquals(3, r.resumo.treinos)
        assertEquals(1.5, r.porSemana)
        assertEquals(listOf("Treino A" to 2, "Treino B" to 1), r.frequencia)
        assertEquals("1970-01-11" to "1970-01-20", r.datasMedidas)
        assertEquals(-2.0, r.medidas.first { it.campo == CampoMedida.PESO }.diferenca)
        assertEquals("1970-01-15" to "1970-01-15", r.datasFotos)

        val agacho = r.exercicios.first { it.exercicioId == "agacho" }
        assertEquals(2, agacho.treinos)
        assertEquals(60.0, agacho.inicio)
        assertEquals(70.0, agacho.fim)
        assertEquals(10.0, agacho.diferenca)
        val prancha = r.exercicios.first { it.exercicioId == "prancha" }
        assertEquals(45.0, prancha.melhor)
        val esteira = r.exercicios.first { it.exercicioId == "esteira" }
        assertNull(esteira.inicio)
        assertEquals(20.0, esteira.melhor)
        assertEquals(1, r.recordes.size)
    }

    @Test
    fun `periodo sem nada fica vazio`() {
        val r = RelatorioEvolucao.montar(historico, catalogo, { "" }, emptyList(), emptyList(), "1971-01-01", "1971-01-31", 400 * dia, 430 * dia)
        assertTrue(r.vazio)
        assertNull(r.datasMedidas)
    }
}
