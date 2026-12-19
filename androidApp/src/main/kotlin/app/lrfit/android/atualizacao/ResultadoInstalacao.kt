package app.lrfit.android.atualizacao

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import app.lrfit.android.LrFitApp

/**
 * Resposta do PackageInstaller. Se o Android pedir confirmacao, abre a tela "Atualizar este app?".
 * Quando a instalacao da certo o processo do app e encerrado e reaberto ja na versao nova,
 * entao o sucesso quase nunca chega aqui.
 */
class ResultadoInstalacao : BroadcastReceiver() {

    override fun onReceive(contexto: Context, intent: Intent) {
        if (intent.action != ACAO) return
        val atualizador = (contexto.applicationContext as LrFitApp).atualizador
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmar = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmar != null) {
                    contexto.startActivity(confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    atualizador.instalacaoTerminou(false, "O Android nao abriu a confirmacao")
                }
            }
            PackageInstaller.STATUS_SUCCESS -> atualizador.instalacaoTerminou(true, null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> atualizador.instalacaoTerminou(false, "Atualizacao cancelada")
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                atualizador.instalacaoTerminou(false, "Este APK foi assinado com outra chave. Desinstale e instale pelo link.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> atualizador.instalacaoTerminou(false, "Pouco espaco no celular")
            else -> atualizador.instalacaoTerminou(false, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }

    companion object {
        const val ACAO = "app.lrfit.android.RESULTADO_INSTALACAO"
    }
}
