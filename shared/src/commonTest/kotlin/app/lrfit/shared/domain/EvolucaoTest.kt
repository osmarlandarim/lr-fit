package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EvolucaoTest {

    private val dia = 86_400_000L
    private val semana = 7 * dia

    /** Semana comecando em multiplos de 7 dias desde a epoca (suficiente para os testes). */
    private val inicioDaSemana: (Long) -> Long = { it - it.mod(semana) }

    private fun serie(ex: String, peso: Double, reps: Int, recorde: Boolean = false, em: Long = 0) =
        Serie(exercicioId = ex, numero = 1, pesoKg = peso, reps = reps, feitaEmMillis = em, recorde = recorde)

    private val historico = listOf(
        Sessao("s3", 20 * dia, 20 * dia + 3_600_000, "b", series = listOf(serie("supino", 30.0, 8, recorde = true, em = 20 * dia))),
        Sessao("s2", 10 * dia, 10 * dia + 1_800_000, "a", series = listOf(serie("supino", 25.0, 10), serie("supino", 25.0, 12), serie("remada", 40.0, 10))),
        Sessao("s1", 1 * dia, null, "a", series = listOf(serie("supino", 20.0, 12))),
    )

    @Test
    fun `pontos ficam em ordem de data com a metrica escolhida`() {
        val carga = Evolucao.pontos(historico, "supino", Evolucao.Metrica.CARGA)
        assertEquals(listOf("s1", "s2", "s3"), carga.map { it.sessaoId })
        assertEquals(listOf(20.0, 25.0, 30.0), carga.map { it.valor })

        val volume = Evolucao.pontos(historico, "supino", Evolucao.Metrica.VOLUME)
        assertEquals(550.0, volume[1].valor)

        val umRm = Evolucao.pontos(historico, "supino", Evolucao.Metrica.UM_RM)
        assertEquals(25.0 * (1 + 12 / 30.0), umRm[1].valor)
    }

    @Test
    fun `periodo corta as sessoes antigas`() {
        assertEquals(listOf("s2", "s3"), Evolucao.pontos(historico, "supino", Evolucao.Metrica.CARGA, desdeMillis = 5 * dia).map { it.sessaoId })
        assertEquals(emptyList(), Evolucao.pontos(historico, "agachamento", Evolucao.Metrica.CARGA))
    }

    @Test
    fun `recordes guardam a primeira sessao em que a marca foi atingida`() {
        val r = Evolucao.recordes(historico, "supino")!!
        assertEquals(30.0, r.maiorCarga.valor)
        assertEquals("s3", r.maiorCarga.sessaoId)
        assertEquals(300.0, r.maiorVolumeSerie.valor)
        assertEquals("s2", r.maiorVolumeSerie.sessaoId)
        assertNull(Evolucao.recordes(historico, "agachamento"))
    }

    @Test
    fun `exercicios feitos do mais recente para o mais antigo`() {
        val feitos = Evolucao.exerciciosFeitos(historico)
        assertEquals(listOf("supino", "remada"), feitos.map { it.exercicioId })
        assertEquals(3, feitos[0].sessoes)
    }

    @Test
    fun `resumo do periodo soma treinos series volume e duracao`() {
        val r = Evolucao.resumo(historico, 5 * dia, 30 * dia)
        assertEquals(2, r.treinos)
        assertEquals(4, r.series)
        assertEquals(240.0 + 550.0 + 400.0, r.volumeKg)
        assertEquals(1, r.recordes)
        assertEquals(5_400_000, r.duracaoMillis)
        assertNull(Evolucao.variacaoPct(10.0, 0.0))
        assertEquals(50.0, Evolucao.variacaoPct(15.0, 10.0))
    }

    @Test
    fun `volume semanal inclui semanas vazias`() {
        val v = Evolucao.volumeSemanal(historico, agoraMillis = 22 * dia, semanas = 4, inicioDaSemana = inicioDaSemana)
        assertEquals(4, v.size)
        assertEquals(listOf(0L, 7 * dia, 14 * dia, 21 * dia), v.map { it.inicioSemanaMillis })
        assertEquals(listOf(240.0, 950.0, 240.0, 0.0), v.map { it.volumeKg })
    }

    @Test
    fun `volume semanal por musculo`() {
        val musculo: (String) -> String? = { if (it == "remada") "costas" else "peitoral" }
        val v = Evolucao.volumeSemanal(historico, 22 * dia, 4, inicioDaSemana, musculo, "costas")
        assertEquals(listOf(0.0, 400.0, 0.0, 0.0), v.map { it.volumeKg })
    }

    @Test
    fun `semanas seguidas nao quebra pela semana atual ainda sem treino`() {
        // Treinos nas semanas 0, 1 e 2; hoje esta na semana 3 sem treino.
        assertEquals(3, Evolucao.semanasSeguidas(historico, 22 * dia, inicioDaSemana))
        // Na semana 4 a semana 3 ja terminou vazia.
        assertEquals(0, Evolucao.semanasSeguidas(historico, 29 * dia, inicioDaSemana))
        assertEquals(0, Evolucao.semanasSeguidas(historico, 22 * dia, inicioDaSemana, minimo = 2))
    }

    @Test
    fun `agrupa por dia e conta por treino`() {
        val porDia = Evolucao.porDia(historico) { it / dia }
        assertEquals(setOf(1L, 10L, 20L), porDia.keys)
        assertEquals(mapOf<String?, Int>("a" to 2, "b" to 1), Evolucao.frequenciaPorTreino(historico))
    }

    @Test
    fun fcMediaDoPeriodoSoComTreinosQueTemBatimentos() {
        val sessoes = listOf(
            Sessao("a", 1 * dia, fcMedia = 120),
            Sessao("b", 2 * dia, fcMedia = 131),
            Sessao("c", 3 * dia),
        )
        val r = Evolucao.resumo(sessoes, 0, 10 * dia)
        assertEquals(126, r.fcMedia)
        assertEquals(2, r.treinosComFc)
        assertNull(Evolucao.resumo(listOf(Sessao("c", 3 * dia)), 0, 10 * dia).fcMedia)
    }

    @Test
    fun metaContaAsSemanasJaComecadasDoPeriodo() {
        assertEquals(3, Evolucao.metaNoPeriodo(3, 0, 0))
        assertEquals(3, Evolucao.metaNoPeriodo(3, 0, 6 * dia + 1))
        assertEquals(6, Evolucao.metaNoPeriodo(3, 0, 9 * dia))
        assertEquals(15, Evolucao.metaNoPeriodo(3, 0, 30 * dia))
    }

    @Test
    fun musculosComVolumeDoMaisTreinadoParaOMenos() {
        val musculo = mapOf("supino" to "peito", "remada" to "costas")
        // Supino: 240 + 550 + 240 = 1030; remada: 400.
        assertEquals(listOf("peito", "costas"), Evolucao.musculosComVolume(historico, 0) { musculo[it] })
        assertEquals(listOf("peito"), Evolucao.musculosComVolume(historico, 15 * dia) { musculo[it] })
    }
}
