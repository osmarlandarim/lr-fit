package app.lrfit.android.ui.historico

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.mapa.BotaoCompartilharResumo
import app.lrfit.android.ui.mapa.SecaoMapaMuscular
import app.lrfit.android.ui.sessao.Numero
import app.lrfit.android.ui.sessao.NotaCalorias
import app.lrfit.android.ui.sessao.CaloriasTreino
import app.lrfit.android.ui.sessao.textoFrequencia
import app.lrfit.android.ui.sessao.textoCalorias
import app.lrfit.shared.domain.Calorias
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.Execucao
import app.lrfit.shared.domain.Sessao

/** RF08 — Resumo de um treino do historico, com as series de cada exercicio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaDetalheSessao(
    sessao: Sessao,
    dados: DadosTreino,
    aoAbrirExercicio: (String) -> Unit,
    /** RF08 — Abre o ajuste de data, hora e duracao. */
    aoAjustarHorario: () -> Unit,
    /** RF08 — Abre a correcao das series. */
    aoCorrigirSeries: () -> Unit,
    /** RF08 — Pede a exclusao do treino (com confirmacao). */
    aoExcluir: () -> Unit,
    aoVoltar: () -> Unit,
    /** Calorias do treino (pelos batimentos ou estimadas). */
    calorias: CaloriasTreino,
    /** Comeca agora um treino igual a este; nulo quando ja ha um treino em andamento. */
    aoRepetir: (() -> Unit)? = null,
    /** O treino novo esta sendo criado. */
    iniciando: Boolean = false,
    /** Erro ao comecar o treino novo. */
    erroRepetir: String? = null,
) {
    BackHandler(onBack = aoVoltar)
    val resumo = Execucao.resumo(sessao.series, sessao.inicioMillis, sessao.fimOuUltimaSerie(), dados.catalogo.exercicios)
    val kcal = calorias.kcal
    // Exercicios na ordem em que foram feitos
    val porExercicio = sessao.series.sortedBy { it.feitaEmMillis }.groupBy { it.exercicioId }
    var confirmarRepetir by rememberSaveable { mutableStateOf(false) }
    if (confirmarRepetir && aoRepetir != null) {
        val n = porExercicio.size
        AlertDialog(
            onDismissRequest = { confirmarRepetir = false },
            title = { Text("Fazer este treino de novo?") },
            text = {
                Text(
                    "Começa agora um treino com ${if (n == 1) "o mesmo exercício" else "os mesmos $n exercícios"}, " +
                        "na mesma ordem e com o mesmo número de séries. As cargas vêm da última vez que você fez cada um.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmarRepetir = false; aoRepetir() }) { Text("Começar") }
            },
            dismissButton = { TextButton(onClick = { confirmarRepetir = false }) { Text("Cancelar") } },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(dados.nomeSessao(sessao))
                        Text(
                            Datas.formatar(sessao.inicioMillis, "EEEE, dd/MM/yyyy 'às' HH:mm").replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
                actions = {
                    IconButton(onClick = aoExcluir) {
                        Icon(painterResource(R.drawable.ic_remover), contentDescription = "Excluir treino")
                    }
                    if (resumo.series > 0) {
                        BotaoCompartilharResumo(
                            titulo = dados.nomeSessao(sessao),
                            subtitulo = Datas.formatar(sessao.inicioMillis, "EEEE, dd/MM/yyyy").replaceFirstChar { it.uppercase() },
                            resumo = resumo,
                            catalogo = dados.catalogo,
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
            // Pedal, corrida...: so cardio, sem "fazer de novo" e com distancia no lugar do volume.
            val cardio = dados.soCardio(sessao)
            val km = sessao.series.sumOf { it.distanciaKm ?: 0.0 }
            if (porExercicio.isNotEmpty() && !cardio) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = { confirmarRepetir = true },
                            enabled = aoRepetir != null && !iniciando,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(painterResource(R.drawable.ic_tocar), contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(if (iniciando) "Começando…" else "Fazer este treino de novo", Modifier.padding(start = 8.dp))
                        }
                        if (aoRepetir == null) {
                            Text(
                                "Termine o treino em andamento para começar outro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        erroRepetir?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Numero("Duração", Formatos.duracao(resumo.duracaoMillis), Modifier.weight(1f))
                    if (cardio) {
                        if (km > 0) Numero("Distância", "${Formatos.numero(km)} km", Modifier.weight(1f))
                    } else {
                        Numero("Volume", Formatos.kg(resumo.volumeKg), Modifier.weight(1f))
                    }
                    if (kcal != null) Numero("Calorias", textoCalorias(kcal), Modifier.weight(1f))
                }
            }
            if (cardio) {
                val movimentoS = sessao.series.sumOf { it.duracaoS ?: 0 }
                app.lrfit.shared.domain.AtividadeExterna.velocidadeKmH(km, movimentoS)?.let { v ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Numero("Em movimento", Formatos.duracao(movimentoS * 1000L), Modifier.weight(1f))
                            Numero("Velocidade média", "${Formatos.numero(v)} km/h", Modifier.weight(1f))
                        }
                    }
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Numero("Exercícios", resumo.exercicios.toString(), Modifier.weight(1f))
                        Numero("Séries", resumo.series.toString(), Modifier.weight(1f))
                        Numero("Recordes", resumo.recordes.toString(), Modifier.weight(1f))
                    }
                }
            }
            if (resumo.cardioMillis > 0 && !cardio) {
                item { Text("Cardio: " + Formatos.duracao(resumo.cardioMillis), style = MaterialTheme.typography.bodyLarge) }
            }
            sessao.fcMedia?.let { media -> item { Text(textoFrequencia(media, sessao.fcMax), style = MaterialTheme.typography.bodyLarge) } }
            item { NotaCalorias(kcal, pelosBatimentos = calorias.pelosBatimentos) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = aoCorrigirSeries) { Text("Corrigir séries") }
                    TextButton(onClick = aoAjustarHorario) { Text("Ajustar data e duração") }
                }
            }
            if (porExercicio.isEmpty()) {
                item {
                    Text(
                        "Nenhuma série registrada neste treino.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(porExercicio.entries.toList(), key = { it.key }) { (exercicioId, series) ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(dados.catalogo.nomeExercicio(exercicioId), style = MaterialTheme.typography.titleMedium)
                        series.firstNotNullOfOrNull { it.exercicioPrevistoId }?.let { previsto ->
                            Text(
                                "No lugar de ${dados.catalogo.nomeExercicio(previsto)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        series.forEachIndexed { i, s ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(Formatos.serie(s), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                if (s.recorde) {
                                    Icon(
                                        painterResource(R.drawable.ic_trofeu),
                                        contentDescription = "Recorde",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        TextButton(onClick = { aoAbrirExercicio(exercicioId) }, contentPadding = PaddingValues(0.dp)) {
                            Text("Ver evolução")
                        }
                    }
                }
            }
            // RF14 — mesma figura do resumo do treino.
            if (resumo.musculos.isNotEmpty()) {
                item { Text("Músculos trabalhados", style = MaterialTheme.typography.titleLarge) }
                item { SecaoMapaMuscular(resumo.musculos, dados.catalogo) }
            }
            // Pedal, corrida, esteira...: mapa pelo tempo, separado do volume da academia.
            val cargasCardio = app.lrfit.shared.domain.MapaCardio.calcular(sessao.series, dados.catalogo.exercicios)
            if (cargasCardio.isNotEmpty()) {
                item { Text("Músculos no cardio", style = MaterialTheme.typography.titleLarge) }
                item { app.lrfit.android.ui.mapa.SecaoMapaCardio(cargasCardio, dados.catalogo) }
            }
        }
    }
}
