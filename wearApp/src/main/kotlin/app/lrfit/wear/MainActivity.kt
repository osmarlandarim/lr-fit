package app.lrfit.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.ProtocoloRelogio
import app.lrfit.shared.relogio.TreinoDoDiaRelogio
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable

/**
 * Relogio: mostra o treino em andamento no celular e devolve as series marcadas no pulso.
 * O celular grava tudo; sem treino aberto la, o relogio so avisa.
 * Com treino aberto, liga o [ServicoTreino] (batimentos, descanso com a tela apagada, mostrador).
 */
class MainActivity : ComponentActivity(), DataClient.OnDataChangedListener {

    private var estado by mutableStateOf(EstadoRelogio())
    private var doDia by mutableStateOf<TreinoDoDiaRelogio?>(null)

    /** "Marcar série" enviado e o celular ainda nao mandou o treino atualizado. */
    private var semResposta by mutableStateOf<String?>(null)
    private val esperas = android.os.Handler(android.os.Looper.getMainLooper())
    private val dados by lazy { Wearable.getDataClient(this) }
    private var pediuPermissoes = false

    private val pedirPermissoes = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Com ou sem o sensor, o servico roda (sem ele, so cuida do descanso e do mostrador).
        if (estado.ativo) ServicoTreino.iniciar(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val bpm by ServicoTreino.bpm.collectAsState()
            TelaRelogio(
                estado = estado.copy(aviso = estado.aviso ?: semResposta),
                doDia = doDia,
                bpm = bpm,
                aoComando = ::enviar,
                aoFimDescanso = ::fimDescansoNaTela,
                aoTrocarFase = ::trocaDeFaseNaTela,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        visivel = true
        dados.addListener(this)
        // O ultimo estado publicado pelo celular (o relogio pode abrir com o treino ja em andamento).
        dados.dataItems.addOnSuccessListener { itens ->
            itens.forEach { aplicar(it) }
            itens.release()
        }
    }

    override fun onPause() {
        visivel = false
        dados.removeListener(this)
        super.onPause()
    }

    override fun onDataChanged(eventos: DataEventBuffer) {
        eventos.forEach { e ->
            if (e.type == DataEvent.TYPE_CHANGED) aplicar(e.dataItem)
        }
    }

    private fun aplicar(item: DataItem) {
        val json = DataMapItem.fromDataItem(item).dataMap.getString(ProtocoloRelogio.CHAVE_JSON)
        when (item.uri.path) {
            ProtocoloRelogio.CAMINHO_ESTADO -> {
                estado = ProtocoloRelogio.estado(json ?: return)
                // O celular respondeu (o estado novo chegou).
                esperas.removeCallbacksAndMessages(null)
                semResposta = null
                if (estado.ativo) ligarServico()
            }
            ProtocoloRelogio.CAMINHO_DO_DIA -> doDia = ProtocoloRelogio.doDia(json)
        }
    }

    private fun ligarServico() {
        if (ServicoTreino.rodando.value) return
        val faltam = listOf(ServicoTreino.PERMISSAO_FC, Manifest.permission.POST_NOTIFICATIONS)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (faltam.isNotEmpty() && !pediuPermissoes) {
            pediuPermissoes = true
            pedirPermissoes.launch(faltam.toTypedArray())
            return
        }
        runCatching { ServicoTreino.iniciar(this) }.onFailure { Log.w("LrFitRelogio", "Servico nao iniciou", it) }
    }

    private fun enviar(comando: ComandoRelogio) {
        val bytes = ProtocoloRelogio.codificar(comando)
        val mensagens = Wearable.getMessageClient(this)
        // Marcar sempre muda o treino no celular: sem resposta em alguns segundos, avisa no pulso.
        val esperaResposta = comando is ComandoRelogio.Marcar || comando is ComandoRelogio.Desmarcar
        if (esperaResposta) {
            semResposta = null
            esperas.removeCallbacksAndMessages(null)
            esperas.postDelayed({ semResposta = SEM_RESPOSTA }, ESPERA_MS)
        }
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nos ->
                if (nos.isEmpty() && esperaResposta) {
                    esperas.removeCallbacksAndMessages(null)
                    semResposta = SEM_CELULAR
                }
                nos.forEach { mensagens.sendMessage(it.id, ProtocoloRelogio.CAMINHO_COMANDO, bytes) }
            }
            .addOnFailureListener {
                Log.w("LrFitRelogio", "Celular indisponivel", it)
                if (esperaResposta) {
                    esperas.removeCallbacksAndMessages(null)
                    semResposta = SEM_CELULAR
                }
            }
    }

    /** O servico ja vibra no fim do descanso; a tela so vibra se ele nao estiver rodando. */
    private fun fimDescansoNaTela() {
        if (!ServicoTreino.rodando.value) ServicoTreino.vibrar(this)
    }

    /** Circuito: o servico ja vibra nas trocas de fase; a tela so vibra se ele nao estiver rodando. */
    private fun trocaDeFaseNaTela() {
        if (!ServicoTreino.rodando.value) ServicoTreino.vibrar(this)
    }

    companion object {
        private const val ESPERA_MS = 6_000L
        private const val SEM_RESPOSTA = "O celular não respondeu. Abra o LR-FIT no celular e tente de novo."
        private const val SEM_CELULAR = "Celular desconectado do relógio."

        /** A tela esta aberta (o aviso de inicio do treino nao precisa aparecer). */
        @Volatile
        var visivel = false
            private set
    }
}
