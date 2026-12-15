package app.lrfit.android.ui.sessao

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.ui.Formatos
import app.lrfit.shared.domain.Execucao
import app.lrfit.shared.domain.MapaMuscular
import app.lrfit.shared.treino.Catalogo

/**
 * RF06 / RF14 — Resumo ao finalizar: duracao, exercicios, series, volume, recordes e
 * musculos trabalhados (por enquanto em lista; a figura do corpo vem depois).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaResumo(treinoNome: String, resumo: Execucao.Resumo, catalogo: Catalogo, aoConcluir: () -> Unit) {
    BackHandler(onBack = aoConcluir)
    Scaffold(topBar = { TopAppBar(title = { Text("Treino $treinoNome concluído") }) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (resumo.series == 0) {
                // RF06: treino registrado so com o tempo
                item { Numero("Duração", Formatos.duracao(resumo.duracaoMillis), Modifier.fillMaxWidth()) }
                item {
                    Text(
                        "Treino registrado só com o tempo, sem séries. Ele aparece no histórico e conta na sua frequência.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Numero("Duração", Formatos.duracao(resumo.duracaoMillis), Modifier.weight(1f))
                        Numero("Volume", Formatos.kg(resumo.volumeKg), Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Numero("Exercícios", resumo.exercicios.toString(), Modifier.weight(1f))
                        Numero("Séries", resumo.series.toString(), Modifier.weight(1f))
                        Numero("Recordes", resumo.recordes.toString(), Modifier.weight(1f))
                    }
                }
            }
            if (resumo.musculos.isNotEmpty()) {
                item { Text("Músculos trabalhados", style = MaterialTheme.typography.titleLarge) }
                items(resumo.musculos) { carga ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(catalogo.nomeMusculo(carga.musculoId), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${Formatos.numero(carga.series)} séries · ${Formatos.kg(carga.volumeKg)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { carga.nivel / MapaMuscular.NIVEIS.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item {
                Button(onClick = aoConcluir, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Concluir") }
            }
        }
    }
}

@Composable
internal fun Numero(rotulo: String, valor: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valor, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Start)
        }
    }
}
