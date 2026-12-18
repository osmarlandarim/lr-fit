package app.lrfit.android.descanso

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import app.lrfit.android.LrFitApp
import app.lrfit.android.MainActivity
import app.lrfit.android.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * RF05 / RF06 — Notificacao fixa enquanto ha treino em andamento: tempo de treino e contagem do
 * descanso com +15s e Pular. Toca os avisos ([Avisos]: bipe e/ou vibracao, como escolhido no
 * Perfil) do fim do descanso, da serie cronometrada e das fases do circuito, mesmo com a tela
 * bloqueada.
 *
 * Tipo "specialUse": o cronometro precisa rodar com a tela desligada. Quando a frequencia cardiaca
 * entrar (Fase 2), o tipo passa a ser "health".
 */
class TreinoService : Service() {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cronometro get() = (application as LrFitApp).cronometro
    private val avisos get() = (application as LrFitApp).avisos
    private var observando = false
    private var alarme: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        criarCanais(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACAO_MAIS_15 -> cronometro.ajustarDescanso(15)
            ACAO_PULAR -> cronometro.encerrarDescanso()
        }
        val treino = cronometro.estado.value
        if (treino == null) {
            pararServico()
            return START_NOT_STICKY
        }
        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(this, ID_FIXA, notificacaoFixa(treino), tipo)
        if (!observando) observar()
        return START_NOT_STICKY
    }

    private fun observar() {
        observando = true
        escopo.launch {
            cronometro.estado.collect { treino ->
                if (treino == null) {
                    pararServico()
                } else {
                    notificar(ID_FIXA, notificacaoFixa(treino))
                }
            }
        }
        // Reagenda os avisos quando o descanso, a serie cronometrada ou o circuito mudam
        // (+15s, pular, pausa do circuito...).
        escopo.launch {
            cronometro.estado.map { t -> t?.let { Triple(it.descanso, it.esforco, it.circuito) } }
                .distinctUntilChanged()
                .collect { agenda ->
                    alarme?.cancel()
                    liberarWakeLock()
                    if (agenda != null) agendar(agenda.first, agenda.second, agenda.third)
                }
        }
    }

    /** Um aviso: quando, se e o longo (fim) ou um curto da contagem, e se e o fim do descanso. */
    private data class Aviso(val emMillis: Long, val longo: Boolean, val fimDescanso: Boolean = false)

    private fun agendar(descanso: Descanso?, esforco: Esforco?, circuito: CircuitoAtivo?) {
        val agora = System.currentTimeMillis()
        val lista = mutableListOf<Aviso>()
        fun contagem(fim: Long, totalS: Int, fimDescanso: Boolean) {
            if (totalS >= 6) (3 downTo 1).forEach { lista += Aviso(fim - it * 1000L, longo = false) }
            lista += Aviso(fim, longo = true, fimDescanso = fimDescanso)
        }
        descanso?.let { contagem(it.fimMillis, it.totalS, fimDescanso = true) }
        esforco?.let { contagem(it.fimMillis, it.totalS, fimDescanso = false) }
        if (circuito != null && circuito.pausadoEm == null) {
            val base = circuito.inicioMillis + circuito.pausaMs
            circuito.avisos.forEach { (ms, longo) -> lista += Aviso(base + ms, longo) }
        }
        val futuros = lista.filter { it.emMillis > agora }.sortedBy { it.emMillis }
        if (futuros.isEmpty()) return
        if (descanso != null) NotificationManagerCompat.from(this).cancel(ID_ALERTA)
        // Mantem a CPU acordada so ate o ultimo aviso, para ele sair na hora com a tela apagada.
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LrFit:avisos").apply {
            setReferenceCounted(false)
            acquire(futuros.last().emMillis - agora + 5_000)
        }
        alarme = escopo.launch {
            for (a in futuros) {
                delay(a.emMillis - System.currentTimeMillis())
                if (a.longo) avisos.longo() else avisos.curto()
                if (a.fimDescanso) {
                    alertarFim()
                    cronometro.estado.value?.let { notificar(ID_FIXA, notificacaoFixa(it)) }
                }
            }
            liberarWakeLock()
        }
    }

    /** Fim do descanso com o app fechado: notificacao (o som e a vibracao ja sairam pelos avisos). */
    private fun alertarFim() {
        val appAberto = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (appAberto) return
        val alerta = NotificationCompat.Builder(this, CANAL_ALERTA)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Descanso terminado")
            .setContentText(cronometro.estado.value?.descanso?.proximo?.let { "Próximo: $it" } ?: "Hora da próxima série")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(abrirApp())
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        notificar(ID_ALERTA, alerta)
    }

    private fun notificacaoFixa(treino: TreinoAtivo): Notification {
        val descanso = treino.descanso
        val esforco = treino.esforco
        val agora = System.currentTimeMillis()
        val b = NotificationCompat.Builder(this, CANAL_TREINO)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(abrirApp())
            .setUsesChronometer(true)
            .setShowWhen(true)
        when {
            esforco != null && esforco.fimMillis > agora -> b
                .setContentTitle("Série cronometrada · ${esforco.nome}")
                .setContentText("Ao terminar, a série é marcada e o descanso começa")
                .setWhen(esforco.fimMillis)
                .setChronometerCountDown(true)
            descanso != null && descanso.fimMillis > agora -> b
                .setContentTitle("Descanso · ${treino.treinoNome}")
                .setContentText(descanso.proximo?.let { "Próximo: $it" } ?: "Próxima série em seguida")
                .setWhen(descanso.fimMillis)
                .setChronometerCountDown(true)
                .addAction(0, "+15s", acao(ACAO_MAIS_15))
                .addAction(0, "Pular", acao(ACAO_PULAR))
            descanso != null -> b
                .setContentTitle("Descanso terminado")
                .setContentText(descanso.proximo?.let { "Próximo: $it" } ?: "Hora da próxima série")
                .setUsesChronometer(false)
                .setShowWhen(false)
                .addAction(0, "OK", acao(ACAO_PULAR))
            else -> b
                .setContentTitle("${treino.treinoNome} em andamento")
                .setContentText("Toque para voltar ao treino")
                .setWhen(treino.inicioMillis)
                .setChronometerCountDown(false)
        }
        return b.build()
    }

    private fun notificar(id: Int, notificacao: Notification) {
        val permitido = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (permitido) NotificationManagerCompat.from(this).notify(id, notificacao)
    }

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun acao(acao: String): PendingIntent = PendingIntent.getService(
        this, acao.hashCode(),
        Intent(this, TreinoService::class.java).setAction(acao),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun pararServico() {
        alarme?.cancel()
        liberarWakeLock()
        NotificationManagerCompat.from(this).cancel(ID_ALERTA)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun liberarWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        escopo.cancel()
        liberarWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val CANAL_TREINO = "treino_em_andamento"
        /** Silencioso: o som e a vibracao saem pelos [Avisos] (escolha no Perfil). */
        private const val CANAL_ALERTA = "fim_do_descanso_aviso"
        private const val CANAL_ALERTA_ANTIGO = "fim_do_descanso"
        private const val ID_FIXA = 1
        private const val ID_ALERTA = 2
        private const val ACAO_MAIS_15 = "app.lrfit.descanso.MAIS_15"
        private const val ACAO_PULAR = "app.lrfit.descanso.PULAR"

        /** Chamado com o app aberto, ao iniciar ou retomar um treino. */
        fun iniciar(contexto: Context) {
            ContextCompat.startForegroundService(contexto, Intent(contexto, TreinoService::class.java))
        }

        private fun criarCanais(contexto: Context) {
            val nm = contexto.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CANAL_TREINO, "Treino em andamento", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Tempo de treino e contagem do descanso"
                    setShowBadge(false)
                },
            )
            nm.deleteNotificationChannel(CANAL_ALERTA_ANTIGO)
            nm.createNotificationChannel(
                NotificationChannel(CANAL_ALERTA, "Fim do descanso", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Mostra quando o descanso entre séries termina (o aviso sonoro é escolhido no Perfil)"
                    enableVibration(false)
                    setSound(null, null)
                },
            )
        }
    }
}
