package app.lrfit.shared.suplemento

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.domain.Suplemento
import app.lrfit.shared.domain.SuplementoTomado
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class RemotoFalso : SuplementoRemoto {
    var semInternet = false
    val suplementos = linkedMapOf<String, Suplemento>()
    val tomados = linkedSetOf<Pair<String, String>>()
    private fun rede() { if (semInternet) throw java.io.IOException("sem internet") }

    override suspend fun suplementos(): List<Suplemento> { rede(); return suplementos.values.toList() }
    override suspend fun tomados(): List<SuplementoTomado> { rede(); return tomados.map { SuplementoTomado(it.first, it.second) } }
    override suspend fun salvar(s: Suplemento) { rede(); suplementos[s.id] = s }
    override suspend fun apagar(id: String) { rede(); suplementos.remove(id); tomados.removeAll { it.first == id } }
    override suspend fun marcar(t: SuplementoTomado) {
        rede(); check(t.suplementoId in suplementos) { "FK: suplemento nao existe" }; tomados += t.suplementoId to t.data
    }
    override suspend fun desmarcar(suplementoId: String, data: String) { rede(); tomados -= suplementoId to data }
}

class SuplementoRepositorioTest {
    private val banco = BancoLrFit(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { BancoLrFit.Schema.create(it) })
    private val remoto = RemotoFalso()
    private var usuario: String? = "u1"
    private var pendentesAvisados = 0
    private fun repo() = SuplementoRepositorio(remoto, banco, { usuario }, { 1_000L }, { pendentesAvisados++ })

    private val creatina = Suplemento("c", "  Creatina ", dose = 5.0, inicio = "2026-12-01")

    @Test
    fun semInternetValeNaHoraEEnviaDepoisEmOrdem() = runTest {
        val r = repo()
        r.abrir()
        remoto.semInternet = true
        r.salvar(creatina)
        r.marcar("c", "2026-12-18", true)
        assertEquals("Creatina", r.dados.value.suplementos.single().nome)
        assertTrue(r.dados.value.tomado("c", "2026-12-18"))
        assertEquals(2, r.dados.value.pendentes)
        assertEquals(2, pendentesAvisados)
        assertTrue(remoto.suplementos.isEmpty())

        // Fecha e abre o app: a fila continua guardada no aparelho.
        val outro = repo()
        outro.abrir()
        assertEquals(2, outro.dados.value.pendentes)
        assertFailsWith<java.io.IOException> { outro.sincronizar() }

        remoto.semInternet = false
        outro.sincronizar()
        assertEquals(0, outro.dados.value.pendentes)
        assertEquals(setOf("c" to "2026-12-18"), remoto.tomados)
        assertTrue(outro.dados.value.atualizado)
    }

    @Test
    fun desmarcarEApagar() = runTest {
        val r = repo()
        r.abrir()
        r.salvar(creatina)
        r.marcar("c", "2026-12-17", true)
        r.marcar("c", "2026-12-18", true)
        r.marcar("c", "2026-12-17", false)
        assertEquals(setOf("c" to "2026-12-18"), remoto.tomados)
        assertFalse(r.dados.value.tomado("c", "2026-12-17"))
        r.apagar("c")
        assertTrue(remoto.suplementos.isEmpty())
        assertTrue(r.dados.value.tomados.isEmpty())
    }

    @Test
    fun outraContaNaoVeOsDados() = runTest {
        val r = repo()
        r.abrir()
        remoto.semInternet = true
        r.salvar(creatina)
        usuario = "u2"
        r.abrir()
        assertTrue(r.dados.value.suplementos.isEmpty())
        assertEquals(0, r.dados.value.pendentes)
        usuario = "u1"
        r.abrir()
        assertEquals(1, r.dados.value.pendentes)
    }

    @Test
    fun servidorSubstituiACopiaMasAFilaValePorCima() = runTest {
        remoto.suplementos["w"] = Suplemento("w", "Whey", inicio = "2026-11-01")
        remoto.tomados += "w" to "2026-12-01"
        val r = repo()
        r.sincronizar()
        assertEquals(listOf("Whey"), r.dados.value.suplementos.map { it.nome })
        assertTrue(r.dados.value.tomado("w", "2026-12-01"))
    }
}
