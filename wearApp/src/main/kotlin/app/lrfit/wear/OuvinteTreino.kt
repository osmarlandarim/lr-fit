package app.lrfit.wear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.lrfit.shared.relogio.ProtocoloRelogio
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

/**
 * Acordado pelo Google Play Services quando o celular publica o treino, mesmo com o app do
 * relogio fechado. O Wear OS nao deixa um app abrir a propria tela em segundo plano, entao no
 * comeco de um treino o relogio vibra com uma notificacao; um toque abre o app.
 */
class OuvinteTreino : WearableListenerService() {

    override fun onDataChanged(eventos: DataEventBuffer) {
        // Treino em andamento ou treino do dia mudou: o Tile se redesenha.
        TileTreino.atualizar(this)
        eventos.forEach { e ->
            if (e.type != DataEvent.TYPE_CHANGED || e.dataItem.uri.path != ProtocoloRelogio.CAMINHO_ESTADO) return@forEach
            val json = DataMapItem.fromDataItem(e.dataItem).dataMap.getString(ProtocoloRelogio.CHAVE_JSON) ?: return@forEach
            val estado = ProtocoloRelogio.estado(json)
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            if (!estado.ativo) {
                getSystemService(NotificationManager::class.java).cancel(ID_AVISO)
                return@forEach
            }
            // Um aviso por treino (o estado muda a cada serie).
            if (prefs.getLong(CHAVE_AVISADO, 0) == estado.inicioMillis) return@forEach
            prefs.edit { putLong(CHAVE_AVISADO, estado.inicioMillis) }
            if (!MainActivity.visivel) avisar(estado.treinoNome)
        }
    }

    private fun avisar(treinoNome: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Início do treino", NotificationManager.IMPORTANCE_HIGH))
        val abrir = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val aviso = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_treino)
            .setContentTitle("${treinoNome.ifBlank { "Treino" }} começou")
            .setContentText("Toque para acompanhar no relógio")
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(abrir)
            .addAction(R.drawable.ic_treino, "Abrir", abrir)
            .build()
        nm.notify(ID_AVISO, aviso)
    }

    private companion object {
        const val CANAL = "inicio"
        const val ID_AVISO = 2
        const val PREFS = "relogio"
        const val CHAVE_AVISADO = "inicio_avisado"
    }
}
