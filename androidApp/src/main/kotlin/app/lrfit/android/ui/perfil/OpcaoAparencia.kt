package app.lrfit.android.ui.perfil

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import app.lrfit.android.R
import app.lrfit.android.ui.Destaque
import app.lrfit.android.ui.esquemaDe
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Claro, escuro ou seguir o celular. */
enum class ModoTema(val rotulo: String, val explicacao: String) {
    AUTOMATICO("Automático", "Segue o modo escuro do celular."),
    CLARO("Claro", "Sempre claro."),
    ESCURO("Escuro", "Sempre escuro."),
}

/** Cor de destaque e modo do tema; ficam so no aparelho (cada pessoa escolhe a sua). */
class Aparencia(contexto: Context) {
    private val prefs = contexto.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    private val _destaque = MutableStateFlow(
        Destaque.entries.firstOrNull { it.name == prefs.getString(CHAVE_COR, null) } ?: Destaque.PADRAO,
    )
    val destaque: StateFlow<Destaque> = _destaque.asStateFlow()

    private val _modo = MutableStateFlow(
        ModoTema.entries.firstOrNull { it.name == prefs.getString(CHAVE_MODO, null) } ?: ModoTema.AUTOMATICO,
    )
    val modo: StateFlow<ModoTema> = _modo.asStateFlow()

    fun escolher(d: Destaque) {
        prefs.edit().putString(CHAVE_COR, d.name).apply()
        _destaque.value = d
    }

    fun escolher(m: ModoTema) {
        prefs.edit().putString(CHAVE_MODO, m.name).apply()
        _modo.value = m
    }

    companion object {
        const val ARQUIVO = "aparencia"
        private const val CHAVE_COR = "cor"
        private const val CHAVE_MODO = "modo"
    }
}

/** Perfil › Preferencias › Aparencia. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpcaoAparencia() {
    val contexto = LocalContext.current
    val aparencia = (contexto.applicationContext as LrFitApp).aparencia
    val destaque by aparencia.destaque.collectAsStateWithLifecycle()
    val modo by aparencia.modo.collectAsStateWithLifecycle()
    var aberto by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Aparência") },
        supportingContent = { Text("${destaque.rotulo} · ${modo.rotulo}", color = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = { Bolinha(corDe(destaque), selecionada = false, tamanho = 28) },
        modifier = Modifier.clickable { aberto = true },
    )
    if (!aberto) return
    AlertDialog(
        onDismissRequest = { aberto = false },
        title = { Text("Aparência") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cor de destaque", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Botões, abas, gráficos e o mapa do corpo. Só neste celular.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Destaque.entries.forEach { d ->
                        Column(
                            Modifier
                                .width(76.dp)
                                .clip(MaterialTheme.shapes.small)
                                .selectable(selected = d == destaque, role = Role.RadioButton) { aparencia.escolher(d) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Bolinha(corDe(d), selecionada = d == destaque, tamanho = 40)
                            Text(
                                if (d == Destaque.SISTEMA) "Sistema" else d.rotulo,
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                if (destaque == Destaque.SISTEMA) {
                    Text(
                        "Cores do sistema: o Android escolhe a partir do papel de parede.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Modo", style = MaterialTheme.typography.titleSmall)
                ModoTema.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = m == modo, role = Role.RadioButton) { aparencia.escolher(m) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = m == modo, onClick = null)
                        Column(Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
                            Text(m.rotulo)
                            Text(m.explicacao, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { aberto = false }) { Text("Pronto") } },
    )
}

/** Cor da bolinha: o tom da cor de destaque no tema em uso (o do sistema, para "Sistema"). */
@Composable
private fun corDe(d: Destaque): Color {
    val escuro = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return esquemaDe(LocalContext.current, d, escuro).primary
}

@Composable
private fun Bolinha(cor: Color, selecionada: Boolean, tamanho: Int) {
    val borda = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(tamanho.dp)
            .then(if (selecionada) Modifier.border(2.dp, borda, CircleShape).padding(4.dp) else Modifier)
            .clip(CircleShape)
            .background(cor),
        contentAlignment = Alignment.Center,
    ) {
        if (selecionada) {
            val sobre = if (cor.luminance() > 0.4f) Color.Black else Color.White
            Icon(painterResource(R.drawable.ic_check), contentDescription = "Escolhida", tint = sobre, modifier = Modifier.size(18.dp))
        }
    }
}
