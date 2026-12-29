package app.lrfit.android.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.ui.Formatos
import app.lrfit.shared.domain.MapaCardio
import app.lrfit.shared.treino.Catalogo

/**
 * Mapa do cardio (pedal, corrida...): a mesma figura do corpo, mas medida pelo tempo de
 * atividade e separada do volume da academia. Usada na Evolucao e no detalhe do treino.
 */
@Composable
fun SecaoMapaCardio(cargas: List<MapaCardio.Carga>, catalogo: Catalogo) {
    val cores = coresMapa()
    var selecionado by rememberSaveable { mutableStateOf<String?>(null) }
    val porMusculo = cargas.associateBy { it.musculoId }
    val alternar = { id: String? -> selecionado = if (id == null || id == selecionado) null else id }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 420.dp)) {
                FiguraCorpo(
                    niveis = cargas.associate { it.musculoId to it.nivel },
                    selecionado = selecionado,
                    aoTocar = alternar,
                    descricao = "Figura do corpo, frente e costas. Músculos usados no cardio: " +
                        cargas.joinToString(", ") { catalogo.nomeMusculo(it.musculoId) } + ".",
                )
                Row(Modifier.fillMaxWidth()) {
                    listOf("Frente", "Costas").forEach {
                        Text(
                            it,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Amostra(cores.neutro)
            Text("não usado", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("   menos tempo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            cores.niveis.forEach { Amostra(it) }
            Text("mais", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "Estimativa pelo tempo de cada atividade (pedal, corrida...). Não entra no volume nem no mapa da academia. " +
                "Toque num músculo para ver as atividades.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        selecionado?.let { id -> Detalhe(id, porMusculo[id], catalogo, aoFechar = { selecionado = null }) }

        Column {
            cargas.forEach { carga ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { alternar(carga.musculoId) }
                        .background(if (carga.musculoId == selecionado) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Amostra(cores.de(carga.nivel))
                    Column(Modifier.weight(1f)) {
                        Text(catalogo.nomeMusculo(carga.musculoId), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            carga.atividades.joinToString(" · ") { catalogo.nomeExercicio(it.exercicioId) },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(textoMinutos(carga.minutos), style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
        }
    }
}

/** Minutos ponderados (principal 1, secundario 0,5) como tempo: "1 h 30 min", "45 min". */
private fun textoMinutos(minutos: Double): String = Formatos.duracao((minutos * 60_000).toLong())

@Composable
private fun Amostra(cor: Color) {
    Box(Modifier.size(14.dp).background(cor, RoundedCornerShape(3.dp)))
}

@Composable
private fun Detalhe(id: String, carga: MapaCardio.Carga?, catalogo: Catalogo, aoFechar: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Fechar", onClick = aoFechar),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(catalogo.nomeMusculo(id), style = MaterialTheme.typography.titleMedium)
            if (carga == null) {
                Text("Nenhuma atividade de cardio usou este músculo.", style = MaterialTheme.typography.bodyMedium)
            } else {
                carga.atividades.forEach { p ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(catalogo.nomeExercicio(p.exercicioId), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            Formatos.duracao(p.minutos * 60_000L) + if (p.principal) "" else " · secundário",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
