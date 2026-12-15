package app.lrfit.android.ui.perfil

import androidx.activity.compose.BackHandler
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
    aoRegistrar: () -> Unit,
    aoAbrir: (String) -> Unit,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    val campos = CampoMedida.entries.filter { c -> medidas.any { c.valor(it) != null } }
    var campoNome by rememberSaveable { mutableStateOf(CampoMedida.PESO.name) }
    val campo = CampoMedida.valueOf(campoNome).takeIf { it in campos } ?: campos.firstOrNull() ?: CampoMedida.PESO
    var periodo by rememberSaveable { mutableStateOf(Periodo.TUDO) }
    val desde = periodo.desdeMillis()?.let { Instant.ofEpochMilli(it).atZone(Datas.zona).toLocalDate().toString() }
    val pontos = Corpo.serie(medidas, campo, desde)
    var escolhido by rememberSaveable(campo, periodo, pontos.size) { mutableStateOf(pontos.lastIndex.takeIf { it >= 0 }) }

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
                    campos.forEach { c -> FilterChip(selected = c == campo, onClick = { campoNome = c.name }, label = { Text(c.rotulo) }) }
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
                        Text("Nenhum registro de ${campo.rotulo.lowercase()} no período.", modifier = Modifier.padding(vertical = 24.dp))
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
                            descricao = "${campo.rotulo}: " + pontos.joinToString { "${rotulo(it.first)} ${formatarMedida(campo, it.second)}" },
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
                            CampoMedida.entries.mapNotNull { c -> c.valor(m)?.let { "${c.rotulo} ${formatarMedida(c, it)}" } }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun rotulo(iso: String) = Datas.formatar(LocalDate.parse(iso), "dd/MM/yy")
