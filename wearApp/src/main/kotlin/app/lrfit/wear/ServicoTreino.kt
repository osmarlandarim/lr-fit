package app.lrfit.wear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.LoteFc
import app.lrfit.shared.domain.Circuito
import app.lrfit.shared.relogio.CircuitoRelogio
import app.lrfit.shared.relogio.ProtocoloRelogio
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Treino em andamento no relogio (servico em primeiro plano, roda com a tela apagada):
 * - RF13: le a frequencia cardiaca (Health Services) e manda ao celular a cada [ENVIO_MS];
 * - vibra no fim do descanso;
 * - mostra o treino no mostrador (Ongoing Activity); um toque abre o app.
 * Termina sozinho quando o celular avisa que o treino acabou.
 */
class ServicoTreino : Service(), DataClient.OnDataChangedListener {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dados by lazy { Wearable.getDataClient(this) }
    private val exercicio by lazy { HealthServices.getClient(this).exerciseClient }

    private var estado = EstadoRelogio()
    private var iniciado = false
    private var lendoFc = false
    private var alarme: Job? = null
    private var alarmeFim: Long? = null
    private val pendentes = mutableListOf<AmostraFc>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!iniciado) {
            iniciado = true
            criarCanal(this)
            entrarEmPrimeiroPlano()
            _rodando.value = true
            dados.addListener(this)
            dados.dataItems.addOnSuccessListener { itens ->
                itens.forEach { if (it.uri.path == ProtocoloRelogio.CAMINHO_ESTADO) aplicar(DataMapItem.fromDataItem(it).dataMap.getString(ProtocoloRelogio.CHAVE_JSON)) }
                itens.release()
            }
            escopo.launch { enviarPeriodicamente() }
        }
        return START_STICKY
    }

    override fun onDataChanged(eventos: DataEventBuffer) {
        eventos.forEach { e ->
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == ProtocoloRelogio.CAMINHO_ESTADO) {
                aplicar(DataMapItem.fromDataItem(e.dataItem).dataMap.getString(ProtocoloRelogio.CHAVE_JSON))
            }
        }
    }

    private fun aplicar(json: String?) {
        val novo = ProtocoloRelogio.estado(json ?: return)
        if (!novo.ativo) {
            // Treino finalizado ou cancelado no celular.
            parar()
            return
        }
        val mudouTreino = novo.inicioMillis != estado.inicioMillis
        estado = novo
        if (mudouTreino) {
            pendentes.clear()
            atualizarMostrador()
            iniciarFc()
        }
        agendarFimDescanso(novo.descansoFimMillis)
        agendarCircuito(novo.circuito)
    }

    // --- Circuito (funcional, etapa 2) ------------------------------------------------------

    private var vibracoesCircuito: Job? = null
    private var circuitoAgendado: CircuitoRelogio? = null

    /**
     * Vibra nas trocas de fase (longo) e nos 3 ultimos segundos (curto), tambem com a tela
     * apagada. Pausa, encerramento ou outro circuito cancelam e reagendam.
     */
    private fun agendarCircuito(c: CircuitoRelogio?) {
        val ativo = c?.takeIf { !it.encerrado && it.pausadoEm == null }
        if (ativo == circuitoAgendado) return
        circuitoAgendado = ativo
        vibracoesCircuito?.cancel()
        if (ativo == null) return
        val fases = Circuito.fases(ativo.config, ativo.participantes.size)
        val decorrido = ativo.decorridoMs(System.currentTimeMillis())
        val avisos = Circuito.avisos(fases).filter { it.first > decorrido }
        if (avisos.isEmpty()) return
        val total = avisos.last().first - decorrido
        val trava = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LrFit:circuito")
            .apply { acquire(total.coerceAtMost(MAX_CIRCUITO_MS) + 5_000) }
        vibracoesCircuito = escopo.launch {
            try {
                for ((quando, longo) in avisos) {
                    val espera = ativo.inicioMillis + quando - System.currentTimeMillis()
                    if (espera > 0) delay(espera)
                    if (longo) vibrar(this@ServicoTreino) else vibrarCurto(this@ServicoTreino)
                }
                delay(2_000)
            } finally {
                if (trava.isHeld) trava.release()
            }
        }
    }

    // --- Mostrador (Ongoing Activity) -------------------------------------------------------

    private fun notificacao(): NotificationCompat.Builder {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_treino)
            .setContentTitle(estado.treinoNome.ifBlank { "Treino" })
            .setContentText("Treino em andamento")
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(abrir)
    }

    private fun entrarEmPrimeiroPlano() {
        val tipo = if (permissaoFc(this)) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        ServiceCompat.startForeground(this, ID_NOTIFICACAO, comOngoing(notificacao()).build(), tipo)
    }

    private fun atualizarMostrador() {
        runCatching {
            getSystemService(NotificationManager::class.java).notify(ID_NOTIFICACAO, comOngoing(notificacao()).build())
        }
    }

    /** Icone e tempo de treino no mostrador do relogio. */
    private fun comOngoing(builder: NotificationCompat.Builder): NotificationCompat.Builder {
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val status = Status.Builder()
            .addTemplate("#tempo#")
            .addPart("tempo", Status.StopwatchPart(SystemClock.elapsedRealtime() - (System.currentTimeMillis() - estado.inicioMillis).coerceAtLeast(0)))
            .build()
        OngoingActivity.Builder(applicationContext, ID_NOTIFICACAO, builder)
            .setStaticIcon(R.drawable.ic_treino)
            .setTouchIntent(abrir)
            .setStatus(status)
            .build()
            .apply(applicationContext)
        return builder
    }

    // --- Descanso -------------------------------------------------------------------------

    private fun agendarFimDescanso(fim: Long?) {
        if (fim == alarmeFim) return
        alarmeFim = fim
        alarme?.cancel()
        if (fim == null) return
        val espera = fim - System.currentTimeMillis()
        if (espera <= 0) return
        // Com a tela apagada o processador dorme e o delay para de contar: segura o processador
        // acordado so ate o fim do descanso (com folga e limite).
        val trava = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LrFit:descanso")
            .apply { acquire(espera.coerceAtMost(MAX_DESCANSO_MS) + 5_000) }
        alarme = escopo.launch {
            try {
                delay(espera)
                vibrar(this@ServicoTreino)
                delay(2_000) // a vibracao termina antes de soltar o processador
            } finally {
                if (trava.isHeld) trava.release()
            }
        }
    }

    // --- RF13: frequencia cardiaca ----------------------------------------------------------

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val inicioBoot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
            val leituras = update.latestMetrics.getData(DataType.HEART_RATE_BPM)
            for (p in leituras) {
                val bpm = p.value.toInt()
                if (bpm <= 0) continue
                pendentes += AmostraFc(p.getTimeInstant(inicioBoot).toEpochMilli(), bpm)
                _bpm.value = bpm
            }
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
        override fun onRegistered() = Unit
        override fun onRegistrationFailed(throwable: Throwable) {
            Log.w(TAG, "Health Services indisponivel", throwable)
        }
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) = Unit
    }

    private fun iniciarFc() {
        if (lendoFc || !permissaoFc(this)) return
        lendoFc = true
        escopo.launch {
            try {
                val capacidades = exercicio.getCapabilitiesAsync().await()
                val tipo = listOf(ExerciseType.WEIGHTLIFTING, ExerciseType.WORKOUT)
                    .firstOrNull { it in capacidades.supportedExerciseTypes } ?: ExerciseType.WORKOUT
                exercicio.setUpdateCallback(callback)
                val config = ExerciseConfig.builder(tipo)
                    .setDataTypes(setOf(DataType.HEART_RATE_BPM))
                    .setIsAutoPauseAndResumeEnabled(false)
                    .setIsGpsEnabled(false)
                    .build()
                exercicio.startExerciseAsync(config).await()
            } catch (e: Exception) {
                lendoFc = false
                Log.w(TAG, "Nao foi possivel ler a frequencia cardiaca", e)
            }
        }
    }

    private suspend fun encerrarFc() {
        if (!lendoFc) return
        lendoFc = false
        runCatching { exercicio.endExerciseAsync().await() }
        runCatching { exercicio.clearUpdateCallbackAsync(callback).await() }
    }

    private suspend fun enviarPeriodicamente() {
        while (true) {
            delay(ENVIO_MS)
            enviarPendentes()
        }
    }

    private suspend fun enviarPendentes() {
        if (pendentes.isEmpty() || !estado.ativo) return
        val lote = LoteFc(estado.inicioMillis, pendentes.toList())
        try {
            val nos = Wearable.getNodeClient(this).connectedNodes.await()
            if (nos.isEmpty()) return // Sem celular por perto: tenta no proximo envio.
            val mensagens = Wearable.getMessageClient(this)
            nos.forEach { mensagens.sendMessage(it.id, ProtocoloRelogio.CAMINHO_FC, ProtocoloRelogio.codificar(lote)).await() }
            pendentes.removeAll(lote.amostras.toSet())
        } catch (e: Exception) {
            Log.w(TAG, "Batimentos nao enviados; tenta de novo", e)
        }
    }

    private fun parar() {
        escopo.launch {
            withContext(NonCancellable) {
                enviarPendentes()
                encerrarFc()
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        dados.removeListener(this)
        _rodando.value = false
        _bpm.value = null
        escopo.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ServicoTreino"
        private const val CANAL = "treino"
        private const val ID_NOTIFICACAO = 1
        private const val ENVIO_MS = 10_000L
        private const val MAX_DESCANSO_MS = 15 * 60_000L
        private const val MAX_CIRCUITO_MS = 90 * 60_000L

        private val _rodando = MutableStateFlow(false)
        /** O servico esta cuidando do descanso (a tela nao precisa vibrar). */
        val rodando: StateFlow<Boolean> = _rodando.asStateFlow()

        private val _bpm = MutableStateFlow<Int?>(null)
        /** Ultima frequencia cardiaca lida (nulo sem leitura). */
        val bpm: StateFlow<Int?> = _bpm.asStateFlow()

        fun iniciar(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ServicoTreino::class.java))
        }

        /** Permissao do sensor: BODY_SENSORS ate o Wear OS 5; READ_HEART_RATE a partir do Wear OS 6. */
        val PERMISSAO_FC: String =
            if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS

        fun permissaoFc(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, PERMISSAO_FC) == PackageManager.PERMISSION_GRANTED

        fun criarCanal(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CANAL, "Treino em andamento", NotificationManager.IMPORTANCE_LOW))
        }

        /** Toque curto (contagem dos 3 ultimos segundos do circuito). */
        fun vibrarCurto(context: Context) = vibrar(context, VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))

        fun vibrar(context: Context, padrao: VibrationEffect = VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1)) {
            val vibrador = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            // Como alarme: vibra com a tela apagada e no modo de economia do relogio.
            if (Build.VERSION.SDK_INT >= 33) {
                vibrador.vibrate(padrao, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrador.vibrate(padrao, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            }
        }
    }
}
