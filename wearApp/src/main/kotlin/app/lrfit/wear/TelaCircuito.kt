package app.lrfit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextButton
import app.lrfit.shared.domain.Circuito
import app.lrfit.shared.domain.Circuito.TipoFase
import app.lrfit.shared.domain.FormatoCircuito
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.relogio.AjusteRelogio
import app.lrfit.shared.relogio.CircuitoRelogio
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.EstadoRelogio
import kotlinx.coroutines.delay

/**
 * Funcional, etapa 2 — Circuito no relogio: fase, contagem, exercicio da vez e o alvo.
 * O tempo e calculado aqui (mesmas fases do celular); pausar, volta e encerrar vao ao celular.
 */
@Composable
fun TelaCircuito(estado: EstadoRelogio, c: CircuitoRelogio, aoComando: (ComandoRelogio) -> Unit, aoTrocarFase: () -> Unit) {
    val fases = remember(c.config, c.participantes.size) { Circuito.fases(c.config, c.participantes.size) }
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            agora = System.currentTimeMillis()
            delay(250)
        }
    }
    val pos = Circuito.posicao(fases, c.decorridoMs(agora))
    val fase = fases[pos.indice]
    // Vibra na troca de fase (o servico cuida disso com a tela apagada).
    var faseAnterior by remember { mutableStateOf(pos.indice) }
    LaunchedEffect(pos.indice, pos.terminou) {
        if (pos.indice != faseAnterior || pos.terminou) aoTrocarFase()
        faseAnterior = pos.indice
    }
    var confirmar by remember { mutableStateOf(false) }
    val pausado = c.pausadoEm != null

    val esquema = MaterialTheme.colorScheme
    val (fundo, texto) = when (fase.tipo) {
        TipoFase.TRABALHO -> esquema.primaryContainer to esquema.onPrimaryContainer
        TipoFase.DESCANSO -> esquema.tertiaryContainer to esquema.onTertiaryContainer
        TipoFase.PREPARO -> esquema.surfaceContainer to esquema.onSurface
    }
    fun nome(p: Int) = estado.exercicios.getOrNull(c.participantes[p])?.nome ?: ""
    fun alvo(p: Int): String {
        val e = estado.exercicios.getOrNull(c.participantes[p]) ?: return ""
        // No Tabata, o exercicio por tempo dura o esforco.
        Circuito.segundosDoEsforco(c.config)?.takeIf { e.medida == TipoMedida.TEMPO }?.let { return "$it s" }
        val s = e.series.firstOrNull { !it.feita } ?: e.series.lastOrNull() ?: return ""
        return AjusteRelogio.resumo(e.medida, s.valor1, s.valor2)
    }

    val lista = rememberScalingLazyListState()
    ScreenScaffold(scrollState = lista) {
        Box(Modifier.fillMaxSize().background(fundo)) {
            ScalingLazyColumn(state = lista, modifier = Modifier.fillMaxSize()) {
                item {
                    Text(
                        when {
                            pos.terminou -> "Fim"
                            fase.tipo == TipoFase.PREPARO -> "Prepare-se"
                            fase.tipo == TipoFase.DESCANSO -> "Descanso"
                            c.config.formato == FormatoCircuito.AMRAP -> "AMRAP · " + if (c.voltas == 1) "1 volta" else "${c.voltas} voltas"
                            else -> "${c.config.formato.rotulo} ${fase.rodada}/${c.config.rodadas}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = texto,
                    )
                }
                item {
                    Text(
                        if (pos.terminou) "0:00" else "%d:%02d".format(pos.restanteS / 60, pos.restanteS % 60),
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (pausado) texto.copy(alpha = 0.5f) else texto,
                    )
                }
                if (pausado) item { Text("Pausado", style = MaterialTheme.typography.bodySmall, color = texto) }
                val p = fase.exercicio
                if (p != null) {
                    item {
                        Text(
                            (if (fase.tipo == TipoFase.TRABALHO) "" else "A seguir: ") + nome(p),
                            style = MaterialTheme.typography.titleSmall,
                            color = texto,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    alvo(p).takeIf { it.isNotBlank() }?.let { a -> item { Text(a, style = MaterialTheme.typography.bodyMedium, color = texto) } }
                } else if (fase.tipo == TipoFase.TRABALHO && !pos.terminou) {
                    item {
                        Button(onClick = { aoComando(ComandoRelogio.VoltaCircuito) }, enabled = !pausado, modifier = Modifier.fillMaxWidth()) {
                            Text("Volta completa")
                        }
                    }
                }
                item {
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = { aoComando(if (pausado) ComandoRelogio.ContinuarCircuito else ComandoRelogio.PausarCircuito) },
                            enabled = !pos.terminou,
                        ) { Text(if (pausado) "Seguir" else "Pausar") }
                    }
                }
                if (p == null) {
                    // AMRAP: a lista toda.
                    c.participantes.indices.forEach { i ->
                        item {
                            Text(
                                "${nome(i)} · ${alvo(i)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = texto,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                item {
                    if (confirmar) {
                        Button(onClick = { confirmar = false; aoComando(ComandoRelogio.EncerrarCircuito) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Confirmar encerrar")
                        }
                    } else {
                        TextButton(onClick = { confirmar = true }) { Text("Encerrar", color = texto) }
                    }
                }
            }
        }
    }
}
