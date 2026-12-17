package app.lrfit.android.relogio

import android.content.Context
import android.util.Log
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.LoteFc
import app.lrfit.shared.relogio.ProtocoloRelogio
import app.lrfit.shared.relogio.TreinoDoDiaRelogio
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Celular <-> relogio (Wear OS). O celular publica o treino em andamento como DataItem (o relogio
 * recebe o ultimo estado mesmo se abrir depois) e recebe as acoes do relogio como mensagens.
 * Sem relogio pareado (ou sem Google Play Services), tudo vira no-op.
 */
class PonteRelogio(context: Context) {

    private val app = context.applicationContext
    private val dados by lazy { Wearable.getDataClient(app) }
    private val mensagens by lazy { Wearable.getMessageClient(app) }

    private val _comandos = MutableSharedFlow<ComandoRelogio>(extraBufferCapacity = 16)
    /** Acoes vindas do relogio; a tela do treino aplica enquanto a sessao estiver aberta. */
    val comandos: SharedFlow<ComandoRelogio> = _comandos.asSharedFlow()

    private val _batimentos = MutableSharedFlow<LoteFc>(extraBufferCapacity = 16)
    /** RF13 — Batimentos lidos no relogio durante o treino. */
    val batimentos: SharedFlow<LoteFc> = _batimentos.asSharedFlow()

    private var ultimo: String? = null

    private val ouvinte = MessageClient.OnMessageReceivedListener { evento ->
        when (evento.path) {
            ProtocoloRelogio.CAMINHO_COMANDO -> ProtocoloRelogio.comando(evento.data)?.let { _comandos.tryEmit(it) }
            ProtocoloRelogio.CAMINHO_FC -> ProtocoloRelogio.lote(evento.data)?.let { _batimentos.tryEmit(it) }
        }
    }

    fun iniciar() {
        runCatching { mensagens.addListener(ouvinte) }
            .onFailure { Log.w(TAG, "Relogio indisponivel", it) }
    }

    /** Publica o estado (so se mudou). */
    fun publicar(estado: EstadoRelogio) {
        val texto = ProtocoloRelogio.codificar(estado)
        if (texto == ultimo) return
        ultimo = texto
        runCatching {
            val pedido = PutDataMapRequest.create(ProtocoloRelogio.CAMINHO_ESTADO).apply {
                dataMap.putString(ProtocoloRelogio.CHAVE_JSON, texto)
            }.asPutDataRequest().setUrgent()
            dados.putDataItem(pedido).addOnFailureListener { Log.w(TAG, "Falha ao publicar no relogio", it) }
        }.onFailure { Log.w(TAG, "Relogio indisponivel", it) }
    }

    private var ultimoDoDia: String? = null

    /** Treino do dia da ficha, para o Tile e a tela do relogio sem treino (nulo = sem ficha). */
    fun publicarDoDia(doDia: TreinoDoDiaRelogio?) {
        val texto = ProtocoloRelogio.codificar(doDia)
        if (texto == ultimoDoDia) return
        ultimoDoDia = texto
        runCatching {
            val pedido = PutDataMapRequest.create(ProtocoloRelogio.CAMINHO_DO_DIA).apply {
                dataMap.putString(ProtocoloRelogio.CHAVE_JSON, texto)
            }.asPutDataRequest()
            dados.putDataItem(pedido).addOnFailureListener { Log.w(TAG, "Falha ao publicar no relogio", it) }
        }.onFailure { Log.w(TAG, "Relogio indisponivel", it) }
    }

    private companion object {
        const val TAG = "PonteRelogio"
    }
}
