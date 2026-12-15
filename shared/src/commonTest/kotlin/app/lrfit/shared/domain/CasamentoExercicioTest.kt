package app.lrfit.shared.domain

import app.lrfit.shared.domain.CasamentoExercicio.Tipo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CasamentoExercicioTest {

    private val catalogo = listOf(
        Exercicio("extensora", "Cadeira extensora", "quadriceps", equipamento = Equipamento.MAQUINA),
        Exercicio("crucifixo-inv", "Crucifixo invertido", "deltoides", equipamento = Equipamento.MAQUINA),
        Exercicio("scott", "Rosca Scott", "biceps", equipamento = Equipamento.BARRA),
        Exercicio("pelvica", "Elevação pélvica", "gluteos", equipamento = Equipamento.BARRA, sinonimos = listOf("Hip thrust")),
        Exercicio("velho", "Dead bug", "abdomen", arquivado = true),
        Exercicio("supino", "Supino reto com barra", "peitoral", equipamento = Equipamento.BARRA),
    )

    private fun sugerir(nome: String, apelidos: Map<String, String> = emptyMap()) =
        CasamentoExercicio.sugerir(nome, catalogo, apelidos)

    @Test
    fun `mesmo nome ou sinonimo e igual`() {
        assertEquals(Tipo.IGUAL, sugerir("cadeira  EXTENSORA").tipo)
        assertEquals("extensora", sugerir("Cadeira extensora").exercicioId)
        assertEquals("pelvica", sugerir("Hip thrust").exercicioId)
        assertEquals(Tipo.IGUAL, sugerir("Hip thrust").tipo)
    }

    @Test
    fun `nome parecido sugere o exercicio para conferir`() {
        val crucifixo = sugerir("Crucifixo inverso máquina")
        assertEquals(Tipo.PARECIDO, crucifixo.tipo)
        assertEquals("crucifixo-inv", crucifixo.exercicioId)

        val rosca = sugerir("Rosca Scott máquina")
        assertEquals(Tipo.PARECIDO, rosca.tipo)
        assertEquals("scott", rosca.exercicioId)
    }

    @Test
    fun `associacao salva antes vence`() {
        val r = sugerir("Supino reto máquina", mapOf(CasamentoExercicio.chave("Supino reto máquina") to "supino"))
        assertEquals(Tipo.IGUAL, r.tipo)
        assertEquals("supino", r.exercicioId)
    }

    @Test
    fun `sem parecido sugere criar com musculo e equipamento`() {
        // O "Dead bug" do catalogo esta arquivado.
        val r = sugerir("Dead bug")
        assertEquals(Tipo.NOVO, r.tipo)
        assertNull(r.exercicioId)
        assertEquals("abdomen", r.musculoSugerido)
        assertEquals(Equipamento.PESO_CORPORAL, r.equipamentoSugerido)

        val polia = sugerir("Extensão de quadril na polia")
        assertEquals(Tipo.NOVO, polia.tipo)
        assertEquals("gluteos", polia.musculoSugerido)
        assertEquals(Equipamento.CABO, polia.equipamentoSugerido)
    }
}
