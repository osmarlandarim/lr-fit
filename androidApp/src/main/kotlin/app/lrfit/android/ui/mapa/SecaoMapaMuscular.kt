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
import app.lrfit.shared.domain.MapaMuscular
import app.lrfit.shared.treino.Catalogo

/**
 * RF14 — Figura do corpo + legenda + detalhe do musculo tocado + lista (musculo · series ·
 * volume). Usada no resumo do treino, no detalhe da sessao e na visao semanal.
 *
 * @param mostrarNaoTrabalhados lista os musculos sem series (visao semanal: musculos esquecidos).
 */
@Composable
fun SecaoMapaMuscular(
    cargas: List<MapaMuscular.Carga>,
    catalogo: Catalogo,
    mostrarNaoTrabalhados: Boolean = false,
) {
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
                    descricao = "Figura do corpo, frente e costas. Músculos trabalhados: " +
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
        Legenda(cores)
        Text(
            "Toque num músculo para ver os exercícios que o trabalharam.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        selecionado?.let { id ->
            DetalheMusculo(id, porMusculo[id], catalogo, aoFechar = { selecionado = null })
        }

        Column {
            cargas.forEach { carga ->
                LinhaMusculo(
                    carga = carga,
                    nome = catalogo.nomeMusculo(carga.musculoId),
                    cor = cores.de(carga.nivel),
                    selecionada = carga.musculoId == selecionado,
                    aoClicar = { alternar(carga.musculoId) },
                )
                HorizontalDivider()
            }
        }

        if (mostrarNaoTrabalhados) {
            val faltando = MapaMuscular.naoTrabalhados(cargas, MUSCULOS_DA_FIGURA)
            if (faltando.isNotEmpty()) {
                Text(
                    "Sem séries: " + faltando.map { catalogo.nomeMusculo(it) }.sorted().joinToString(", ") + ".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Legenda(cores: CoresMapa) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Amostra(cores.neutro)
        Text("sem séries", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("   menos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        cores.niveis.forEach { Amostra(it) }
        Text("mais", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Amostra(cor: Color) {
    Box(Modifier.size(14.dp).background(cor, RoundedCornerShape(3.dp)))
}

private fun series(n: Double) = Formatos.numero(n) + if (n == 1.0) " série" else " séries"

private fun textoSeries(carga: MapaMuscular.Carga): String {
    val partes = buildList {
        if (carga.seriesDiretas > 0) add("${carga.seriesDiretas} direta${if (carga.seriesDiretas > 1) "s" else ""}")
        if (carga.seriesIndiretas > 0) add("${carga.seriesIndiretas} indireta${if (carga.seriesIndiretas > 1) "s" else ""}")
    }
    return partes.joinToString(" + ")
}

@Composable
private fun LinhaMusculo(carga: MapaMuscular.Carga, nome: String, cor: Color, selecionada: Boolean, aoClicar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = aoClicar)
            .background(if (selecionada) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Amostra(cor)
        Column(Modifier.weight(1f)) {
            Text(nome, style = MaterialTheme.typography.bodyLarge)
            Text(textoSeries(carga), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(series(carga.series), style = MaterialTheme.typography.bodyMedium)
            Text(Formatos.kg(carga.volumeKg), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DetalheMusculo(id: String, carga: MapaMuscular.Carga?, catalogo: Catalogo, aoFechar: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Fechar", onClick = aoFechar),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(catalogo.nomeMusculo(id), style = MaterialTheme.typography.titleMedium)
            if (carga == null) {
                Text("Nenhuma série trabalhou este músculo.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    "${series(carga.series)} (${textoSeries(carga)}) · ${Formatos.kg(carga.volumeKg)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                carga.exercicios.forEach { p ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(catalogo.nomeExercicio(p.exercicioId), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${p.series} série${if (p.series > 1) "s" else ""}" + if (p.principal) "" else " · secundário",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
