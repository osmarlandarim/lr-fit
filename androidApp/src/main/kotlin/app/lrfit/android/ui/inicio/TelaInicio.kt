package app.lrfit.android.ui.inicio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.lrfit.android.ui.LrFitTheme
import app.lrfit.shared.domain.MapaMuscular
import app.lrfit.shared.domain.UltimaCarga

/**
 * Tela inicial provisoria: mostra o treino do dia com a carga da ultima vez (RF04)
 * e o mapa muscular da ultima sessao (RF14), usando dados de exemplo.
 * Sera ligada ao banco local e ao Supabase nas proximas etapas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaInicio(email: String?, aoSair: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("LR-FIT")
                        if (email != null) {
                            Text(
                                email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = { TextButton(onClick = aoSair) { Text("Sair") } },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Treino de hoje", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Treino B — Costas e bíceps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(DadosExemplo.treinoDeHoje) { exercicio ->
                val ultima = UltimaCarga.buscar(DadosExemplo.historico, exercicio.id)
                val sugestao = UltimaCarga.sugestao(ultima, 1)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(exercicio.nome, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = sugestao?.let { (kg, reps) -> "Última: ${formatarKg(kg)} × $reps" }
                                ?: "Primeira vez neste exercício",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Button(onClick = { /* Proxima etapa: iniciar sessao (RF06) */ }, Modifier.fillMaxWidth()) {
                    Text("Iniciar treino")
                }
            }
            item {
                Spacer(Modifier.padding(4.dp))
                Text("Músculos do último treino", style = MaterialTheme.typography.titleLarge)
            }
            val ultimaSessao = DadosExemplo.historico.maxBy { it.inicioMillis }
            items(MapaMuscular.calcular(ultimaSessao.series, DadosExemplo.catalogo)) { carga ->
                LinhaMusculo(
                    nome = DadosExemplo.nomeMusculo(carga.musculoId),
                    series = carga.series,
                    nivel = carga.nivel,
                )
            }
        }
    }
}

@Composable
private fun LinhaMusculo(nome: String, series: Double, nivel: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(nome, style = MaterialTheme.typography.bodyLarge)
            Text("${formatarSeries(series)} séries", style = MaterialTheme.typography.bodyMedium)
        }
        LinearProgressIndicator(
            progress = { nivel / MapaMuscular.NIVEIS.toFloat() },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatarKg(kg: Double): String =
    if (kg % 1.0 == 0.0) "${kg.toInt()} kg" else "${kg.toString().replace('.', ',')} kg"

private fun formatarSeries(s: Double): String =
    if (s % 1.0 == 0.0) s.toInt().toString() else s.toString().replace('.', ',')

@Preview(showBackground = true)
@Composable
private fun TelaInicioPreview() {
    LrFitTheme { TelaInicio(email = "ana@exemplo.com", aoSair = {}) }
}
