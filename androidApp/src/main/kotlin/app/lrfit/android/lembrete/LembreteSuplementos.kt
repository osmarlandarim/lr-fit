package app.lrfit.android.lembrete

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.lrfit.android.LrFitApp
import app.lrfit.android.MainActivity
import app.lrfit.android.R
import app.lrfit.shared.domain.FrequenciaSuplemento
import app.lrfit.shared.domain.Suplemento
import app.lrfit.shared.domain.Suplementos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Lembrete de cada suplemento no horario escolhido, nos dias em que ele esta previsto. A
 * notificacao tem o botao "Tomei", que marca sem abrir o app. Os de dia de treino nao tem
 * horario fixo: o lembrete deles aparece na tela do treino.
 */
object LembreteSuplementos {
    private const val TAG = "lembrete_suplemento"
    private const val CANAL = "lembrete_suplementos"
    private const val CHAVE_ID = "suplemento_id"
    private const val CHAVE_DATA = "data"
    const val ACAO_TOMEI = "app.lrfit.android.SUPLEMENTO_TOMEI"

    /** Reagenda todos (chamar fora da thread principal quando a lista ou as marcacoes mudam). */
    fun agendar(contexto: Context, suplementos: List<Suplemento>, tomadoHoje: (String) -> Boolean) {
        val wm = WorkManager.getInstance(contexto)
        val comLembrete = suplementos.filter { temLembrete(it) }
        val ids = comLembrete.map { it.id }.toSet()
        // Cancela os que deixaram de ter lembrete (ou foram apagados).
        wm.getWorkInfosByTag(TAG).get().forEach { info ->
            val id = info.tags.firstOrNull { it.startsWith("$TAG:") }?.removePrefix("$TAG:")
            if (id != null && id !in ids) wm.cancelUniqueWork(nome(id))
        }
        for (s in comLembrete) agendarUm(contexto, s, tomadoHoje(s.id), ExistingWorkPolicy.REPLACE)
    }

    /** [politica] APPEND_OR_REPLACE quando chamado de dentro do proprio aviso (nao cancela a si mesmo). */
    private fun agendarUm(contexto: Context, s: Suplemento, tomadoHoje: Boolean, politica: ExistingWorkPolicy) {
        val wm = WorkManager.getInstance(contexto)
        val agora = LocalDateTime.now()
        val alvo = proximo(s, agora, tomadoHoje)
        if (alvo == null) {
            if (politica == ExistingWorkPolicy.REPLACE) wm.cancelUniqueWork(nome(s.id))
            return
        }
        val espera = Duration.between(agora.atZone(ZoneId.systemDefault()), alvo.atZone(ZoneId.systemDefault()))
        val pedido = OneTimeWorkRequestBuilder<Aviso>()
            .setInitialDelay(espera)
            .setInputData(workDataOf(CHAVE_ID to s.id, CHAVE_DATA to alvo.toLocalDate().toString()))
            .addTag(TAG)
            .addTag("$TAG:${s.id}")
            .build()
        wm.enqueueUniqueWork(nome(s.id), politica, pedido)
    }

    fun cancelarTodos(contexto: Context) {
        WorkManager.getInstance(contexto).cancelAllWorkByTag(TAG)
        NotificationManagerCompat.from(contexto).cancelAll()
    }

    fun temLembrete(s: Suplemento) = s.ativo && s.lembrete && s.horario != null && s.frequencia != FrequenciaSuplemento.TREINO

    /** Proximo horario em que o suplemento esta previsto (hoje so se ainda nao passou e nao foi tomado). */
    fun proximo(s: Suplemento, agora: LocalDateTime, tomadoHoje: Boolean): LocalDateTime? {
        val hora = s.horario?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
        val hoje = agora.toLocalDate()
        for (i in 0..7) {
            val dia = hoje.plusDays(i.toLong())
            if (!Suplementos.previsto(s, dia.toEpochDay(), treinou = false)) continue
            if (i == 0 && (tomadoHoje || !dia.atTime(hora).isAfter(agora))) continue
            return dia.atTime(hora)
        }
        return null
    }

    private fun nome(id: String) = "$TAG-$id"
    private fun idNotificacao(id: String) = 5000 + (id.hashCode() and 0xFFF)

    class Aviso(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
        override suspend fun doWork(): Result {
            val ctx = applicationContext
            val app = ctx as LrFitApp
            val id = inputData.getString(CHAVE_ID) ?: return Result.success()
            val data = inputData.getString(CHAVE_DATA) ?: return Result.success()
            val repo = app.suplementos
            repo.abrir()
            val dados = repo.dados.value
            val s = dados.suplementos.firstOrNull { it.id == id }
            if (s != null && temLembrete(s) && data == LocalDate.now().toString() && !dados.tomado(id, data)) {
                notificar(ctx, s, data)
            }
            // Agenda o proximo dia.
            if (s != null && temLembrete(s)) agendarUm(ctx, s, tomadoHoje = true, ExistingWorkPolicy.APPEND_OR_REPLACE)
            return Result.success()
        }
    }

    private fun notificar(ctx: Context, s: Suplemento, data: String) {
        val permitido = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!permitido) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Lembretes de suplementos", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val idNotif = idNotificacao(s.id)
        val abrir = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val tomei = PendingIntent.getBroadcast(
            ctx, idNotif,
            Intent(ctx, ReceptorTomei::class.java).setAction(ACAO_TOMEI)
                .putExtra(CHAVE_ID, s.id).putExtra(CHAVE_DATA, data).putExtra("notificacao", idNotif),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dose = Suplementos.textoDose(s.dose, s.unidade)
        val aviso = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Hora do suplemento: ${s.nome}")
            .setContentText(if (dose.isNotEmpty()) "$dose · toque em Tomei para marcar." else "Toque em Tomei para marcar.")
            .setContentIntent(abrir)
            .addAction(0, "Tomei", tomei)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(idNotif, aviso)
        } catch (_: SecurityException) {
        }
    }

    /** Botao "Tomei" da notificacao: marca no aparelho (e envia quando houver internet). */
    class ReceptorTomei : BroadcastReceiver() {
        override fun onReceive(contexto: Context, intent: Intent) {
            val id = intent.getStringExtra(CHAVE_ID) ?: return
            val data = intent.getStringExtra(CHAVE_DATA) ?: return
            NotificationManagerCompat.from(contexto).cancel(intent.getIntExtra("notificacao", 0))
            val pendente = goAsync()
            val app = contexto.applicationContext as LrFitApp
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    app.suplementos.abrir()
                    app.suplementos.marcar(id, data, true)
                } finally {
                    pendente.finish()
                }
            }
        }
    }
}
