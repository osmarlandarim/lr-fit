package app.lrfit.android.ui.sessao

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lrfit.android.descanso.TreinoService
import app.lrfit.android.ui.Formatos
import app.lrfit.shared.domain.Circuito
import app.lrfit.shared.domain.Circuito.TipoFase
import app.lrfit.shared.domain.ConfigCircuito
import app.lrfit.shared.domain.FormatoCircuito
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.android.ui.treino.DadosTreino
import kotlinx.coroutines.delay

/**
 * Funcional, etapa 2 — Circuito em andamento. O tempo vem de [inicioMillis] menos as pausas;
 * [registrados] conta os esforcos ja gravados como serie (Tabata e EMOM) e [voltas], as voltas
 * completas do AMRAP.
 */
data class CircuitoUi(
    val config: ConfigCircuito,
    /** Indices em [SessaoUi.exercicios] dos exercicios do circuito, na ordem. */
    val participantes: List<Int>,
    val fases: List<Circuito.Fase>,
    val inicioMillis: Long,
    val pausadoEm: Long? = null,
    val pausaMs: Long = 0,
    val registrados: Int = 0,
    val voltas: Int = 0,
    val encerrado: Boolean = false,
) {
    fun decorridoMs(agora: Long): Long = ((pausadoEm ?: agora) - inicioMillis - pausaMs).coerceAtLeast(0)

    val seriesGravadas: Int
        get() = if (config.formato == FormatoCircuito.AMRAP) voltas * participantes.size else registrados
}

/** O que fazer na proxima serie pendente: "12 reps", "30s", "20 kg × 12". */
private fun alvo(e: ExercicioUi, config: ConfigCircuito): String {
    // No Tabata, o exercicio por tempo dura o esforco.
    Circuito.segundosDoEsforco(config)?.takeIf { e.medida == TipoMedida.TEMPO }?.let { return "${it}s" }
    val s = e.series.firstOrNull { !it.feita } ?: e.series.lastOrNull() ?: return ""
    return when (e.medida) {
        TipoMedida.TEMPO -> s.pesoTexto.takeIf { it.isNotBlank() }?.let { "${it}s" } ?: ""
        TipoMedida.REPS -> s.repsTexto.takeIf { it.isNotBlank() }?.let { "$it reps" } ?: ""
        else -> listOf(s.pesoTexto.takeIf { it.isNotBlank() }?.let { "$it kg" }, s.repsTexto.takeIf { it.isNotBlank() })
            .filterNotNull().joinToString(" × ")
    }
}

/** Escolha do formato e dos tempos, antes de comecar. */
@Composable
fun DialogoCircuito(exercicios: Int, aoComecar: (ConfigCircuito) -> Unit, aoFechar: () -> Unit) {
    var formatoNome by rememberSaveable { mutableStateOf(FormatoCircuito.TABATA.name) }
    val formato = FormatoCircuito.valueOf(formatoNome)
    var trabalho by rememberSaveable(formatoNome) { mutableStateOf(Circuito.padrao(formato, exercicios).trabalhoS) }
    var descanso by rememberSaveable(formatoNome) { mutableStateOf(Circuito.padrao(formato, exercicios).descansoS) }
    var rodadas by rememberSaveable(formatoNome) { mutableStateOf(Circuito.padrao(formato, exercicios).rodadas) }
    val config = ConfigCircuito(formato, trabalho, descanso, rodadas)

    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Modo circuito") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormatoCircuito.entries.forEach { f ->
                        FilterChip(selected = f == formato, onClick = { formatoNome = f.name }, label = { Text(f.rotulo) })
                    }
                }
                Text(formato.descricao, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (formato) {
                    FormatoCircuito.TABATA -> {
                        Ajuste("Esforço", "${trabalho}s") { trabalho = Circuito.TRABALHO_TABATA.ajustar(trabalho, it) }
                        Ajuste("Descanso", "${descanso}s") { descanso = Circuito.DESCANSO_TABATA.ajustar(descanso, it) }
                        Ajuste("Rodadas", "$rodadas") { rodadas = Circuito.RODADAS_TABATA.ajustar(rodadas, it) }
                    }
                    FormatoCircuito.EMOM -> {
                        Ajuste("Intervalo", Circuito.tempo(trabalho)) { trabalho = Circuito.INTERVALO_EMOM.ajustar(trabalho, it) }
                        Ajuste("Intervalos", "$rodadas") { rodadas = Circuito.RODADAS_EMOM.ajustar(rodadas, it) }
                    }
                    FormatoCircuito.AMRAP -> {
                        Ajuste("Tempo", Circuito.tempo(trabalho)) {
                            trabalho = Circuito.MINUTOS_AMRAP.ajustar(trabalho / 60, it) * 60
                        }
                    }
                }
                Text(Circuito.resumo(config, exercicios), style = MaterialTheme.typography.titleSmall)
                Text(
                    when (formato) {
                        FormatoCircuito.AMRAP -> "Toque em \"Volta completa\" a cada volta pela lista: cada volta marca uma série de cada exercício."
                        else -> "Cada esforço concluído marca a próxima série do exercício, com o peso e as repetições já preenchidos."
                    } + " O cardio fica fora do circuito.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { aoComecar(config) }) { Text("Começar") } },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun Ajuste(rotulo: String, valor: String, aoSomar: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(rotulo, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { aoSomar(-1) }) { Text("−") }
        Text(valor, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(88.dp))
        OutlinedButton(onClick = { aoSomar(1) }) { Text("+") }
    }
}

/** Tela cheia do circuito: fase, contagem, exercicio da vez e o seguinte. */
@Composable
fun TelaCircuito(ui: SessaoUi, c: CircuitoUi, dados: DadosTreino, vm: SessaoViewModel) {
    val contexto = LocalContext.current
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmarFim by rememberSaveable { mutableStateOf(false) }
    val som = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull() }
    DisposableEffect(som) { onDispose { som?.release() } }

    LaunchedEffect(Unit) {
        while (true) {
            agora = System.currentTimeMillis()
            vm.atualizarCircuito()
            delay(200)
        }
    }
    val pos = Circuito.posicao(c.fases, c.decorridoMs(agora))
    val fase = c.fases[pos.indice]

    // Bipes: curtos nos 3 ultimos segundos de cada fase; longo e vibracao ao mudar de fase.
    var ultimoAviso by remember { mutableStateOf(pos.indice to pos.restanteS) }
    LaunchedEffect(pos.indice, pos.restanteS, c.encerrado) {
        val anterior = ultimoAviso
        ultimoAviso = pos.indice to pos.restanteS
        if (c.pausadoEm != null || anterior == ultimoAviso) return@LaunchedEffect
        when {
            c.encerrado || pos.indice != anterior.first -> {
                som?.startTone(ToneGenerator.TONE_PROP_BEEP2, 600)
                TreinoService.vibrar(contexto)
            }
            pos.restanteS in 1..3 -> som?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
        }
    }

    BackHandler { if (c.encerrado) vm.fecharCircuito() else confirmarFim = true }
    if (confirmarFim) {
        AlertDialog(
            onDismissRequest = { confirmarFim = false },
            title = { Text("Encerrar o circuito?") },
            text = { Text("O que já terminou fica marcado no treino; o esforço pela metade, não.") },
            confirmButton = { TextButton(onClick = { confirmarFim = false; vm.encerrarCircuito() }) { Text("Encerrar") } },
            dismissButton = { TextButton(onClick = { confirmarFim = false }) { Text("Continuar") } },
        )
    }

    val esquema = MaterialTheme.colorScheme
    val (fundo, texto) = when {
        c.encerrado -> esquema.surface to esquema.onSurface
        fase.tipo == TipoFase.TRABALHO -> esquema.primaryContainer to esquema.onPrimaryContainer
        fase.tipo == TipoFase.DESCANSO -> esquema.tertiaryContainer to esquema.onTertiaryContainer
        else -> esquema.surfaceVariant to esquema.onSurfaceVariant
    }
    val nome = { p: Int -> ui.exercicios.getOrNull(c.participantes[p])?.nome(dados.catalogo) ?: "" }

    Column(
        Modifier.fillMaxSize().background(fundo).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "${c.config.formato.rotulo} · ${ui.treinoNome}",
            style = MaterialTheme.typography.titleMedium,
            color = texto,
        )
        if (c.encerrado) {
            Concluido(c, aoVoltar = vm::fecharCircuito)
            return@Column
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (c.decorridoMs(agora) / (Circuito.duracaoTotalS(c.fases) * 1000f)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.weight(0.5f))
        Text(rotuloFase(c, fase), style = MaterialTheme.typography.headlineSmall, color = texto, fontWeight = FontWeight.SemiBold)
        Text(
            Formatos.cronometro(pos.restanteS.toLong()),
            fontSize = 96.sp,
            fontWeight = FontWeight.Bold,
            color = if (c.pausadoEm != null) texto.copy(alpha = 0.5f) else texto,
        )
        if (c.pausadoEm != null) Text("Pausado", color = texto)
        Spacer(Modifier.height(16.dp))
        if (fase.exercicio != null) {
            val p = fase.exercicio!!
            val e = ui.exercicios.getOrNull(c.participantes[p])
            if (fase.tipo == TipoFase.DESCANSO || fase.tipo == TipoFase.PREPARO) {
                Text("A seguir", style = MaterialTheme.typography.labelLarge, color = texto)
            }
            Text(nome(p), style = MaterialTheme.typography.headlineMedium, color = texto, textAlign = TextAlign.Center)
            e?.let { alvo(it, c.config) }?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.titleLarge, color = texto)
            }
            if (fase.tipo == TipoFase.TRABALHO && c.participantes.size > 1) {
                Text(
                    "Depois: " + nome((p + 1) % c.participantes.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = texto.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            // AMRAP: a lista toda, em volta.
            Text("Voltas: ${c.voltas}", style = MaterialTheme.typography.headlineMedium, color = texto)
            Spacer(Modifier.height(8.dp))
            c.participantes.forEachIndexed { p, ex ->
                val e = ui.exercicios.getOrNull(ex)
                Text(
                    listOfNotNull(nome(p), e?.let { alvo(it, c.config) }?.takeIf { it.isNotEmpty() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyLarge,
                    color = texto,
                    textAlign = TextAlign.Center,
                )
            }
            if (fase.tipo == TipoFase.TRABALHO) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = vm::voltaDoCircuito, enabled = c.pausadoEm == null, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Text("Volta completa", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { confirmarFim = true }, modifier = Modifier.weight(1f)) { Text("Encerrar", color = texto) }
            FilledTonalButton(
                onClick = { if (c.pausadoEm != null) vm.continuarCircuito() else vm.pausarCircuito() },
                modifier = Modifier.weight(1f),
            ) { Text(if (c.pausadoEm != null) "Continuar" else "Pausar") }
        }
    }
}

private fun rotuloFase(c: CircuitoUi, fase: Circuito.Fase): String = when (fase.tipo) {
    TipoFase.PREPARO -> "Prepare-se"
    TipoFase.DESCANSO -> "Descanso"
    TipoFase.TRABALHO -> when (c.config.formato) {
        FormatoCircuito.TABATA -> "Rodada ${fase.rodada} de ${c.config.rodadas}"
        FormatoCircuito.EMOM -> (if (c.config.trabalhoS == 60) "Minuto" else "Intervalo") + " ${fase.rodada} de ${c.config.rodadas}"
        FormatoCircuito.AMRAP -> "Tempo restante"
    }
}

@Composable
private fun Concluido(c: CircuitoUi, aoVoltar: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Circuito concluído", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            listOfNotNull(
                c.voltas.takeIf { c.config.formato == FormatoCircuito.AMRAP }?.let { if (it == 1) "1 volta" else "$it voltas" },
                c.seriesGravadas.let { if (it == 1) "1 série marcada no treino" else "$it séries marcadas no treino" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            "Confira os valores no treino antes de finalizar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = aoVoltar) { Text("Voltar ao treino") }
    }
}

