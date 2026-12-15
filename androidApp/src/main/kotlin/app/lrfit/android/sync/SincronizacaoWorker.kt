package app.lrfit.android.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lrfit.android.LrFitApp
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Envia ao Supabase o treino gravado no aparelho. O WorkManager so roda com internet e tenta de
 * novo sozinho se falhar, mesmo com o app fechado.
 */
class SincronizacaoWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result = try {
        (applicationContext as LrFitApp).sincronizador.sincronizar()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Sincronização falhou; nova tentativa depois", e)
        Result.retry()
    }

    companion object {
        private const val TAG = "LrFitSync"
        private const val NOME = "sincronizar-treino"

        /** Pede uma sincronizacao. Varias chamadas seguidas viram uma so. */
        fun agendar(contexto: Context) {
            val pedido = OneTimeWorkRequestBuilder<SincronizacaoWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // REPLACE: uma mudanca nova reinicia o envio (que e idempotente) e nada fica para tras.
            WorkManager.getInstance(contexto).enqueueUniqueWork(NOME, ExistingWorkPolicy.REPLACE, pedido)
        }
    }
}
