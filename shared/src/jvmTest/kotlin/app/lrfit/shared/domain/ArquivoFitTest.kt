package app.lrfit.shared.domain

import com.garmin.fit.BufferEncoder
import com.garmin.fit.DateTime
import com.garmin.fit.Fit
import com.garmin.fit.FileIdMesg
import com.garmin.fit.Manufacturer
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.Sport
import com.garmin.fit.SportMesg
import com.garmin.fit.SubSport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Arquivos .FIT gerados pelo kit oficial da Garmin (o mesmo formato do iGPSPORT e dos relogios). */
class ArquivoFitTest {

    /** 24/12/2026 07:00 UTC em segundos do FIT (desde 31/12/1989). */
    private val inicioFit = 1_798_095_600L - 631_065_600L
    private val inicioMillis = 1_798_095_600_000L

    private fun arquivo(
        sport: Sport = Sport.CYCLING,
        subSport: SubSport = SubSport.ROAD,
        comSessao: Boolean = true,
        registros: Int = 10,
    ): ByteArray {
        val enc = BufferEncoder(Fit.ProtocolVersion.V2_0)
        enc.write(FileIdMesg().apply {
            setType(com.garmin.fit.File.ACTIVITY)
            setManufacturer(Manufacturer.DEVELOPMENT)
            setProduct(0)
            setSerialNumber(1L)
            setTimeCreated(DateTime(inicioFit))
        })
        enc.write(SportMesg().apply { setSport(sport); setSubSport(subSport) })
        for (k in 0 until registros) {
            enc.write(RecordMesg().apply {
                setTimestamp(DateTime(inicioFit + k * 60))
                setDistance(k * 400f)
                setHeartRate((120 + k).toShort())
                setPositionLat(-300_000_000 + k)
                setPositionLong(-600_000_000 + k)
            })
        }
        if (comSessao) {
            enc.write(SessionMesg().apply {
                setTimestamp(DateTime(inicioFit + 4320))
                setStartTime(DateTime(inicioFit))
                setSport(sport)
                setSubSport(subSport)
                setTotalElapsedTime(4320f)
                setTotalTimerTime(4000f)
                setTotalDistance(28_437f)
                setAvgHeartRate(142.toShort())
                setMaxHeartRate(176.toShort())
                setTotalAscent(310)
                setTotalCalories(850)
            })
        }
        return enc.close()
    }

    @Test
    fun `le o resumo de um pedal`() {
        val r = ArquivoFit.ler(arquivo()).single()
        assertEquals(inicioMillis, r.inicioMillis)
        assertEquals(4320, r.duracaoTotalS)
        assertEquals(4000, r.tempoMovimentoS)
        assertEquals(28_437.0, r.distanciaM)
        assertEquals(2, r.esporte)
        assertEquals(142, r.fcMedia)
        assertEquals(176, r.fcMax)
        assertEquals(310, r.subidaM)
        assertEquals(850, r.calorias)
    }

    @Test
    fun `sem resumo monta pelos registros`() {
        val r = ArquivoFit.ler(arquivo(sport = Sport.RUNNING, subSport = SubSport.STREET, comSessao = false)).single()
        assertEquals(inicioMillis, r.inicioMillis)
        assertEquals(9 * 60, r.duracaoTotalS)
        assertEquals(3600.0, r.distanciaM)
        assertEquals(1, r.esporte)
        assertEquals(124, r.fcMedia)
        assertEquals(129, r.fcMax)
        assertNull(r.tempoMovimentoS)
    }

    @Test
    fun `arquivo que nao e FIT e recusado`() {
        assertFailsWith<ArquivoFit.ArquivoInvalido> { ArquivoFit.ler("<gpx></gpx>".encodeToByteArray()) }
        assertFailsWith<ArquivoFit.ArquivoInvalido> { ArquivoFit.ler(arquivo(comSessao = false, registros = 0)) }
    }

    private val catalogo = listOf(
        Exercicio("c", AtividadeExterna.CICLISMO, "cardio"),
        Exercicio("bike", AtividadeExterna.BICICLETA_ERGOMETRICA, "cardio"),
        Exercicio("outra", AtividadeExterna.OUTRA, "cardio"),
    ).associateBy { it.id }

    @Test
    fun `pedal vira treino de cardio com tempo em movimento, distancia e FC`() {
        val r = AtividadeExterna.sessao(ArquivoFit.ler(arquivo()).single(), "u1", catalogo)
        assertIs<AtividadeExterna.Resultado.Pronta>(r)
        val s = r.sessao
        assertEquals(AtividadeExterna.CICLISMO, r.nome)
        assertEquals(inicioMillis, s.inicioMillis)
        assertEquals(inicioMillis + 4_320_000, s.fimMillis)
        val serie = s.series.single()
        assertEquals("c", serie.exercicioId)
        assertEquals(4000, serie.duracaoS)
        assertEquals(28.44, serie.distanciaKm)
        assertEquals(0.0, serie.pesoKg)
        assertEquals(142, s.fcMedia)
        assertEquals(AtividadeExterna.FONTE_FC, s.fonteFc)
        assertEquals(25.6, AtividadeExterna.velocidadeKmH(serie.distanciaKm, serie.duracaoS))
    }

    @Test
    fun `mesmo arquivo gera os mesmos ids, outro usuario gera outros`() {
        val resumo = ArquivoFit.ler(arquivo()).single()
        val a = AtividadeExterna.sessao(resumo, "u1", catalogo) as AtividadeExterna.Resultado.Pronta
        val b = AtividadeExterna.sessao(resumo, "u1", catalogo) as AtividadeExterna.Resultado.Pronta
        val c = AtividadeExterna.sessao(resumo, "u2", catalogo) as AtividadeExterna.Resultado.Pronta
        assertEquals(a.sessao.id, b.sessao.id)
        assertEquals(a.sessao.series.single().id, b.sessao.series.single().id)
        assertNotEquals(a.sessao.id, c.sessao.id)
        assertEquals(36, a.sessao.id.length)
        assertEquals('4', a.sessao.id[14])
    }

    @Test
    fun `esportes do arquivo viram exercicios do catalogo`() {
        assertEquals(AtividadeExterna.BICICLETA_ERGOMETRICA, AtividadeExterna.nomeExercicio(2, 6))
        assertEquals(AtividadeExterna.CORRIDA, AtividadeExterna.nomeExercicio(1, 2))
        assertEquals(AtividadeExterna.ESTEIRA_CORRIDA, AtividadeExterna.nomeExercicio(1, 1))
        assertEquals(AtividadeExterna.CAMINHADA, AtividadeExterna.nomeExercicio(11, 0))
        assertEquals(AtividadeExterna.TRILHA, AtividadeExterna.nomeExercicio(17, 0))
        assertEquals(AtividadeExterna.OUTRA, AtividadeExterna.nomeExercicio(4, 0))
        // Esporte sem exercicio no catalogo cai em "Atividade ao ar livre".
        val corrida = AtividadeExterna.sessao(ArquivoFit.ler(arquivo(Sport.RUNNING, SubSport.STREET)).single(), "u1", catalogo)
        assertEquals(AtividadeExterna.OUTRA, (corrida as AtividadeExterna.Resultado.Pronta).nome)
    }

    @Test
    fun `atividade curta demais e recusada`() {
        val r = ArquivoFit.Resumo(inicioMillis, 30, null, 100.0, 2, 0, null, null, null, null)
        assertIs<AtividadeExterna.Resultado.Recusada>(AtividadeExterna.sessao(r, "u1", catalogo))
    }
}
