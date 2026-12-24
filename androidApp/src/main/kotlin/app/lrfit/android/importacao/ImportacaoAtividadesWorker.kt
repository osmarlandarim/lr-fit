package app.lrfit.android.importacao

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lrfit.android.LrFitApp
import app.lrfit.android.MainActivity
import app.lrfit.android.R
import java.util.concurrent.TimeUnit

/** Uma vez por dia, procura arquivos .FIT novos na pasta vigiada e avisa o que importou. */
class ImportacaoAtividadesWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val app = applicationContext as LrFitApp
        val importador = app.importadorAtividades
        if (importador.pasta.value == null || !importador.logado()) return Result.success()
        val novas = importador.verificarPasta(manual = false)
        // O aviso da tela fica para quando o app abrir; aqui vai a notificacao.
        if (novas.isNotEmpty()) notificar(app, if (novas.size == 1) "${novas.single().nome} importado" else "${novas.size} atividades importadas")
        return Result.success()
    }

    private fun notificar(contexto: Context, titulo: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = contexto.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Atividades importadas", NotificationManager.IMPORTANCE_LOW))
        val abrir = PendingIntent.getActivity(
            contexto, 0, Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(titulo)
            .setContentText("Da pasta de atividades. Toque para ver no LR-FIT.")
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(contexto).notify(ID_NOTIFICACAO, n)
    }

    companion object {
        private const val NOME = "importar-atividades"
        private const val CANAL = "atividades_importadas"
        private const val ID_NOTIFICACAO = 7301

        fun agendar(contexto: Context, ligado: Boolean) {
            val wm = WorkManager.getInstance(contexto)
            if (!ligado) {
                wm.cancelUniqueWork(NOME)
                return
            }
            val pedido = PeriodicWorkRequestBuilder<ImportacaoAtividadesWorker>(1, TimeUnit.DAYS).build()
            wm.enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}
