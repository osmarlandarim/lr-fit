package app.lrfit.android.ui.sessao

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.android.ui.treino.TelaEscolherExercicio
import app.lrfit.shared.domain.Execucao
import kotlinx.coroutines.delay

/** RF04 / RF05 / RF06 — Tela do treino em andamento. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaSessao(ui: SessaoUi, dados: DadosTreino, vm: SessaoViewModel, aoSair: () -> Unit) {
    val trocando = ui.trocando
    if (trocando != null) {
        val exercicio = ui.exercicios[trocando]
        val previsto = dados.catalogo.exercicios[exercicio.previstoId]
        val alternativas = previsto?.let {
            listOf(it).filter { exercicio.trocado } +
                Execucao.alternativas(it, dados.catalogo.exercicios.values, dados.historico).filter { e -> e.id != exercicio.executadoId }
        }.orEmpty()
        TelaEscolherExercicio(
            titulo = "Trocar exercício",
            subtitulo = "No lugar de ${dados.catalogo.nomeExercicio(exercicio.previstoId)}",
            exercicios = alternativas,
            catalogo = dados.catalogo,
            filtrarPorMusculo = false,
            aoEscolher = { vm.trocar(trocando, it.id) },
            aoVoltar = { vm.abrirTroca(null) },
            detalhe = { e ->
                when {
                    e.id == exercicio.previstoId -> "Voltar ao da ficha"
                    else -> vm.ultimaCarga(e.id)?.series?.firstOrNull()?.let { "Última: ${Formatos.cargaReps(it.pesoKg, it.reps)}" }
                }
            },
        )
        return
    }

    // RF06: tela ligada durante o treino.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var confirmarFim by rememberSaveable { mutableStateOf(false) }
    var confirmarDescarte by rememberSaveable { mutableStateOf(false) }
    BackHandler { aoSair() }

    var agora by androidx.compose.runtime.remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            agora = System.currentTimeMillis()
            delay(250)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Treino ${ui.treinoNome}")
                        Text(
                            Formatos.cronometro((agora - ui.inicioMillis) / 1000),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = aoSair) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar ao início") }
                },
                actions = {
                    if (ui.finalizando) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp))
                    } else {
                        TextButton(onClick = { confirmarFim = true }) { Text("Finalizar") }
                    }
                },
            )
        },
        bottomBar = {
            val descanso = ui.descanso
            if (descanso != null) {
                BarraDescanso(descanso, agora, aoAjustar = vm::ajustarDescanso, aoPular = vm::pularDescanso)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ui.erro != null) {
                item { Mensagem(ui.erro, erro = true) }
            }
            itemsIndexed(ui.exercicios) { i, ex ->
                CartaoExercicio(
                    ex = ex,
                    nome = dados.catalogo.nomeExercicio(ex.executadoId),
                    nomePrevisto = dados.catalogo.nomeExercicio(ex.previstoId),
                    aoTrocar = { vm.abrirTroca(i) },
                    aoAlterarPeso = { s, t -> vm.alterarPeso(i, s, t) },
                    aoAlterarReps = { s, t -> vm.alterarReps(i, s, t) },
                    aoSomarPeso = { s, d -> vm.somarPeso(i, s, d) },
                    aoSomarReps = { s, d -> vm.somarReps(i, s, d) },
                    aoMarcar = { s -> vm.alternarFeita(i, s) },
                    aoAdicionarSerie = { vm.adicionarSerie(i) },
                    aoRemoverSerie = { vm.removerUltimaSerie(i) },
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { confirmarFim = true }, enabled = !ui.finalizando, modifier = Modifier.fillMaxWidth()) {
                        Text("Finalizar treino")
                    }
                    TextButton(onClick = { confirmarDescarte = true }, enabled = !ui.finalizando, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancelar treino")
                    }
                }
            }
        }
    }

    if (confirmarFim) {
        val feitas = ui.exercicios.sumOf { e -> e.series.count { it.feita } }
        val total = ui.exercicios.sumOf { it.series.size }
        AlertDialog(
            onDismissRequest = { confirmarFim = false },
            title = { Text("Finalizar treino?") },
            text = {
                Text(
                    if (feitas < total) "Você fez $feitas de $total séries. As séries não marcadas não serão registradas."
                    else "Todas as $total séries foram feitas.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmarFim = false; vm.finalizar() }) { Text("Finalizar") } },
            dismissButton = { TextButton(onClick = { confirmarFim = false }) { Text("Continuar treinando") } },
        )
    }
    if (confirmarDescarte) {
        AlertDialog(
            onDismissRequest = { confirmarDescarte = false },
            title = { Text("Cancelar o treino?") },
            text = { Text("As séries registradas neste treino serão apagadas.") },
            confirmButton = {
                TextButton(onClick = { confirmarDescarte = false; vm.descartar(aoSair) }) { Text("Apagar treino") }
            },
            dismissButton = { TextButton(onClick = { confirmarDescarte = false }) { Text("Voltar") } },
        )
    }
}

@Composable
private fun CartaoExercicio(
    ex: ExercicioUi,
    nome: String,
    nomePrevisto: String,
    aoTrocar: () -> Unit,
    aoAlterarPeso: (Int, String) -> Unit,
    aoAlterarReps: (Int, String) -> Unit,
    aoSomarPeso: (Int, Int) -> Unit,
    aoSomarReps: (Int, Int) -> Unit,
    aoMarcar: (Int) -> Unit,
    aoAdicionarSerie: () -> Unit,
    aoRemoverSerie: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = if (ex.concluido) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(nome, style = MaterialTheme.typography.titleMedium)
                    val detalhes = listOfNotNull(
                        "${ex.series.size} × ${ex.repsAlvo ?: "—"}",
                        ex.descansoS?.let { "descanso ${it}s" },
                    ).joinToString(" · ")
                    Text(detalhes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (ex.trocado) {
                        Text("No lugar de $nomePrevisto", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (!ex.observacao.isNullOrBlank()) {
                        Text(ex.observacao, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (ex.series.none { it.feita }) {
                    TextButton(onClick = aoTrocar) {
                        Icon(painterResource(R.drawable.ic_trocar), contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Trocar")
                    }
                }
            }
            HorizontalDivider()
            ex.series.forEachIndexed { i, s ->
                LinhaSerie(
                    s = s,
                    aoAlterarPeso = { aoAlterarPeso(i, it) },
                    aoAlterarReps = { aoAlterarReps(i, it) },
                    aoSomarPeso = { aoSomarPeso(i, it) },
                    aoSomarReps = { aoSomarReps(i, it) },
                    aoMarcar = { aoMarcar(i) },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = aoAdicionarSerie) { Text("+ Série") }
                if (ex.series.size > 1 && !ex.series.last().feita) {
                    TextButton(onClick = aoRemoverSerie) { Text("− Série") }
                }
            }
        }
    }
}

@Composable
private fun LinhaSerie(
    s: SerieUi,
    aoAlterarPeso: (String) -> Unit,
    aoAlterarReps: (String) -> Unit,
    aoSomarPeso: (Int) -> Unit,
    aoSomarReps: (Int) -> Unit,
    aoMarcar: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${s.numero}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(20.dp))
            Ajuste(
                valor = s.pesoTexto,
                rotulo = "kg",
                decimal = true,
                habilitado = !s.feita,
                aoMudar = aoAlterarPeso,
                aoSomar = aoSomarPeso,
                modifier = Modifier.weight(1.15f),
            )
            Ajuste(
                valor = s.repsTexto,
                rotulo = "reps",
                decimal = false,
                habilitado = !s.feita,
                aoMudar = aoAlterarReps,
                aoSomar = aoSomarReps,
                modifier = Modifier.weight(1f),
            )
            FilledIconToggleButton(checked = s.feita, onCheckedChange = { aoMarcar() }) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = if (s.feita) "Desmarcar série" else "Marcar série como feita")
            }
        }
        Row(Modifier.padding(start = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.ultima?.let { (kg, reps) -> "Última: ${Formatos.cargaReps(kg, reps)}" } ?: "Primeira vez",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (s.recorde) {
                Icon(
                    painterResource(R.drawable.ic_trofeu),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp),
                )
                Text("Recorde!", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold)
            }
            if (s.pendente) {
                Text("salvando…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Campo com botoes − e + (RF04). */
@Composable
private fun Ajuste(
    valor: String,
    rotulo: String,
    decimal: Boolean,
    habilitado: Boolean,
    aoMudar: (String) -> Unit,
    aoSomar: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { aoSomar(-1) }, enabled = habilitado, modifier = Modifier.size(32.dp)) {
            Icon(painterResource(R.drawable.ic_menos), contentDescription = "Diminuir $rotulo", modifier = Modifier.size(18.dp))
        }
        OutlinedTextField(
            value = valor,
            onValueChange = aoMudar,
            enabled = habilitado,
            singleLine = true,
            label = { Text(rotulo) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { aoSomar(1) }, enabled = habilitado, modifier = Modifier.size(32.dp)) {
            Icon(painterResource(R.drawable.ic_mais), contentDescription = "Aumentar $rotulo", modifier = Modifier.size(18.dp))
        }
    }
}

/** RF05 — Cronometro de descanso fixo no rodape. Vibra ao terminar. */
@Composable
private fun BarraDescanso(descanso: Descanso, agora: Long, aoAjustar: (Int) -> Unit, aoPular: () -> Unit) {
    val restanteMs = (descanso.fimMillis - agora).coerceAtLeast(0)
    val terminou = restanteMs == 0L
    val contexto = LocalContext.current
    LaunchedEffect(descanso.fimMillis, terminou) {
        if (terminou) vibrar(contexto)
    }
    Surface(tonalElevation = 6.dp, color = if (terminou) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            LinearProgressIndicator(
                progress = { (restanteMs / (descanso.totalS * 1000f)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (terminou) "Descanso terminado" else "Descanso ${Formatos.cronometro((restanteMs + 999) / 1000)}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (descanso.proximo != null) {
                        Text("Próximo: ${descanso.proximo}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!terminou) {
                    TextButton(onClick = { aoAjustar(-15) }) { Text("−15s") }
                    TextButton(onClick = { aoAjustar(15) }) { Text("+15s") }
                }
                TextButton(onClick = aoPular) { Text(if (terminou) "OK" else "Pular") }
            }
        }
    }
}

private fun vibrar(contexto: Context) {
    val vibrador = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        (contexto.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        contexto.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    vibrador.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
}
