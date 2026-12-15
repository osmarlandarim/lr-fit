package app.lrfit.shared.auth

import app.lrfit.shared.supabase.criarClienteSupabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Teste contra o projeto Supabase real. So roda com as variaveis de ambiente
 * LRFIT_SUPABASE_URL e LRFIT_SUPABASE_KEY definidas; nao envia e-mails.
 */
class IntegracaoSupabaseTest {

    @Test
    fun loginComContaInexistenteRetornaCredenciaisInvalidas() {
        val url = System.getenv("LRFIT_SUPABASE_URL") ?: return
        val chave = System.getenv("LRFIT_SUPABASE_KEY") ?: return
        val escopo = CoroutineScope(Dispatchers.Default)
        try {
            val repo = SupabaseAuthRepositorio(criarClienteSupabase(url, chave), escopo, "lrfit://auth")
            val resultado = runBlocking { repo.entrar("nao-existe-lrfit@exemplo.invalid", "senhaErrada123") }
            assertEquals(ResultadoAuth.Falha(ErroAuth.CREDENCIAIS_INVALIDAS), resultado)
        } finally {
            escopo.cancel()
        }
    }
}
