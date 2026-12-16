package app.lrfit.android.ui.sessao

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.lrfit.shared.domain.SaidaAcademia
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * RF11 / RF12 — Enquanto a tela do treino esta aberta, compara a localizacao com a de onde o
 * treino comecou (a academia). Ao sair do raio, chama [aoSair] uma vez por treino.
 * Sem permissao de localizacao, nao faz nada.
 */
@Composable
fun VigiarSaidaDaAcademia(sessaoId: String, permitido: Boolean, aoSair: () -> Unit) {
    if (!permitido) return
    val contexto = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val sair by rememberUpdatedState(aoSair)
    LaunchedEffect(sessaoId) {
        val salvo = EstadoSaida(contexto)
        // So com o app aberto na tela do treino.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            leituras(contexto).collect { ponto ->
                val antes = salvo.ler(sessaoId)
                val depois = SaidaAcademia.registrar(antes, ponto)
                if (depois != antes) salvo.salvar(sessaoId, depois)
                if (depois.avisou && !antes.avisou) sair()
            }
        }
    }
}

@Composable
fun DialogoSaiuDaAcademia(aoFinalizar: () -> Unit, aoContinuar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoContinuar,
        title = { Text("Saiu da academia?") },
        text = { Text("Você está longe de onde começou o treino e ele ainda está aberto. Quer finalizar agora?") },
        confirmButton = { TextButton(onClick = aoFinalizar) { Text("Finalizar treino") } },
        dismissButton = { TextButton(onClick = aoContinuar) { Text("Continuar treinando") } },
    )
}

fun localizacaoPermitida(contexto: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
        ContextCompat.checkSelfPermission(contexto, it) == PackageManager.PERMISSION_GRANTED
    }

/** Leituras do GPS e da rede (Wi-Fi/antenas), a cada ~10 s. */
@SuppressLint("MissingPermission")
private fun leituras(contexto: Context): Flow<SaidaAcademia.Ponto> = callbackFlow {
    val lm = contexto.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    // Objeto com todos os metodos: antes do Android 11 a interface nao tinha implementacao padrao.
    val ouvinte = object : LocationListener {
        override fun onLocationChanged(local: Location) {
            val precisao = if (local.hasAccuracy()) local.accuracy.toDouble() else Double.MAX_VALUE
            trySend(SaidaAcademia.Ponto(local.latitude, local.longitude, precisao))
        }
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
    try {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            .forEach { lm.requestLocationUpdates(it, INTERVALO_MS, 0f, ouvinte, Looper.getMainLooper()) }
    } catch (e: SecurityException) {
        // Permissao retirada no meio do treino: segue sem vigiar.
    }
    awaitClose { lm.removeUpdates(ouvinte) }
}

private const val INTERVALO_MS = 10_000L

/**
 * Origem e contagem do treino atual, guardadas no aparelho para valerem mesmo se o app for
 * fechado no meio do treino. So o treino atual fica guardado; a conta ao sair apaga.
 */
internal class EstadoSaida(contexto: Context) {
    private val prefs = contexto.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    fun ler(sessaoId: String): SaidaAcademia.Estado {
        if (prefs.getString("sessao", null) != sessaoId) return SaidaAcademia.Estado()
        val origem = if (prefs.contains("lat")) {
            SaidaAcademia.Ponto(
                java.lang.Double.longBitsToDouble(prefs.getLong("lat", 0)),
                java.lang.Double.longBitsToDouble(prefs.getLong("lon", 0)),
                java.lang.Double.longBitsToDouble(prefs.getLong("precisao", 0)),
            )
        } else null
        return SaidaAcademia.Estado(origem, prefs.getInt("seguidas", 0), prefs.getBoolean("avisou", false))
    }

    fun salvar(sessaoId: String, e: SaidaAcademia.Estado) {
        prefs.edit().clear().apply {
            putString("sessao", sessaoId)
            e.origem?.let {
                putLong("lat", it.latitude.toRawBits())
                putLong("lon", it.longitude.toRawBits())
                putLong("precisao", it.precisaoM.toRawBits())
            }
            putInt("seguidas", e.seguidasFora)
            putBoolean("avisou", e.avisou)
        }.apply()
    }

    companion object {
        const val ARQUIVO = "saida_academia"
    }
}
