package app.lrfit.android.ui.perfil

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import app.lrfit.android.descanso.ConfigAvisos
import app.lrfit.android.descanso.ModoAviso

/** Preferencias: como avisar o fim do descanso, da serie cronometrada e as trocas do circuito. */
@Composable
fun OpcaoAvisos() {
    val avisos = (LocalContext.current.applicationContext as LrFitApp).avisos
    val config by avisos.config.collectAsStateWithLifecycle()
    var aberto by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Aviso do descanso e do circuito") },
        supportingContent = {
            Text(
                listOfNotNull(
                    config.modo.rotulo,
                    "abaixa a música".takeIf { config.modo.som && config.abaixarMusica },
                    "contagem 3, 2, 1".takeIf { config.contagem },
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.clickable { aberto = true },
    )
    if (aberto) {
        DialogoAvisos(config, aoMudar = avisos::alterar, aoTestar = avisos::testar, aoFechar = { aberto = false })
    }
}

@Composable
private fun DialogoAvisos(config: ConfigAvisos, aoMudar: (ConfigAvisos) -> Unit, aoTestar: () -> Unit, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Aviso do descanso e do circuito") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ModoAviso.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = m == config.modo, role = Role.RadioButton) { aoMudar(config.copy(modo = m)) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = m == config.modo, onClick = null)
                        Text(m.rotulo, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                Interruptor(
                    "Abaixar a música durante o bipe",
                    "A música fica mais baixa por um instante e volta sozinha, sem pausar.",
                    config.abaixarMusica,
                    habilitado = config.modo.som,
                ) { aoMudar(config.copy(abaixarMusica = it)) }
                Interruptor(
                    "Contagem nos 3 últimos segundos",
                    "Avisos curtos em 3, 2, 1 antes do aviso do fim.",
                    config.contagem,
                ) { aoMudar(config.copy(contagem = it)) }
                Text(
                    "Vale para o fim do descanso, a série cronometrada e as trocas de fase do circuito, também com a tela " +
                        "bloqueada. O bipe sai pelo volume de mídia (o mesmo da música), então toca no fone e com o celular no silencioso.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                OutlinedButton(onClick = aoTestar, modifier = Modifier.padding(top = 4.dp)) { Text("Testar o aviso") }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("OK") } },
    )
}

@Composable
private fun Interruptor(titulo: String, texto: String, marcado: Boolean, habilitado: Boolean = true, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clickable(enabled = habilitado) { aoMudar(!marcado) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, color = if (habilitado) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = marcado && habilitado, onCheckedChange = aoMudar, enabled = habilitado)
    }
}
