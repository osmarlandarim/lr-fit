package app.lrfit.android.ui.perfil

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opcoes da tela do treino; ficam so no aparelho e vem desligadas. */
class PreferenciasTreino(contexto: Context) {
    private val prefs = contexto.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    /** Ao terminar todas as series de um exercicio, a lista rola sozinha ate o proximo com series a fazer. */
    private val _rolagemInteligente = MutableStateFlow(prefs.getBoolean(CHAVE_ROLAGEM, false))
    val rolagemInteligente: StateFlow<Boolean> = _rolagemInteligente.asStateFlow()

    /** Ao bater um recorde pessoal numa serie, mostra uma comemoracao na hora. */
    private val _recordeAoVivo = MutableStateFlow(prefs.getBoolean(CHAVE_RECORDE, false))
    val recordeAoVivo: StateFlow<Boolean> = _recordeAoVivo.asStateFlow()

    fun rolagemInteligente(ligar: Boolean) {
        prefs.edit().putBoolean(CHAVE_ROLAGEM, ligar).apply()
        _rolagemInteligente.value = ligar
    }

    fun recordeAoVivo(ligar: Boolean) {
        prefs.edit().putBoolean(CHAVE_RECORDE, ligar).apply()
        _recordeAoVivo.value = ligar
    }

    companion object {
        const val ARQUIVO = "preferencias_treino"
        private const val CHAVE_ROLAGEM = "rolagem_inteligente"
        private const val CHAVE_RECORDE = "recorde_ao_vivo"
    }
}

/** Perfil › Preferencias › Rolagem inteligente. */
@Composable
fun OpcaoRolagemInteligente() {
    val prefs = (LocalContext.current.applicationContext as LrFitApp).preferenciasTreino
    val ligada by prefs.rolagemInteligente.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text("Rolagem inteligente") },
        supportingContent = {
            Text(
                if (ligada) "Ao terminar as séries de um exercício, a tela do treino rola sozinha para o próximo"
                else "Desligada: a tela do treino só rola quando você arrasta",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Switch(checked = ligada, onCheckedChange = null) },
        modifier = Modifier.clickable { prefs.rolagemInteligente(!ligada) },
    )
}

/** Perfil › Preferencias › Recorde pessoal ao vivo. */
@Composable
fun OpcaoRecordeAoVivo() {
    val prefs = (LocalContext.current.applicationContext as LrFitApp).preferenciasTreino
    val ligado by prefs.recordeAoVivo.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text("Recorde pessoal ao vivo") },
        supportingContent = {
            Text(
                if (ligado) "Ao bater um recorde numa série, o app comemora na hora com uma animação"
                else "Desligado: os recordes aparecem só no resumo do treino",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Switch(checked = ligado, onCheckedChange = null) },
        modifier = Modifier.clickable { prefs.recordeAoVivo(!ligado) },
    )
}
