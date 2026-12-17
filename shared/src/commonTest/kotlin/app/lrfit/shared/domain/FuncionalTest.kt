package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuncionalTest {

    private val prancha = Exercicio("prancha", "Prancha", "abdomen", medida = TipoMedida.TEMPO, modalidade = Modalidade.FUNCIONAL)
    private val burpee = Exercicio("burpee", "Burpee", "quadriceps", medida = TipoMedida.REPS, modalidade = Modalidade.FUNCIONAL)
    private val esteira = Exercicio("esteira", "Esteira", Cardio.MUSCULO, medida = TipoMedida.TEMPO_DISTANCIA, modalidade = Modalidade.CARDIO)
    private val supino = Exercicio("supino", "Supino", "peitoral")

    private fun serie(id: String, numero: Int, kg: Double = 0.0, reps: Int = 0, duracaoS: Int? = null, km: Double? = null) =
        Serie(id, numero, kg, reps, feitaEmMillis = numero * 1000L, duracaoS = duracaoS, distanciaKm = km)

    @Test
    fun medidaSegueOCadastroECardioESempreTempoEDistancia() {
        assertEquals(TipoMedida.TEMPO, Funcional.medida(prancha))
        assertEquals(TipoMedida.REPS, Funcional.medida(burpee))
        assertEquals(TipoMedida.CARGA_REPS, Funcional.medida(supino))
        assertEquals(TipoMedida.CARGA_REPS, Funcional.medida(null))
        // Cadastro antigo de cardio (so o musculo) continua sendo cardio.
        assertEquals(TipoMedida.TEMPO_DISTANCIA, Funcional.medida(Exercicio("bike", "Bike", Cardio.MUSCULO)))
        assertTrue(prancha.funcional)
        assertFalse(prancha.cardio)
        assertTrue(Cardio.eh(esteira))
        assertFalse(Cardio.eh(prancha))
    }

    @Test
    fun tempoDaFichaSoQuandoEscritoComoTempo() {
        assertEquals(30, Funcional.segundosDoAlvo("30s"))
        assertEquals(45, Funcional.segundosDoAlvo("45 seg"))
        assertEquals(60, Funcional.segundosDoAlvo("1 min"))
        assertNull(Funcional.segundosDoAlvo("10-12"))
        assertNull(Funcional.segundosDoAlvo("12 reps"))
        assertNull(Funcional.segundosDoAlvo(null))
    }

    @Test
    fun segundosIniciaisVemDaUltimaVezDaFichaOuDoPadrao() {
        val ultima = UltimaCarga.Resultado(
            sessaoId = "s1",
            dataMillis = 0,
            series = listOf(serie("prancha", 1, duracaoS = 40), serie("prancha", 2, duracaoS = 35)),
        )
        assertEquals(35, Funcional.segundosIniciais(ultima, 2, "30s"))
        assertEquals(35, Funcional.segundosIniciais(ultima, 3, null))
        assertEquals(30, Funcional.segundosIniciais(null, 1, "30s"))
        assertEquals(Funcional.SEGUNDOS_PADRAO, Funcional.segundosIniciais(null, 1, "10-12"))
    }

    @Test
    fun seriesGravamSemCarga() {
        val base = serie("x", 1, kg = 20.0, reps = 10, duracaoS = 99, km = 1.0)
        val tempo = Funcional.serieTempo(base, 45)
        assertEquals(0.0, tempo.pesoKg)
        assertEquals(0, tempo.reps)
        assertEquals(45, tempo.duracaoS)
        assertNull(tempo.distanciaKm)

        val reps = Funcional.serieReps(base, 15)
        assertEquals(0.0, reps.pesoKg)
        assertEquals(15, reps.reps)
        assertNull(reps.duracaoS)
        assertNull(reps.distanciaKm)
    }

    @Test
    fun validacaoEAjuste() {
        assertNotNull(Funcional.validarSegundos(null))
        assertNotNull(Funcional.validarSegundos(0))
        assertNotNull(Funcional.validarSegundos(Funcional.SEGUNDOS_MAXIMO + 1))
        assertNull(Funcional.validarSegundos(45))
        assertNotNull(Funcional.validarReps(0))
        assertNull(Funcional.validarReps(15))
        assertEquals(50, Funcional.ajustarSegundos(45, 1))
        assertEquals(0, Funcional.ajustarSegundos(3, -1))
    }

    @Test
    fun tempoDeFuncionalNaoContaComoCardio() {
        val catalogo = listOf(prancha, esteira).associateBy { it.id }
        val series = listOf(serie("prancha", 1, duracaoS = 60), serie("esteira", 1, duracaoS = 1200))
        assertEquals(1_200_000L, Cardio.tempoMillis(series, catalogo))
    }

    @Test
    fun evolucaoMostraAMelhorSerieDeCadaTreino() {
        val historico = listOf(
            Sessao("s2", 2000, series = listOf(serie("prancha", 1, duracaoS = 50), serie("prancha", 2, duracaoS = 40))),
            Sessao("s1", 1000, series = listOf(serie("prancha", 1, duracaoS = 30), serie("burpee", 1, reps = 12))),
        )
        val tempo = Evolucao.melhorSerieSemCarga(historico, "prancha", TipoMedida.TEMPO)
        assertEquals(listOf(30.0, 50.0), tempo.map { it.valor })
        val reps = Evolucao.melhorSerieSemCarga(historico, "burpee", TipoMedida.REPS)
        assertEquals(listOf(12.0), reps.map { it.valor })
    }

    @Test
    fun serieSemCargaNaoViraRecorde() {
        val historico = listOf(Sessao("s1", 0, series = listOf(serie("burpee", 1, reps = 10))))
        assertTrue(Execucao.recordes(serie("burpee", 1, reps = 20), historico, emptyList()).isEmpty())
    }
}
