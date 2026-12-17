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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.ui.Formatos
import app.lrfit.shared.domain.Execucao
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.mapa.BotaoCompartilharResumo
import app.lrfit.android.ui.mapa.SecaoMapaMuscular
import app.lrfit.shared.treino.Catalogo
import app.lrfit.shared.domain.Calorias

/**
 * RF06 / RF14 — Resumo ao finalizar: duracao, exercicios, series, volume, recordes e
 * musculos trabalhados (figura do corpo + lista).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaResumo(
    treinoNome: String,
    resumo: Execucao.Resumo,
    catalogo: Catalogo,
    aoConcluir: () -> Unit,
    /** RF08 — Treino de outro dia registrado agora: ajustar data e duracao. */
    aoAjustarHorario: () -> Unit,
    /** RF08 — Errou uma carga ou repeticao: corrigir as series. */
    aoCorrigirSeries: () -> Unit,
    /** Calorias do treino (pelos batimentos ou estimadas; kcal nulo = sem peso registrado). */
    calorias: CaloriasTreino,
) {
    val kcal = calorias.kcal
    BackHandler(onBack = aoConcluir)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("$treinoNome concluído") },
                actions = {
                    if (resumo.series > 0) {
                        BotaoCompartilharResumo(
                            titulo = treinoNome,
                            subtitulo = Datas.formatar(System.currentTimeMillis(), "EEEE, dd/MM/yyyy").replaceFirstChar { it.uppercase() },
                            resumo = resumo,
                            catalogo = catalogo,
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (resumo.series == 0) {
                // RF06: treino registrado so com o tempo
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Numero("Duração", Formatos.duracao(resumo.duracaoMillis), Modifier.weight(1f))
                        if (kcal != null) Numero("Calorias", textoCalorias(kcal), Modifier.weight(1f))
                    }
                }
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
                        if (kcal != null) Numero("Calorias", textoCalorias(kcal), Modifier.weight(1f))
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
            if (resumo.cardioMillis > 0) {
                item { Text("Cardio: " + Formatos.duracao(resumo.cardioMillis), style = MaterialTheme.typography.bodyLarge) }
            }
            resumo.fcMedia?.let { media -> item { Text(textoFrequencia(media, resumo.fcMax), style = MaterialTheme.typography.bodyLarge) } }
            item { NotaCalorias(kcal, pelosBatimentos = calorias.pelosBatimentos) }
            if (resumo.musculos.isNotEmpty()) {
                item { Text("Músculos trabalhados", style = MaterialTheme.typography.titleLarge) }
                item { SecaoMapaMuscular(resumo.musculos, catalogo) }
            }
            item {
                if (resumo.series > 0) {
                    TextButton(onClick = aoCorrigirSeries, modifier = Modifier.fillMaxWidth()) {
                        Text("Errou alguma série? Corrigir séries")
                    }
                }
                TextButton(onClick = aoAjustarHorario, modifier = Modifier.fillMaxWidth()) {
                    Text("Foi em outro dia? Ajustar data e duração")
                }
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
