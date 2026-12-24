package app.lrfit.shared.treino

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.domain.ArquivoFit
import app.lrfit.shared.domain.AtividadeExterna
import app.lrfit.shared.domain.Batimentos
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.domain.Treino
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Supabase de mentira: guarda em memoria e pode ficar "sem internet". */
private class RemotoFalso : TreinoRemoto {
    var semInternet = false
    val sessoes = mutableMapOf<String, Triple<String?, Long, Long?>>()
    val tiposEnviados = mutableMapOf<String, String?>()
    val series = mutableMapOf<String, Pair<String, Serie>>()
    var historicoRemoto = listOf<Sessao>()

    private fun rede() { if (semInternet) throw java.io.IOException("sem internet") }

    override suspend fun catalogo(): Catalogo { rede(); return Catalogo(mapOf("supino" to Exercicio("supino", "Supino", "peitoral"), "ciclismo" to Exercicio("ciclismo", "Ciclismo (rua)", "cardio")), emptyMap()) }
    override suspend fun criarExercicio(exercicio: Exercicio): Exercicio { rede(); return exercicio }
    override suspend fun atualizarExercicio(exercicio: Exercicio) { rede() }
    var emUsoRemoto = false
    val arquivados = mutableListOf<String>()
    val apagados = mutableListOf<String>()
    override suspend fun exercicioEmUso(id: String): Boolean { rede(); return emUsoRemoto }
    override suspend fun arquivarExercicio(id: String) { rede(); arquivados += id }
    override suspend fun apagarExercicio(id: String) { rede(); apagados += id }
    override suspend fun fichaAtiva(): Ficha? { rede(); return Ficha("f", "Minha ficha", listOf(Treino("a", "A"))) }
    override suspend fun salvarFicha(ficha: Ficha): Ficha { rede(); return ficha }
    override suspend fun salvarApelidos(apelidos: Map<String, String>) { rede() }
    override suspend fun ajustarHorarioSessao(id: String, inicioMillis: Long, fimMillis: Long) { rede() }
    override suspend fun historico(): List<Sessao> { rede(); return historicoRemoto }
    override suspend fun descansoPadraoS(): Int { rede(); return 90 }

    override suspend fun enviarSessao(id: String, treinoId: String?, tipoDiaId: String?, inicioMillis: Long, fimMillis: Long?) {
        rede(); sessoes[id] = Triple(treinoId, inicioMillis, fimMillis); tiposEnviados[id] = tipoDiaId
    }
    override suspend fun apagarSessao(id: String) {
        rede(); sessoes.remove(id); series.entries.removeAll { it.value.first == id }
    }
    override suspend fun enviarSerie(sessaoId: String, serie: Serie) {
        rede(); check(sessaoId in sessoes) { "FK: sessao nao existe" }; series[serie.id!!] = sessaoId to serie
    }
    override suspend fun apagarSerie(id: String) { rede(); series.remove(id) }

    val fcSessao = mutableMapOf<String, Triple<String, Int, Int>>()
    val amostras = mutableMapOf<String, MutableSet<AmostraFc>>()
    override suspend fun enviarFcSessao(id: String, fonte: String, media: Int, maxima: Int) {
        rede(); fcSessao[id] = Triple(fonte, media, maxima)
    }
    override suspend fun enviarAmostrasFc(sessaoId: String, amostras: List<AmostraFc>) {
        rede(); check(sessaoId in sessoes) { "FK: sessao nao existe" }
        this.amostras.getOrPut(sessaoId) { mutableSetOf() } += amostras
    }
}

class OfflineTest {

    private val remoto = RemotoFalso()
    private val banco = BancoLrFit(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { BancoLrFit.Schema.create(it) })
    private var mudancas = 0
    private var relogio = 1_000_000L
    private val repo = TreinoRepositorioOffline(remoto, banco, { "u1" }, { mudancas++ }, { relogio })
    private val sincronizador = Sincronizador(remoto, banco) { "u1" }

    private fun serie(n: Int, kg: Double = 40.0) = Serie("supino", n, kg, 10, relogio + n)

    @Test
    fun `treino sugerido guarda tipo e plano para retomar e envia o tipo`() = runTest {
        repo.carregar()
        val plano = listOf(ItemTreino("supino", series = 4, repsAlvo = "8"), ItemTreino("remada"))
        val sessao = repo.iniciarSessao(null, relogio, tipoDiaId = "t-peito", plano = plano)

        val aberta = repo.carregar().sessaoAberta
        assertEquals(sessao.id, aberta?.id)
        assertEquals("t-peito", aberta?.tipoDia)
        assertEquals(plano, aberta?.plano)

        sincronizador.sincronizar()
        assertEquals("t-peito", remoto.tiposEnviados[sessao.id])
    }

    @Test
    fun `treino inteiro sem internet e enviado quando a conexao volta`() = runTest {
        repo.carregar() // online: guarda a copia
        remoto.semInternet = true

        val dados = repo.carregar()
        assertTrue(dados.offline)
        assertEquals("Minha ficha", dados.ficha?.nome)
        assertEquals(90, dados.descansoPadraoS)

        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        repo.registrarSerie(sessao.id, serie(2))
        repo.finalizarSessao(sessao.id, relogio + 60_000)
        assertTrue(mudancas >= 4)
        assertEquals(3L, repo.pendentes().first())

        // Offline, o treino feito ja aparece no historico (carga da ultima vez no proximo treino).
        val depois = repo.carregar()
        assertEquals(sessao.id, depois.historico.first().id)
        assertEquals(2, depois.historico.first().series.size)
        assertNull(depois.sessaoAberta)

        assertFailsWith<java.io.IOException> { sincronizador.sincronizar() }

        remoto.semInternet = false
        sincronizador.sincronizar()
        assertEquals(relogio + 60_000, remoto.sessoes[sessao.id]?.third)
        assertEquals(2, remoto.series.size)
        assertEquals(0L, repo.pendentes().first())

        // Rodar de novo nao duplica nem envia nada.
        sincronizador.sincronizar()
        assertEquals(2, remoto.series.size)
    }

    @Test
    fun `ajustar data e duracao move as series e reenvia`() = runTest {
        repo.carregar()
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        repo.finalizarSessao(sessao.id, relogio + 60_000)
        sincronizador.sincronizar()

        val ontem = relogio - 86_400_000L
        repo.ajustarHorarioSessao(sessao.id, ontem, ontem + 50 * 60_000L)

        val ajustada = repo.carregar().historico.first { it.id == sessao.id }
        assertEquals(ontem, ajustada.inicioMillis)
        assertEquals(ontem + 50 * 60_000L, ajustada.fimMillis)
        assertEquals(ontem + 1, ajustada.series.single().feitaEmMillis)

        sincronizador.sincronizar()
        assertEquals(ontem, remoto.sessoes[sessao.id]?.second)
        assertEquals(ontem + 1, remoto.series.values.single().second.feitaEmMillis)
        assertEquals(0L, repo.pendentes().first())
    }

    @Test
    fun `corrigir series do aparelho altera, apaga, inclui e reenvia`() = runTest {
        repo.carregar()
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        repo.registrarSerie(sessao.id, serie(2))
        repo.finalizarSessao(sessao.id, relogio + 60_000)
        sincronizador.sincronizar()

        val originais = repo.carregar().historico.first { it.id == sessao.id }.series
        val corrigidas = listOf(
            originais[0].copy(pesoKg = 45.0),
            Serie("supino", 2, 40.0, 8, relogio + 5, id = "nova-1"),
        )
        repo.corrigirSeries(sessao.id, originais, corrigidas)

        val depois = repo.carregar().historico.first { it.id == sessao.id }.series
        assertEquals(listOf(45.0 to 10, 40.0 to 8), depois.map { it.pesoKg to it.reps })
        assertTrue(repo.pendentes().first() > 0)

        sincronizador.sincronizar()
        assertEquals(0L, repo.pendentes().first())
        assertEquals(setOf(originais[0].id, "nova-1"), remoto.series.keys)
        assertEquals(45.0, remoto.series[originais[0].id]?.second?.pesoKg)
    }

    @Test
    fun `corrigir series de treino que so esta no Supabase precisa de internet`() = runTest {
        val antiga = Serie("supino", 1, 40.0, 10, 5, id = "r1")
        remoto.sessoes["velha"] = Triple("a", 1L, 100L)
        remoto.series["r1"] = "velha" to antiga
        repo.carregar()

        remoto.semInternet = true
        assertFailsWith<java.io.IOException> { repo.corrigirSeries("velha", listOf(antiga), listOf(antiga.copy(reps = 12))) }

        remoto.semInternet = false
        repo.corrigirSeries("velha", listOf(antiga), listOf(antiga.copy(reps = 12)))
        assertEquals(12, remoto.series["r1"]?.second?.reps)
        repo.corrigirSeries("velha", listOf(antiga.copy(reps = 12)), emptyList())
        assertTrue(remoto.series.isEmpty())
    }

    @Test
    fun `excluir treino some na hora, mesmo sem internet, e depois do Supabase`() = runTest {
        repo.carregar()
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        repo.finalizarSessao(sessao.id, relogio + 60_000)
        sincronizador.sincronizar()
        remoto.historicoRemoto = listOf(Sessao(sessao.id, relogio, relogio + 60_000, "a", series = listOf(serie(1))))
        repo.carregar() // copia salva com o treino

        remoto.semInternet = true
        repo.excluirSessao(sessao.id)
        assertTrue(repo.carregar().historico.none { it.id == sessao.id })

        remoto.semInternet = false
        sincronizador.sincronizar()
        assertFalse(sessao.id in remoto.sessoes)
        assertTrue(remoto.series.isEmpty())
        assertEquals(0L, repo.pendentes().first())
    }

    @Test
    fun `excluir treino que so esta no Supabase precisa de internet`() = runTest {
        remoto.sessoes["velha"] = Triple("a", 1L, 100L)
        repo.carregar()
        remoto.semInternet = true
        assertFailsWith<java.io.IOException> { repo.excluirSessao("velha") }
        remoto.semInternet = false
        repo.excluirSessao("velha")
        assertFalse("velha" in remoto.sessoes)
    }

    @Test
    fun `excluir exercicio apaga se nunca usado e arquiva se usado`() = runTest {
        assertEquals(Exclusao.APAGADO, repo.excluirExercicio("novo"))
        assertEquals(listOf("novo"), remoto.apagados)

        remoto.emUsoRemoto = true
        assertEquals(Exclusao.ARQUIVADO, repo.excluirExercicio("usado"))
        assertEquals(listOf("usado"), remoto.arquivados)

        // Serie feita sem internet, ainda nao enviada, tambem conta como uso.
        remoto.emUsoRemoto = false
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        assertEquals(Exclusao.ARQUIVADO, repo.excluirExercicio("supino"))
        assertEquals(listOf("novo"), remoto.apagados)
    }

    @Test
    fun `treino em andamento e retomado do aparelho`() = runTest {
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        val aberta = repo.carregar().sessaoAberta
        assertEquals(sessao.id, aberta?.id)
        assertEquals(1, aberta?.series?.size)
    }

    @Test
    fun `serie desmarcada depois de enviada e apagada no Supabase`() = runTest {
        val sessao = repo.iniciarSessao("a", relogio)
        val id = repo.registrarSerie(sessao.id, serie(1))
        sincronizador.sincronizar()
        assertTrue(id in remoto.series)

        repo.apagarSerie(id)
        assertEquals(1L, repo.pendentes().first())
        sincronizador.sincronizar()
        assertFalse(id in remoto.series)
        assertEquals(0L, repo.pendentes().first())
    }

    @Test
    fun `serie desmarcada antes de enviar nunca vai ao Supabase`() = runTest {
        val sessao = repo.iniciarSessao("a", relogio)
        val id = repo.registrarSerie(sessao.id, serie(1))
        repo.apagarSerie(id)
        sincronizador.sincronizar()
        assertTrue(remoto.series.isEmpty())
        assertEquals(1, remoto.sessoes.size)
    }

    @Test
    fun `treino cancelado some do aparelho e do Supabase`() = runTest {
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarSerie(sessao.id, serie(1))
        sincronizador.sincronizar()
        assertEquals(1, remoto.series.size)

        repo.descartarSessao(sessao.id)
        sincronizador.sincronizar()
        assertTrue(remoto.sessoes.isEmpty())
        assertTrue(remoto.series.isEmpty())
        assertNull(repo.carregar().sessaoAberta)
        assertEquals(0L, repo.pendentes().first())
    }

    @Test
    fun `sem internet e sem copia salva da erro`() = runTest {
        remoto.semInternet = true
        assertFailsWith<java.io.IOException> { repo.carregar() }
    }

    @Test
    fun `historico do aparelho prevalece sobre o do Supabase`() {
        val remotas = listOf(Sessao("x", 10), Sessao("y", 30))
        val locais = listOf(Sessao("y", 30, series = listOf(Serie("supino", 1, 50.0, 5, 31))), Sessao("z", 20))
        val junto = TreinoRepositorioOffline.juntarHistorico(remotas, locais)
        assertEquals(listOf("y", "z", "x"), junto.map { it.id })
        assertEquals(1, junto.first().series.size)
    }

    @Test
    fun `batimentos do relogio sem internet sao resumidos ao finalizar e enviados depois`() = runTest {
        repo.carregar()
        remoto.semInternet = true
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarBatimentos(sessao.id, listOf(AmostraFc(relogio + 1000, 100), AmostraFc(relogio + 2000, 140), AmostraFc(relogio + 3000, 300)))
        repo.registrarBatimentos(sessao.id, listOf(AmostraFc(relogio + 2000, 140))) // repetida
        repo.finalizarSessao(sessao.id, relogio + 60_000)

        // 300 bpm e erro de leitura: fica fora da media e da maxima.
        assertEquals(Batimentos.Resumo(120, 140), repo.resumoBatimentos(sessao.id))
        val local = repo.carregar().historico.first { it.id == sessao.id }
        assertEquals(120, local.fcMedia)
        assertEquals(140, local.fcMax)

        remoto.semInternet = false
        sincronizador.sincronizar()
        assertEquals(Triple(Batimentos.FONTE_GALAXY_WATCH, 120, 140), remoto.fcSessao[sessao.id])
        assertEquals<Set<AmostraFc>?>(setOf(AmostraFc(relogio + 1000, 100), AmostraFc(relogio + 2000, 140)), remoto.amostras[sessao.id]?.toSet())

        // Nada pendente: sincronizar de novo nao reenvia.
        remoto.amostras.clear()
        sincronizador.sincronizar()
        assertTrue(remoto.amostras.isEmpty())
    }

    @Test
    fun `treino cancelado apaga os batimentos do aparelho`() = runTest {
        repo.carregar()
        val sessao = repo.iniciarSessao("a", relogio)
        repo.registrarBatimentos(sessao.id, listOf(AmostraFc(relogio + 1000, 100)))
        repo.descartarSessao(sessao.id)
        sincronizador.sincronizar()
        assertNull(repo.resumoBatimentos(sessao.id))
        assertTrue(remoto.amostras.isEmpty())
    }
    @Test
    fun `atividade de arquivo FIT vira treino, sincroniza e nao duplica`() = runTest {
        repo.carregar()
        val pedal = ArquivoFit.Resumo(relogio, 3600, 3400, 30_000.0, 2, 0, 140, 170, 250, 700)

        val nova = repo.importarAtividades(listOf(pedal)).single()
        assertIs<Importacao.Nova>(nova)
        assertEquals("Ciclismo (rua)", nova.nome)
        val noHistorico = repo.carregar().historico.single { it.id == nova.sessao.id }
        assertEquals(relogio + 3_600_000, noHistorico.fimMillis)
        assertEquals(30.0, noHistorico.series.single().distanciaKm)

        // De novo (antes e depois de enviar): ja existia, nada duplica.
        assertIs<Importacao.JaExistia>(repo.importarAtividades(listOf(pedal)).single())
        sincronizador.sincronizar()
        assertEquals(1, remoto.series.size)
        assertEquals(Triple(AtividadeExterna.FONTE_FC, 140, 170), remoto.fcSessao[nova.sessao.id])
        assertIs<Importacao.JaExistia>(repo.importarAtividades(listOf(pedal)).single())
        assertEquals(1, repo.carregar().historico.count { it.id == nova.sessao.id })
    }
}
