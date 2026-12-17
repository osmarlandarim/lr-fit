package app.lrfit.android.ui.perfil

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import app.lrfit.shared.domain.LembreteMedidas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.evolucao.GraficoLinha
import app.lrfit.android.ui.evolucao.Periodo
import app.lrfit.android.ui.historico.Datas
import app.lrfit.shared.domain.CampoMedida
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.domain.Medida
import java.time.Instant
import java.time.LocalDate

/** "80 kg", "12,5 %", "86 cm". */
fun formatarMedida(campo: CampoMedida, v: Double): String =
    if (campo.unidade == "%") "${Formatos.numero(v)}%" else "${Formatos.numero(v)} ${campo.unidade}"

/** Diferenca com sinal: "+1,2 kg", "−0,5 cm". */
fun formatarVariacao(campo: CampoMedida, v: Double): String {
    val arred = Math.round(v * 10) / 10.0
    val sinal = if (arred > 0) "+" else if (arred < 0) "−" else ""
    return sinal + formatarMedida(campo, kotlin.math.abs(arred))
}

/** RF09 / RF15 — Peso e medidas: grafico por campo e registros. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaMedidas(
    medidas: List<Medida>,
    podeAlterar: Boolean,
    /** RF15 — Lembrete para medir (semanas; 0 = desligado). */
    lembreteSemanas: Int,
    aoEscolherLembrete: (Int) -> Unit,
    aoRegistrar: () -> Unit,
    aoAbrir: (String) -> Unit,
    /** RF15 — Fotos de progresso e comparacao entre datas. */
    aoFotos: () -> Unit,
    aoComparar: () -> Unit,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    val campos = CampoMedida.entries.filter { c -> medidas.any { c.valor(it) != null } }
    val doisLados = CampoMedida.usaDoisLados(medidas)
    var campoNome by rememberSaveable { mutableStateOf(CampoMedida.PESO.name) }
    val campo = CampoMedida.valueOf(campoNome).takeIf { it in campos } ?: campos.firstOrNull() ?: CampoMedida.PESO
    var periodo by rememberSaveable { mutableStateOf(Periodo.TUDO) }
    val desde = periodo.desdeMillis()?.let { Instant.ofEpochMilli(it).atZone(Datas.zona).toLocalDate().toString() }
    val pontos = Corpo.serie(medidas, campo, desde)
    var escolhido by rememberSaveable(campo, periodo, pontos.size) { mutableStateOf(pontos.lastIndex.takeIf { it >= 0 }) }
    var escolhendoLembrete by rememberSaveable { mutableStateOf(false) }
    // A notificacao do lembrete precisa da permissao (Android 13+); sem ela, fica o cartao do Inicio.
    val pedirNotificacao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    if (escolhendoLembrete) {
        DialogoLembrete(
            atual = lembreteSemanas,
            aoEscolher = { semanas ->
                escolhendoLembrete = false
                aoEscolherLembrete(semanas)
                if (semanas > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            aoFechar = { escolhendoLembrete = false },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Peso e medidas") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
        floatingActionButton = {
            if (podeAlterar) {
                ExtendedFloatingActionButton(
                    onClick = aoRegistrar,
                    icon = { Icon(painterResource(R.drawable.ic_mais), contentDescription = null) },
                    text = { Text("Registrar") },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ListItem(
                    headlineContent = { Text("Lembrete para medir") },
                    supportingContent = { Text(LembreteMedidas.rotulo(lembreteSemanas)) },
                    modifier = Modifier.clickable { escolhendoLembrete = true },
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = aoFotos, modifier = Modifier.weight(1f)) { Text("Fotos") }
                    OutlinedButton(onClick = aoComparar, modifier = Modifier.weight(1f)) { Text("Comparar datas") }
                }
            }
            if (medidas.isEmpty()) {
                item {
                    Text(
                        "Nenhum registro ainda. Registre seu peso e suas medidas para acompanhar a evolução.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@LazyColumn
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campos.forEach { c -> FilterChip(selected = c == campo, onClick = { campoNome = c.name }, label = { Text(c.rotulo(doisLados)) }) }
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Periodo.entries.forEach { p -> FilterChip(selected = p == periodo, onClick = { periodo = p }, label = { Text(p.rotulo) }) }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pontos.isEmpty()) {
                        Text("Nenhum registro de ${campo.rotulo(doisLados).lowercase()} no período.", modifier = Modifier.padding(vertical = 24.dp))
                    } else {
                        val p = escolhido?.let { pontos.getOrNull(it) }
                        Text(p?.let { formatarMedida(campo, it.second) } ?: "", style = MaterialTheme.typography.headlineSmall)
                        val variacao = if (pontos.size > 1) pontos.last().second - pontos.first().second else null
                        Text(
                            listOfNotNull(
                                p?.let { Datas.formatar(LocalDate.parse(it.first), "dd/MM/yyyy") },
                                variacao?.let { "${formatarVariacao(campo, it)} no período" },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        GraficoLinha(
                            valores = pontos.map { it.second },
                            rotulosX = rotulo(pontos.first().first) to rotulo(pontos.last().first),
                            formatarY = { Formatos.numero(Math.round(it * 10) / 10.0) },
                            selecionado = escolhido,
                            aoSelecionar = { escolhido = it },
                            descricao = "${campo.rotulo(doisLados)}: " + pontos.joinToString { "${rotulo(it.first)} ${formatarMedida(campo, it.second)}" },
                        )
                    }
                }
            }
            item { Text("Registros", style = MaterialTheme.typography.titleLarge) }
            items(Corpo.ordenar(medidas), key = { it.id }) { m ->
                Card(onClick = { aoAbrir(m.id) }, enabled = podeAlterar, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(Datas.formatar(LocalDate.parse(m.data), "EEE, dd/MM/yyyy"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            CampoMedida.entries.mapNotNull { c -> c.valor(m)?.let { "${c.rotulo(doisLados)} ${formatarMedida(c, it)}" } }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogoLembrete(atual: Int, aoEscolher: (Int) -> Unit, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Lembrete para medir") },
        text = {
            Column {
                Text(
                    "O Início avisa quando chegar a hora de registrar de novo, contando do último registro, " +
                        "e o celular mostra uma notificação às 9h desse dia.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LembreteMedidas.OPCOES.forEach { semanas ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = semanas == atual, onClick = { aoEscolher(semanas) }).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = semanas == atual, onClick = null)
                        Text(LembreteMedidas.rotulo(semanas), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
    )
}

private fun rotulo(iso: String) = Datas.formatar(LocalDate.parse(iso), "dd/MM/yy")
