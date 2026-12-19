package app.lrfit.android.ui.perfil

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Trava opcional das fotos de progresso: pede digital, rosto ou o bloqueio de tela do celular.
 * Depois de liberada, vale ate o app ficar mais de [TOLERANCIA_MS] fora da tela.
 * A preferencia fica so no aparelho.
 */
class TravaFotos(contexto: Context) {
    private val prefs = contexto.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)
    private val _ativa = MutableStateFlow(prefs.getBoolean(CHAVE, false))
    val ativa: StateFlow<Boolean> = _ativa.asStateFlow()
    private val _liberada = MutableStateFlow(false)
    val liberada: StateFlow<Boolean> = _liberada.asStateFlow()
    private var saiuEm = 0L

    fun ativar(v: Boolean) {
        prefs.edit().putBoolean(CHAVE, v).apply()
        _ativa.value = v
    }

    fun liberar() {
        _liberada.value = true
    }

    /** O app saiu da tela (outro app, tela apagada). */
    fun appSaiu() {
        saiuEm = SystemClock.elapsedRealtime()
    }

    /** O app voltou: passado o tempo de tolerancia, as fotos travam de novo. */
    fun appVoltou() {
        if (saiuEm != 0L && SystemClock.elapsedRealtime() - saiuEm > TOLERANCIA_MS) _liberada.value = false
        saiuEm = 0L
    }

    companion object {
        const val ARQUIVO = "trava_fotos"
        private const val CHAVE = "ativa"
        const val TOLERANCIA_MS = 60_000L
    }
}

private const val AUTENTICADORES = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** O celular tem digital, rosto ou bloqueio de tela cadastrado. */
fun podeAutenticar(contexto: Context): Boolean =
    BiometricManager.from(contexto).canAuthenticate(AUTENTICADORES) == BiometricManager.BIOMETRIC_SUCCESS

private tailrec fun Context.fragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.fragmentActivity()
    else -> null
}

/** Abre a confirmacao do sistema. [aoFalhar] recebe null quando a usuaria so cancelou. */
fun pedirConfirmacao(contexto: Context, titulo: String, aoOk: () -> Unit, aoFalhar: (String?) -> Unit = {}) {
    val atividade = contexto.fragmentActivity() ?: return aoFalhar("Não foi possível pedir a confirmação.")
    val prompt = BiometricPrompt(
        atividade,
        ContextCompat.getMainExecutor(atividade),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = aoOk()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelou = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                aoFalhar(if (cancelou) null else errString.toString())
            }
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(titulo)
            .setSubtitle("Use a digital, o rosto ou o bloqueio de tela do celular")
            .setAllowedAuthenticators(AUTENTICADORES)
            .build(),
    )
}

/**
 * Mostra [conteudo] so com as fotos liberadas. Sem trava ativa, ou sem nenhum bloqueio
 * cadastrado no celular (nao ha como confirmar), mostra direto.
 */
@Composable
fun ComTravaFotos(aoVoltar: () -> Unit, conteudo: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val trava = (contexto.applicationContext as LrFitApp).travaFotos
    val ativa by trava.ativa.collectAsStateWithLifecycle()
    val liberada by trava.liberada.collectAsStateWithLifecycle()
    if (!ativa || liberada || !podeAutenticar(contexto)) {
        conteudo()
        return
    }
    BackHandler(onBack = aoVoltar)
    var erro by remember { mutableStateOf<String?>(null) }
    val pedir = { pedirConfirmacao(contexto, "Fotos de progresso", aoOk = trava::liberar, aoFalhar = { erro = it }) }
    LaunchedEffect(Unit) { pedir() }
    Surface(Modifier.fillMaxSize()) { Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Fotos protegidas", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Confirme que é você para ver as fotos de progresso.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        erro?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        Button(onClick = { erro = null; pedir() }) { Text("Desbloquear") }
        TextButton(onClick = aoVoltar) { Text("Voltar") }
    } }
}

/** Perfil › Preferencias: liga ou desliga a trava (as duas coisas pedem confirmacao). */
@Composable
fun OpcaoTravaFotos() {
    val contexto = LocalContext.current
    val trava = (contexto.applicationContext as LrFitApp).travaFotos
    val ativa by trava.ativa.collectAsStateWithLifecycle()
    var aviso by remember { mutableStateOf<String?>(null) }
    val alternar = {
        if (!podeAutenticar(contexto)) {
            aviso = "Cadastre uma digital ou um bloqueio de tela nas configurações do celular para usar esta opção."
        } else {
            val ligar = !ativa
            pedirConfirmacao(
                contexto,
                if (ligar) "Proteger as fotos de progresso" else "Desligar a proteção das fotos",
                aoOk = { trava.ativar(ligar); trava.liberar() },
                aoFalhar = { aviso = it },
            )
        }
    }
    ListItem(
        headlineContent = { Text("Pedir digital para as fotos") },
        supportingContent = {
            Text(
                if (ativa) "Fotos de progresso só abrem com digital, rosto ou bloqueio de tela"
                else "Fotos de progresso abrem direto",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Switch(checked = ativa, onCheckedChange = null) },
        modifier = Modifier.clickable { alternar() },
    )
    aviso?.let {
        AlertDialog(
            onDismissRequest = { aviso = null },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { aviso = null }) { Text("OK") } },
        )
    }
}
