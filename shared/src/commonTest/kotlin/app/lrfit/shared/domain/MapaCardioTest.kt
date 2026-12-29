package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapaCardioTest {

    private val pedal = Exercicio("pedal", AtividadeExterna.CICLISMO, Cardio.MUSCULO, modalidade = Modalidade.CARDIO)
    private val corrida = Exercicio("corrida", AtividadeExterna.CORRIDA, Cardio.MUSCULO, modalidade = Modalidade.CARDIO)
    private val outra = Exercicio("outra", AtividadeExterna.OUTRA, Cardio.MUSCULO, modalidade = Modalidade.CARDIO)
    private val meuPedal = Exercicio("meu", AtividadeExterna.CICLISMO, Cardio.MUSCULO, proprio = true)
    private val agachamento = Exercicio("agacha", "Agachamento", "quadriceps", listOf("gluteos"))
    private val catalogo = listOf(pedal, corrida, outra, meuPedal, agachamento).associateBy { it.id }

    private fun cardio(id: String, minutos: Int, km: Double? = null) =
        Serie(id, 1, 0.0, 0, 0L, duracaoS = minutos * 60, distanciaKm = km)

    private fun sessao(id: String, inicio: Long, vararg series: Serie, fc: Int? = null) =
        Sessao(id, inicio, inicio + 3_600_000, series = series.toList(), fcMedia = fc)

    @Test
    fun `pedal usa principalmente o quadriceps`() {
        val cargas = MapaCardio.calcular(listOf(cardio("pedal", 60)), catalogo)
        val q = cargas.first()
        assertEquals("quadriceps", q.musculoId)
        assertEquals(60.0, q.minutos)
        assertEquals(MapaCardio.NIVEIS, q.nivel)
        assertTrue(q.atividades.single().principal)
        val gluteo = cargas.single { it.musculoId == "gluteos" }
        assertEquals(30.0, gluteo.minutos)
        assertEquals(2, gluteo.nivel)
        assertEquals(setOf("quadriceps", "gluteos", "posteriores", "panturrilhas"), cargas.map { it.musculoId }.toSet())
    }

    @Test
    fun `academia, atividade sem musculos e exercicio proprio ficam de fora`() {
        val series = listOf(
            Serie("agacha", 1, 100.0, 10, 0L),
            cardio("outra", 30),
            cardio("meu", 30),
        )
        assertTrue(MapaCardio.calcular(series, catalogo).isEmpty())
    }

    @Test
    fun `soma pedal e corrida no mesmo musculo`() {
        val cargas = MapaCardio.calcular(listOf(cardio("pedal", 40), cardio("corrida", 20)), catalogo)
        val q = cargas.single { it.musculoId == "quadriceps" }
        assertEquals(60.0, q.minutos)
        assertEquals(listOf("pedal", "corrida"), q.atividades.map { it.exercicioId })
        // Panturrilha: 20 da corrida (principal) + 20 do pedal (metade de 40).
        assertEquals(40.0, cargas.single { it.musculoId == "panturrilhas" }.minutos)
    }

    @Test
    fun `resumo por atividade com distancia, velocidade e fc so dos treinos de cardio`() {
        val sessoes = listOf(
            sessao("a", 1_000, cardio("pedal", 60, 25.0), fc = 130),
            sessao("b", 2_000, cardio("pedal", 120, 50.0), fc = 140),
            sessao("c", 3_000, Serie("agacha", 1, 100.0, 10, 0L), cardio("corrida", 30), fc = 150),
            sessao("fora", 99_000, cardio("pedal", 60, 30.0)),
        )
        val r = MapaCardio.porAtividade(sessoes, 0, 10_000, catalogo)
        assertEquals(listOf("pedal", "corrida"), r.map { it.exercicioId })
        val p = r.first()
        assertEquals(2, p.vezes)
        assertEquals(180 * 60, p.segundos)
        assertEquals(75.0, p.km)
        assertEquals(25.0, p.velocidadeKmH)
        assertEquals(135, p.fcMedia)
        val c = r.last()
        assertNull(c.km)
        assertNull(c.velocidadeKmH)
        assertNull(c.fcMedia) // treino misto: a FC e da academia toda
    }

    @Test
    fun `tempo por semana inclui semanas sem cardio`() {
        val semana = 7 * 24 * 3600 * 1000L
        val inicioDaSemana = { t: Long -> t - t % semana }
        val agora = 3 * semana + 10
        val sessoes = listOf(
            sessao("a", semana + 5, cardio("pedal", 60, 20.0)),
            sessao("b", 3 * semana + 1, cardio("corrida", 30, 5.0), Serie("agacha", 1, 100.0, 10, 0L)),
            sessao("c", 3 * semana + 2, Serie("agacha", 1, 100.0, 10, 0L)),
        )
        val s = MapaCardio.semanal(sessoes, agora, 3, inicioDaSemana, catalogo)
        assertEquals(listOf(semana, 2 * semana, 3 * semana), s.map { it.inicioSemanaMillis })
        assertEquals(listOf(3600, 0, 1800), s.map { it.segundos })
        assertEquals(listOf(20.0, 0.0, 5.0), s.map { it.km })
        assertEquals(listOf(1, 0, 1), s.map { it.atividades })
    }
}
