package app.lrfit.android.lembrete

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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.lrfit.android.MainActivity
import app.lrfit.android.R
import app.lrfit.shared.domain.LembreteMedidas
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * RF15 — Lembrete para registrar as medidas a cada N semanas. A escolha fica so no aparelho.
 * O Inicio mostra um cartao quando vence; a notificacao sai as 9h do dia do vencimento
 * (uma vez por vencimento, so depois do primeiro registro).
 */
class LembreteMedidasAparelho(private val context: Context) {

    private val prefs = context.getSharedPreferences("lembrete_medidas", Context.MODE_PRIVATE)

    private val _semanas = MutableStateFlow(prefs.getInt(CHAVE_SEMANAS, 0))
    val semanas: StateFlow<Int> = _semanas.asStateFlow()

    private val _adiadoAte = MutableStateFlow(prefs.getLong(CHAVE_ADIADO, -1).takeIf { it >= 0 })
    val adiadoAte: StateFlow<Long?> = _adiadoAte.asStateFlow()

    fun escolher(semanas: Int, ultimaData: String?) {
        prefs.edit().putInt(CHAVE_SEMANAS, semanas).remove(CHAVE_ADIADO).apply()
        _semanas.value = semanas
        _adiadoAte.value = null
        agendar(ultimaData)
    }

    /** "Depois": esconde o cartao do Inicio por [dias] dias. */
    fun adiar(dias: Int = 3) {
        val ate = LocalDate.now().toEpochDay() + dias - 1
        prefs.edit().putLong(CHAVE_ADIADO, ate).apply()
        _adiadoAte.value = ate
    }

    /** Reagenda a notificacao a partir do registro mais recente (chamar quando as medidas mudam). */
    fun agendar(ultimaData: String?) {
        val wm = WorkManager.getInstance(context)
        val ultima = ultimaData?.let { LocalDate.parse(it).toEpochDay() }
        val hoje = LocalDate.now().toEpochDay()
        val vence = LembreteMedidas.vencimento(ultima, _semanas.value, hoje)
        if (vence == null || ultima == null || vence <= prefs.getLong(CHAVE_NOTIFICADO, -1)) {
            wm.cancelUniqueWork(NOME)
            return
        }
        val agora = LocalDateTime.now()
        var alvo = LocalDate.ofEpochDay(vence).atTime(HORA, 0)
        // Ja venceu: avisa na proxima vez que forem 9h (o cartao do Inicio cobre o dia de hoje).
        if (alvo.isBefore(agora)) alvo = if (agora.hour < HORA) agora.toLocalDate().atTime(HORA, 0) else agora.toLocalDate().plusDays(1).atTime(HORA, 0)
        val espera = Duration.between(agora.atZone(ZoneId.systemDefault()), alvo.atZone(ZoneId.systemDefault()))
        val pedido = OneTimeWorkRequestBuilder<Aviso>()
            .setInitialDelay(espera)
            .setInputData(workDataOf(CHAVE_VENCE to vence))
            .build()
        wm.enqueueUniqueWork(NOME, ExistingWorkPolicy.REPLACE, pedido)
    }

    class Aviso(contexto: Context, params: WorkerParameters) : Worker(contexto, params) {
        override fun doWork(): Result {
            val ctx = applicationContext
            val prefs = ctx.getSharedPreferences("lembrete_medidas", Context.MODE_PRIVATE)
            if (prefs.getInt(CHAVE_SEMANAS, 0) <= 0) return Result.success()
            prefs.edit().putLong(CHAVE_NOTIFICADO, inputData.getLong(CHAVE_VENCE, -1)).apply()
            val permitido = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!permitido) return Result.success()
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CANAL, "Lembretes de medidas", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val abrir = PendingIntent.getActivity(
                ctx,
                0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val aviso = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Hora de registrar suas medidas")
                .setContentText("Meça do mesmo jeito da última vez e registre em Perfil › Medidas.")
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(ctx).notify(ID_AVISO, aviso)
            } catch (_: SecurityException) {
            }
            return Result.success()
        }
    }

    private companion object {
        const val NOME = "lembrete_medidas"
        const val CANAL = "lembrete_medidas"
        const val ID_AVISO = 4101
        const val HORA = 9
        const val CHAVE_SEMANAS = "semanas"
        const val CHAVE_ADIADO = "adiado_ate"
        const val CHAVE_NOTIFICADO = "notificado_vencimento"
        const val CHAVE_VENCE = "vence"
    }
}
