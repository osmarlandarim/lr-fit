package app.lrfit.android.ui.perfil

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow

/** Quando manter a tela do celular ligada. */
enum class ModoTelaLigada(val rotulo: String, val explicacao: String) {
    TREINO("Durante o treino", "Enquanto houver um treino em andamento, em qualquer tela do app."),
    SEMPRE("Sempre com o app aberto", "Gasta mais bateria."),
    NUNCA("Não manter", "A tela apaga no tempo normal do celular, também durante o treino."),
}

/** Preferencia da tela ligada; fica so no aparelho. */
class TelaLigada(contexto: Context) {
    private val prefs = contexto.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)
    private val _modo = MutableStateFlow(
        ModoTelaLigada.entries.firstOrNull { it.name == prefs.getString(CHAVE, null) } ?: ModoTelaLigada.TREINO,
    )
    val modo: StateFlow<ModoTelaLigada> = _modo.asStateFlow()

    /** Minutos sem tocar na tela ate deixar de mante-la ligada; 0 = sem limite. */
    private val _limiteMin = MutableStateFlow(prefs.getInt(CHAVE_LIMITE, 0).takeIf { it in LIMITES } ?: 0)
    val limiteMin: StateFlow<Int> = _limiteMin.asStateFlow()

    /** Momento do ultimo toque no app (relogio monotono). */
    private val _ultimoToque = MutableStateFlow(0L)
    val ultimoToque: StateFlow<Long> = _ultimoToque.asStateFlow()

    fun escolher(m: ModoTelaLigada) {
        prefs.edit().putString(CHAVE, m.name).apply()
        _modo.value = m
    }

    fun escolherLimite(min: Int) {
        val v = min.takeIf { it in LIMITES } ?: 0
        prefs.edit().putInt(CHAVE_LIMITE, v).apply()
        _limiteMin.value = v
    }

    fun tocou() {
        _ultimoToque.value = android.os.SystemClock.elapsedRealtime()
    }

    companion object {
        const val ARQUIVO = "tela_ligada"
        private const val CHAVE = "modo"
        private const val CHAVE_LIMITE = "limite_min"
        /** Opcoes do limite, em minutos; 0 = sem limite. */
        val LIMITES = listOf(0, 5, 10, 15, 30)

        fun textoLimite(min: Int) = if (min == 0) "Sem limite" else "$min min"
    }
}

/** Aplica a preferencia: liga ou nao o "manter tela ligada" da janela do app. */
@Composable
fun ManterTelaLigada(treinoEmAndamento: Boolean) {
    val telaLigada = (LocalContext.current.applicationContext as LrFitApp).telaLigada
    val modo by telaLigada.modo.collectAsStateWithLifecycle()
    val limiteMin by telaLigada.limiteMin.collectAsStateWithLifecycle()
    val ultimoToque by telaLigada.ultimoToque.collectAsStateWithLifecycle()
    val pedido = when (modo) {
        ModoTelaLigada.SEMPRE -> true
        ModoTelaLigada.TREINO -> treinoEmAndamento
        ModoTelaLigada.NUNCA -> false
    }
    // Com limite: passado o tempo sem tocar, a tela volta ao tempo normal do celular.
    // Um toque novo (ultimoToque muda) reinicia a contagem e volta a manter ligada.
    var expirou by androidx.compose.runtime.remember { mutableStateOf(false) }
    LaunchedEffect(pedido, limiteMin, ultimoToque) {
        expirou = false
        if (!pedido || limiteMin == 0) return@LaunchedEffect
        val desde = if (ultimoToque == 0L) android.os.SystemClock.elapsedRealtime() else ultimoToque
        val resta = limiteMin * 60_000L - (android.os.SystemClock.elapsedRealtime() - desde)
        if (resta > 0) delay(resta)
        expirou = true
    }
    val ligar = pedido && !expirou
    val view = LocalView.current
    DisposableEffect(ligar) {
        view.keepScreenOn = ligar
        onDispose { view.keepScreenOn = false }
    }
}

/** Perfil › Preferencias. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpcaoTelaLigada() {
    val telaLigada = (LocalContext.current.applicationContext as LrFitApp).telaLigada
    val modo by telaLigada.modo.collectAsStateWithLifecycle()
    val limiteMin by telaLigada.limiteMin.collectAsStateWithLifecycle()
    var aberto by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Manter a tela ligada") },
        supportingContent = {
            val texto = if (modo == ModoTelaLigada.NUNCA || limiteMin == 0) modo.rotulo
            else "${modo.rotulo} · até $limiteMin min sem tocar"
            Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = Modifier.clickable { aberto = true },
    )
    if (aberto) {
        AlertDialog(
            onDismissRequest = { aberto = false },
            title = { Text("Manter a tela ligada") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ModoTelaLigada.entries.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = m == modo, role = Role.RadioButton) { telaLigada.escolher(m) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = m == modo, onClick = null)
                            Column(Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
                                Text(m.rotulo)
                                Text(m.explicacao, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (modo != ModoTelaLigada.NUNCA) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text("Limite sem tocar na tela")
                        Text(
                            "Passado esse tempo sem nenhum toque, a tela apaga no tempo normal do celular. Um toque volta a manter ligada.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TelaLigada.LIMITES.forEach { min ->
                                FilterChip(
                                    selected = min == limiteMin,
                                    onClick = { telaLigada.escolherLimite(min) },
                                    label = { Text(TelaLigada.textoLimite(min)) },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { aberto = false }) { Text("OK") } },
        )
    }
}
