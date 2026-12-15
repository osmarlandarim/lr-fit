package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgendaTest {

    private val a = Treino(id = "a", nome = "A", diasSemana = setOf(1, 4))
    private val b = Treino(id = "b", nome = "B", diasSemana = setOf(2, 5))
    private val c = Treino(id = "c", nome = "C")

    @Test
    fun `treino marcado para hoje tem prioridade`() {
        val s = Agenda.treinoDoDia(listOf(a, b, c), diaSemana = 5, ultimoTreinoId = "a")!!
        assertEquals("b", s.treino.id)
        assertEquals(Agenda.Motivo.AGENDADO, s.motivo)
    }

    @Test
    fun `sem treino marcado sugere o seguinte ao ultimo feito`() {
        assertEquals("c", Agenda.treinoDoDia(listOf(a, b, c), 6, ultimoTreinoId = "b")!!.treino.id)
        assertEquals("a", Agenda.treinoDoDia(listOf(a, b, c), 6, ultimoTreinoId = "c")!!.treino.id)
        assertEquals("a", Agenda.treinoDoDia(listOf(a, b, c), 6, ultimoTreinoId = null)!!.treino.id)
    }

    @Test
    fun `sem treinos nao ha sugestao`() {
        assertNull(Agenda.treinoDoDia(emptyList(), 1, null))
    }
}

class ExecucaoTest {

    private fun serie(ex: String, n: Int, kg: Double, reps: Int) = Serie(ex, n, kg, reps, 0)

    private val historico = listOf(
        Sessao("s1", inicioMillis = 1, fimMillis = 2, series = listOf(serie("supino", 1, 40.0, 10), serie("supino", 2, 42.5, 8))),
    )

    @Test
    fun `repeticoes iniciais vem do texto prescrito`() {
        assertEquals(10, Execucao.repsIniciais("10-12"))
        assertEquals(15, Execucao.repsIniciais("15"))
        assertNull(Execucao.repsIniciais("até a falha"))
        assertNull(Execucao.repsIniciais(null))
    }

    @Test
    fun `preenchimento usa a ultima vez e sem historico a prescricao`() {
        val ultima = UltimaCarga.buscar(historico, "supino")
        assertEquals(42.5 to 8, Execucao.preenchimento(ultima, 2, "10-12", 30.0))
        assertEquals(42.5 to 8, Execucao.preenchimento(ultima, 4, "10-12", 30.0))
        assertEquals(30.0 to 12, Execucao.preenchimento(null, 1, "12", 30.0))
        assertEquals(0.0 to 10, Execucao.preenchimento(null, 1, "até a falha", null))
    }

    @Test
    fun `ajuste de peso arredonda e nao fica negativo`() {
        assertEquals(22.5, Execucao.ajustarPeso(20.0, 2.5))
        assertEquals(0.0, Execucao.ajustarPeso(1.0, -2.5))
        var peso = 0.0
        repeat(3) { peso = Execucao.ajustarPeso(peso, 0.1) }
        assertEquals(0.3, peso)
    }

    @Test
    fun `recorde considera historico e series da sessao atual`() {
        val feitas = listOf(serie("supino", 1, 45.0, 8))
        assertTrue(Recordes.Tipo.CARGA in Execucao.recordes(serie("supino", 1, 45.0, 8), historico, emptyList()))
        assertTrue(Recordes.Tipo.CARGA !in Execucao.recordes(serie("supino", 2, 45.0, 8), historico, feitas))
    }

    @Test
    fun `primeira vez no exercicio nao gera recorde nem entre series da sessao`() {
        val feitas = listOf(serie("novo", 1, 20.0, 10))
        assertTrue(Execucao.recordes(serie("novo", 2, 30.0, 10), historico, feitas).isEmpty())
    }

    @Test
    fun `alternativas priorizam ja feitas depois mesmo padrao`() {
        val previsto = Exercicio("supino", "Supino reto", "peitoral", padraoMovimento = "empurrar")
        val catalogo = listOf(
            previsto,
            Exercicio("crucifixo", "Crucifixo", "peitoral", padraoMovimento = "aducao"),
            Exercicio("inclinado", "Supino inclinado", "peitoral", padraoMovimento = "empurrar"),
            Exercicio("flexao", "Flexão", "peitoral", padraoMovimento = "empurrar"),
            Exercicio("rosca", "Rosca", "biceps"),
        )
        val hist = listOf(Sessao("h", 1, series = listOf(serie("crucifixo", 1, 10.0, 12))))
        val ids = Execucao.alternativas(previsto, catalogo, hist).map { it.id }
        assertEquals(listOf("crucifixo", "flexao", "inclinado"), ids)
    }

    @Test
    fun `resumo soma series volume e recordes`() {
        val series = listOf(
            Serie("supino", 1, 40.0, 10, 0, recorde = true),
            Serie("supino", 2, 40.0, 10, 0),
            Serie("rosca", 1, 10.0, 12, 0),
        )
        val catalogo = mapOf(
            "supino" to Exercicio("supino", "Supino", "peitoral", listOf("triceps")),
            "rosca" to Exercicio("rosca", "Rosca", "biceps"),
        )
        val r = Execucao.resumo(series, inicioMillis = 1_000, fimMillis = 3_601_000, catalogo = catalogo)
        assertEquals(3_600_000, r.duracaoMillis)
        assertEquals(2, r.exercicios)
        assertEquals(3, r.series)
        assertEquals(920.0, r.volumeKg)
        assertEquals(1, r.recordes)
        assertEquals("peitoral", r.musculos.first().musculoId)
    }
}
