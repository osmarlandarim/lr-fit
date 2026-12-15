package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CadastroExercicioTest {

    private val catalogo = listOf(Exercicio("1", "Rosca martelo", "biceps"))

    @Test
    fun `nome e normalizado`() {
        assertEquals("Rosca scott com halter", CadastroExercicio.normalizarNome("  rosca   scott com halter "))
    }

    @Test
    fun `aceita exercicio novo valido`() {
        assertNull(CadastroExercicio.validar("Rosca scott", "biceps", 1.0, catalogo))
    }

    @Test
    fun `recusa nome repetido ignorando acentos e maiusculas`() {
        assertNotNull(CadastroExercicio.validar("ROSCA  MARTELO", "biceps", 1.0, catalogo))
        assertEquals(
            CadastroExercicio.chave("Extensão de tríceps"),
            CadastroExercicio.chave("extensao de triceps"),
        )
    }

    @Test
    fun `recusa sem nome sem musculo ou incremento invalido`() {
        assertNotNull(CadastroExercicio.validar(" a ", "biceps", 1.0, catalogo))
        assertNotNull(CadastroExercicio.validar("Rosca scott", null, 1.0, catalogo))
        assertNotNull(CadastroExercicio.validar("Rosca scott", "biceps", 0.0, catalogo))
        assertNotNull(CadastroExercicio.validar("Rosca scott", "biceps", null, catalogo))
    }

    @Test
    fun `incremento padrao segue o equipamento`() {
        assertEquals(1.0, CadastroExercicio.incrementoPadrao(Equipamento.HALTER))
        assertEquals(2.5, CadastroExercicio.incrementoPadrao(Equipamento.BARRA))
        assertEquals(5.0, CadastroExercicio.incrementoPadrao(Equipamento.MAQUINA))
    }
}
