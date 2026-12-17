package app.lrfit.wear

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.ProtocoloRelogio
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable

/**
 * Relogio: mostra o treino em andamento no celular e devolve as series marcadas no pulso.
 * O celular grava tudo; sem treino aberto la, o relogio so avisa.
 */
class MainActivity : ComponentActivity(), DataClient.OnDataChangedListener {

    private var estado by mutableStateOf(EstadoRelogio())
    private val dados by lazy { Wearable.getDataClient(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TelaRelogio(estado = estado, aoComando = ::enviar, aoFimDescanso = ::vibrar)
        }
    }

    override fun onResume() {
        super.onResume()
        dados.addListener(this)
        // O ultimo estado publicado pelo celular (o relogio pode abrir com o treino ja em andamento).
        dados.dataItems.addOnSuccessListener { itens ->
            itens.forEach { if (it.uri.path == ProtocoloRelogio.CAMINHO_ESTADO) aplicar(it) }
            itens.release()
        }
    }

    override fun onPause() {
        dados.removeListener(this)
        super.onPause()
    }

    override fun onDataChanged(eventos: DataEventBuffer) {
        eventos.forEach { e ->
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == ProtocoloRelogio.CAMINHO_ESTADO) aplicar(e.dataItem)
        }
    }

    private fun aplicar(item: DataItem) {
        DataMapItem.fromDataItem(item).dataMap.getString(ProtocoloRelogio.CHAVE_JSON)?.let { estado = ProtocoloRelogio.estado(it) }
    }

    private fun enviar(comando: ComandoRelogio) {
        val bytes = ProtocoloRelogio.codificar(comando)
        val mensagens = Wearable.getMessageClient(this)
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nos -> nos.forEach { mensagens.sendMessage(it.id, ProtocoloRelogio.CAMINHO_COMANDO, bytes) } }
            .addOnFailureListener { Log.w("LrFitRelogio", "Celular indisponivel", it) }
    }

    private fun vibrar() {
        val vibrador = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrador.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1))
    }
}
