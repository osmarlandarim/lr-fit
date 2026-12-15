package app.lrfit.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.ui.auth.AuthViewModel
import app.lrfit.android.ui.auth.TelaAuth
import app.lrfit.android.ui.auth.TelasAuth
import app.lrfit.android.ui.auth.acoes
import app.lrfit.android.ui.inicio.TelaInicio
import app.lrfit.shared.auth.EstadoSessao

/** Decide entre as telas de conta e o app, conforme a sessao. */
@Composable
fun AppRaiz(authViewModel: AuthViewModel) {
    val sessao by authViewModel.sessao.collectAsStateWithLifecycle()
    val ui by authViewModel.ui.collectAsStateWithLifecycle()

    when {
        sessao is EstadoSessao.Carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        // O link de nova senha cria uma sessao temporaria: mostra a troca de senha antes do app.
        ui.tela == TelaAuth.NOVA_SENHA && sessao is EstadoSessao.Logado -> TelasAuth(ui, authViewModel.acoes())
        sessao is EstadoSessao.Logado -> TelaInicio(
            email = (sessao as EstadoSessao.Logado).email,
            aoSair = authViewModel::sair,
        )
        else -> TelasAuth(ui, authViewModel.acoes())
    }
}
