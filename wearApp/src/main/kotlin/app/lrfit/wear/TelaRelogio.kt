package app.lrfit.wear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextButton
import app.lrfit.shared.relogio.AjusteRelogio
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.ExercicioRelogio
import app.lrfit.shared.relogio.ProtocoloRelogio
import app.lrfit.shared.relogio.TreinoDoDiaRelogio
import java.time.LocalDate
import kotlinx.coroutines.delay

@Composable
fun TelaRelogio(
    estado: EstadoRelogio,
    doDia: TreinoDoDiaRelogio?,
    bpm: Int?,
    aoComando: (ComandoRelogio) -> Unit,
    aoFimDescanso: () -> Unit,
    aoTrocarFase: () -> Unit = {},
) {
    MaterialTheme {
        AppScaffold {
            var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
            val fimDescanso = estado.descansoFimMillis
            LaunchedEffect(fimDescanso) {
                if (fimDescanso == null) return@LaunchedEffect
                var vibrou = false
                while (true) {
                    agora = System.currentTimeMillis()
                    if (!vibrou && agora >= fimDescanso) {
                        vibrou = true
                        aoFimDescanso()
                        break
                    }
                    delay(250)
                }
            }
            val circuito = estado.circuito?.takeIf { !it.encerrado }
            if (!estado.ativo) {
                SemTreino(doDia)
            } else {
                // RF17 — Com treino, deslizar para o lado abre a musica do celular; voltar desliza de volta.
                val paginas = androidx.wear.compose.foundation.pager.rememberPagerState { 2 }
                androidx.wear.compose.material3.HorizontalPagerScaffold(pagerState = paginas) {
                    androidx.wear.compose.foundation.pager.HorizontalPager(state = paginas) { pagina ->
                        if (pagina == 1) {
                            TelaMusica(estado.musica, aoComando)
                        } else when {
                            circuito != null -> TelaCircuito(estado, circuito, aoComando, aoTrocarFase)
                            fimDescanso != null && agora < fimDescanso -> Descanso(estado, fimDescanso - agora, bpm, aoComando)
                            else -> Exercicios(estado, bpm, aoComando)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SemTreino(doDia: TreinoDoDiaRelogio? = null) {
    if (doDia != null) return TreinoDoDia(doDia)
    ScreenScaffold {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("LR-FIT", style = MaterialTheme.typography.titleMedium)
            Text(
                "Nenhum treino em andamento. Inicie o treino no celular.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Sem treino em andamento: o treino do dia da ficha, para ver antes de comecar no celular. */
@Composable
private fun TreinoDoDia(doDia: TreinoDoDiaRelogio) {
    val lista = rememberScalingLazyListState()
    val motivo = if (doDia.diaEpoch == LocalDate.now().toEpochDay()) doDia.motivo else "Próximo treino"
    ScreenScaffold(scrollState = lista) {
        ScalingLazyColumn(state = lista, modifier = Modifier.fillMaxSize()) {
            item { Text(motivo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                Text(
                    "Treino ${doDia.nome}",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            doDia.exercicios.forEachIndexed { i, nome ->
                item { Text("${i + 1}. $nome", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth()) }
            }
            item {
                Text(
                    "Inicie o treino no celular para acompanhar aqui.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Descanso(estado: EstadoRelogio, restanteMillis: Long, bpm: Int?, aoComando: (ComandoRelogio) -> Unit) {
    ScreenScaffold {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Descanso", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val s = ((restanteMillis + 999) / 1000).toInt()
            Text("%d:%02d".format(s / 60, s % 60), style = MaterialTheme.typography.displayMedium)
            bpm?.let { Text("♥ $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) }
            estado.proximo?.let {
                Text(
                    "Próximo: $it",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { aoComando(ComandoRelogio.AjustarDescanso(15)) }) { Text("+15s") }
                Button(onClick = { aoComando(ComandoRelogio.PularDescanso) }) { Text("Pular") }
            }
        }
    }
}

@Composable
private fun Exercicios(estado: EstadoRelogio, bpm: Int?, aoComando: (ComandoRelogio) -> Unit) {
    // Exercicio escolhido nas setas; nulo = o primeiro com serie por fazer (segue o treino sozinho).
    var escolhido by remember { mutableStateOf<Int?>(null) }
    val indice = (escolhido ?: ProtocoloRelogio.exercicioAtual(estado)).coerceIn(0, estado.exercicios.lastIndex.coerceAtLeast(0))
    val exercicio = estado.exercicios.getOrNull(indice) ?: return SemTreino()
    // Valores mudados no relogio antes de marcar ("exercicio:serie:campo" -> texto).
    val editados = remember { mutableStateMapOf<String, String>() }
    val lista = rememberScalingLazyListState()

    val serieIndice = exercicio.series.indexOfFirst { !it.feita }
    val serie = exercicio.series.getOrNull(serieIndice)
    fun valor(campo: Int): String {
        val s = serie ?: return ""
        return editados["$indice:$serieIndice:$campo"] ?: if (campo == 1) s.valor1 else s.valor2
    }

    ScreenScaffold(scrollState = lista) {
        ScalingLazyColumn(state = lista, modifier = Modifier.fillMaxSize()) {
            item {
                Text(
                    exercicio.nome,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item {
                Text(
                    "${indice + 1} de ${estado.exercicios.size}" +
                        (serie?.let { " · série ${it.numero} de ${exercicio.series.size}" } ?: "") +
                        (bpm?.let { "  ♥ $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (serie == null) {
                item { Text("Exercício concluído ✓", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            } else {
                AjusteRelogio.campos(exercicio.medida).forEach { campo ->
                    item(key = "campo${campo.indice}") {
                        CampoAjuste(valor(campo.indice), campo.unidade) { sinal ->
                            editados["$indice:$serieIndice:${campo.indice}"] =
                                AjusteRelogio.ajustar(exercicio.medida, campo.indice, valor(campo.indice), exercicio.passo, sinal)
                        }
                    }
                }
                item {
                    Button(
                        onClick = {
                            aoComando(ComandoRelogio.Marcar(indice, serieIndice, valor(1), valor(2)))
                            // Na ultima serie, volta a seguir o treino (vai para o proximo exercicio).
                            if (serieIndice == exercicio.series.lastIndex) escolhido = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Marcar série") }
                }
                serie.ultima?.let { item { Text("Última: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            }
            estado.aviso?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) } }
            feitas(exercicio).forEach { linha -> item { Text(linha, style = MaterialTheme.typography.bodySmall) } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { escolhido = indice - 1 }, enabled = indice > 0) { Text("◀") }
                    TextButton(onClick = { escolhido = indice + 1 }, enabled = indice < estado.exercicios.lastIndex) { Text("▶") }
                }
            }
            item {
                Text(estado.treinoNome, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun feitas(e: ExercicioRelogio): List<String> =
    e.series.filter { it.feita }.map { "✓ ${it.numero}: " + AjusteRelogio.resumo(e.medida, it.valor1, it.valor2) }

@Composable
private fun CampoAjuste(valor: String, unidade: String, aoSomar: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalIconButton(onClick = { aoSomar(-1) }, modifier = Modifier.size(40.dp)) { Text("−") }
        Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(valor.ifBlank { "—" }, style = MaterialTheme.typography.titleLarge)
            Text(unidade, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton(onClick = { aoSomar(1) }, modifier = Modifier.size(40.dp)) { Text("+") }
    }
}
