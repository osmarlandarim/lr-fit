package app.lrfit.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.lrfit.android.ui.AppRaiz
import app.lrfit.android.ui.LrFitTheme
import app.lrfit.android.ui.auth.AuthViewModel
import app.lrfit.shared.supabase.LinksApp
import io.github.jan.supabase.auth.handleDeeplinks

class MainActivity : ComponentActivity() {

    private val app get() = application as LrFitApp

    private val authViewModel: AuthViewModel by viewModels { AuthViewModel.fabrica(app.authRepositorio) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tratarLink(intent)
        setContent {
            LrFitTheme {
                AppRaiz(authViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tratarLink(intent)
    }

    /** Links dos e-mails do Supabase: confirmacao de conta (entra direto) e nova senha. */
    private fun tratarLink(intent: Intent?) {
        val dados = intent?.data ?: return
        if (dados.scheme != LinksApp.ESQUEMA || dados.host != LinksApp.HOST) return
        val recuperacao = dados.path == LinksApp.CAMINHO_RECUPERAR
        app.supabase.handleDeeplinks(intent, onSessionSuccess = {
            if (recuperacao) authViewModel.abrirNovaSenha()
        })
    }
}
