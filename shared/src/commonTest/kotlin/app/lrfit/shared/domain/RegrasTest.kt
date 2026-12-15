package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DIA = 86_400_000L

private val puxada = Exercicio("puxada", "Puxada alta", "dorsais", listOf("biceps", "deltoide_posterior"), Equipamento.MAQUINA)
private val rosca = Exercicio("rosca", "Rosca direta", "biceps", listOf("antebracos"), Equipamento.BARRA)
private val catalogo = listOf(puxada, rosca).associateBy { it.id }

private fun serie(ex: String, n: Int, kg: Double, reps: Int, dia: Long = 0) =
    Serie(exercicioId = ex, numero = n, pesoKg = kg, reps = reps, feitaEmMillis = dia * DIA)

class UltimaCargaTest {

    private val historico = listOf(
        Sessao("s1", 1 * DIA, series = listOf(serie("puxada", 1, 40.0, 10, 1), serie("puxada", 2, 40.0, 8, 1))),
        Sessao("s2", 3 * DIA, series = listOf(serie("rosca", 1, 20.0, 12, 3))),
        Sessao("s3", 5 * DIA, series = listOf(serie("puxada", 2, 45.0, 8, 5), serie("puxada", 1, 45.0, 10, 5))),
    )

    @Test
    fun `retorna a sessao mais recente com o exercicio e series em ordem`() {
        val r = UltimaCarga.buscar(historico, "puxada")!!
        assertEquals("s3", r.sessaoId)
        assertEquals(listOf(1, 2), r.series.map { it.numero })
    }

    @Test
    fun `ignora sessoes a partir da data de corte`() {
        val r = UltimaCarga.buscar(historico, "puxada", antesDeMillis = 5 * DIA)!!
        assertEquals("s1", r.sessaoId)
    }

    @Test
    fun `sem historico do exercicio retorna nulo`() {
        assertNull(UltimaCarga.buscar(historico, "agachamento"))
    }

    @Test
    fun `sugestao repete a serie de mesmo numero ou a ultima`() {
        val r = UltimaCarga.buscar(historico, "puxada")
        assertEquals(45.0 to 8, UltimaCarga.sugestao(r, 2))
        assertEquals(45.0 to 8, UltimaCarga.sugestao(r, 4))
        assertNull(UltimaCarga.sugestao(null, 1))
    }
}

class RecordesTest {

    @Test
    fun `1RM de Epley`() {
        assertEquals(100.0, Recordes.umRmEpley(100.0, 1))
        assertEquals(133.33, Recordes.umRmEpley(100.0, 10), 0.01)
        assertEquals(0.0, Recordes.umRmEpley(100.0, 0))
    }

    @Test
    fun `detecta recorde de carga volume e 1RM`() {
        val historico = listOf(Sessao("s1", 0, series = listOf(serie("puxada", 1, 40.0, 10))))
        val marcas = Recordes.marcas(historico, "puxada")
        assertEquals(40.0, marcas.maiorCargaKg)
        assertEquals(400.0, marcas.maiorVolumeSerieKg)

        val batidos = Recordes.recordesBatidos(serie("puxada", 1, 42.5, 10), marcas)
        assertEquals(setOf(Recordes.Tipo.CARGA, Recordes.Tipo.VOLUME_SERIE, Recordes.Tipo.UM_RM), batidos)

        // Mais repeticoes com o mesmo peso: volume e 1RM, mas nao carga.
        val soVolume = Recordes.recordesBatidos(serie("puxada", 1, 40.0, 12), marcas)
        assertEquals(setOf(Recordes.Tipo.VOLUME_SERIE, Recordes.Tipo.UM_RM), soVolume)
    }

    @Test
    fun `primeira vez no exercicio nao conta como recorde`() {
        assertTrue(Recordes.recordesBatidos(serie("rosca", 1, 20.0, 10), Recordes.Marcas.VAZIO).isEmpty())
    }
}

class MapaMuscularTest {

    @Test
    fun `principal conta 1 e secundario conta meio`() {
        val series = listOf(
            serie("puxada", 1, 40.0, 10),
            serie("puxada", 2, 40.0, 10),
            serie("rosca", 1, 20.0, 10),
        )
        val mapa = MapaMuscular.calcular(series, catalogo).associateBy { it.musculoId }

        assertEquals(2.0, mapa.getValue("dorsais").series)
        assertEquals(2.0, mapa.getValue("biceps").series) // 0,5 + 0,5 da puxada + 1 da rosca
        assertEquals(1.0, mapa.getValue("deltoide_posterior").series)
        assertEquals(0.5, mapa.getValue("antebracos").series)
    }

    @Test
    fun `nivel relativo ao musculo mais trabalhado`() {
        val series = List(4) { serie("puxada", it + 1, 40.0, 10) }
        val mapa = MapaMuscular.calcular(series, catalogo).associateBy { it.musculoId }

        assertEquals(4, mapa.getValue("dorsais").nivel)  // 4 de 4
        assertEquals(2, mapa.getValue("biceps").nivel)   // 2 de 4
    }

    @Test
    fun `troca de exercicio conta pelo executado`() {
        val trocada = Serie("rosca", 1, 20.0, 10, 0, exercicioPrevistoId = "puxada")
        val mapa = MapaMuscular.calcular(listOf(trocada), catalogo).map { it.musculoId }
        assertEquals(listOf("biceps", "antebracos"), mapa)
    }

    @Test
    fun `separa series diretas e indiretas e lista os exercicios`() {
        val series = listOf(
            serie("puxada", 1, 40.0, 10),
            serie("puxada", 2, 40.0, 10),
            serie("rosca", 1, 20.0, 10),
        )
        val biceps = MapaMuscular.calcular(series, catalogo).first { it.musculoId == "biceps" }

        assertEquals(1, biceps.seriesDiretas)
        assertEquals(2, biceps.seriesIndiretas)
        assertEquals(
            listOf(MapaMuscular.Participacao("rosca", 1, true), MapaMuscular.Participacao("puxada", 2, false)),
            biceps.exercicios,
        )
    }

    @Test
    fun `visao do periodo soma so as sessoes dentro dele`() {
        val dentro = Sessao("s1", inicioMillis = 100, series = listOf(serie("rosca", 1, 20.0, 10)))
        val fora = Sessao("s2", inicioMillis = 300, series = List(3) { serie("puxada", it + 1, 40.0, 10) })
        val cargas = MapaMuscular.periodo(listOf(dentro, fora), 0, 200, catalogo)

        assertEquals(listOf("biceps", "antebracos"), cargas.map { it.musculoId })
        assertEquals(listOf("dorsais", "peitoral"), MapaMuscular.naoTrabalhados(cargas, listOf("biceps", "dorsais", "peitoral")))
    }

    @Test
    fun `sessao vazia ou exercicio desconhecido nao quebra`() {
        assertTrue(MapaMuscular.calcular(emptyList(), catalogo).isEmpty())
        assertTrue(MapaMuscular.calcular(listOf(serie("x", 1, 10.0, 10)), catalogo).isEmpty())
    }
}
