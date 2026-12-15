package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ValidacaoContaTest {

    @Test
    fun `email normalizado e validado`() {
        assertEquals("ana@exemplo.com", ValidacaoConta.normalizarEmail("  Ana@Exemplo.COM "))
        assertNull(ValidacaoConta.erroEmail(" Ana@Exemplo.com "))
        assertEquals("Informe o e-mail.", ValidacaoConta.erroEmail("   "))
        assertEquals("E-mail inválido.", ValidacaoConta.erroEmail("ana@exemplo"))
        assertEquals("E-mail inválido.", ValidacaoConta.erroEmail("ana exemplo.com"))
    }

    @Test
    fun `senha nova exige tamanho minimo letras e numeros`() {
        assertNotNull(ValidacaoConta.erroSenhaNova(""))
        assertNotNull(ValidacaoConta.erroSenhaNova("abc123"))
        assertNotNull(ValidacaoConta.erroSenhaNova("abcdefgh"))
        assertNotNull(ValidacaoConta.erroSenhaNova("12345678"))
        assertNull(ValidacaoConta.erroSenhaNova("treino2026"))
    }

    @Test
    fun `login so exige senha preenchida`() {
        assertNotNull(ValidacaoConta.erroSenhaLogin(""))
        assertNull(ValidacaoConta.erroSenhaLogin("abc"))
    }

    @Test
    fun `confirmacao e nome`() {
        assertNull(ValidacaoConta.erroConfirmacao("treino2026", "treino2026"))
        assertNotNull(ValidacaoConta.erroConfirmacao("treino2026", "treino2025"))
        assertNotNull(ValidacaoConta.erroNome("  "))
        assertNull(ValidacaoConta.erroNome("Ana"))
    }
}
