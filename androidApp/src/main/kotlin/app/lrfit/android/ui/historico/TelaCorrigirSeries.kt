package app.lrfit.android.ui.historico

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.perfil.CampoDecimal
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.android.ui.treino.TelaEscolherExercicio
import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.CorrecaoSeries
import app.lrfit.shared.domain.Funcional
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import java.util.UUID

/**
 * Uma serie na tela, com o texto digitado nos campos. No cardio: [peso] = minutos, [reps] = km;
 * no funcional por tempo: [peso] = segundos.
 */
private data class Linha(val serie: Serie, val peso: String, val reps: String)

private fun linhaDe(s: Serie, medida: TipoMedida): Linha {
    val duracao = s.duracaoS
    return when {
        duracao != null && medida == TipoMedida.TEMPO -> Linha(s, duracao.toString(), "")
        duracao != null -> Linha(s, Cardio.minutos(duracao).toString(), s.distanciaKm?.let(Formatos::numero).orEmpty())
        else -> Linha(s, Formatos.numero(s.pesoKg), s.reps.toString())
    }
}

/**
 * RF08 — Corrigir as series de um treino ja feito: carga e repeticoes, apagar uma serie lancada
 * por engano, incluir uma que faltou ou um exercicio que ficou de fora.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaCorrigirSeries(
    sessao: Sessao,
    dados: DadosTreino,
    salvando: Boolean,
    erro: String?,
    aoSalvar: (List<Serie>) -> Unit,
    aoVoltar: () -> Unit,
) {
    fun medidaDe(exercicioId: String) = Funcional.medida(dados.catalogo.exercicios[exercicioId])
    val iniciais = remember(sessao.id) { sessao.series.sortedBy { it.feitaEmMillis }.map { linhaDe(it, medidaDe(it.exercicioId)) } }
    var linhas by remember(sessao.id) { mutableStateOf(iniciais) }
    var escolhendo by remember { mutableStateOf(false) }
    var confirmarSaida by remember { mutableStateOf(false) }
    var erroLocal by remember { mutableStateOf<String?>(null) }
    val mudou = linhas != iniciais

    fun ehCardio(exercicioId: String) = Cardio.eh(dados.catalogo.exercicios[exercicioId])

    fun incluir(exercicioId: String, base: Serie?, previstoId: String?) {
        val series = linhas.map { it.serie }
        val nova = Serie(
            exercicioId = exercicioId,
            numero = 0,
            pesoKg = base?.pesoKg ?: 0.0,
            reps = base?.reps ?: 10,
            feitaEmMillis = CorrecaoSeries.horarioNova(series, exercicioId, sessao.inicioMillis),
            exercicioPrevistoId = previstoId,
            id = UUID.randomUUID().toString(),
        ).let { s ->
            when (medidaDe(exercicioId)) {
                TipoMedida.TEMPO_DISTANCIA -> Cardio.serie(s, base?.duracaoS?.let(Cardio::minutos) ?: Cardio.MINUTOS_PADRAO, base?.distanciaKm)
                TipoMedida.TEMPO -> Funcional.serieTempo(s, base?.duracaoS ?: Funcional.SEGUNDOS_PADRAO)
                TipoMedida.REPS -> Funcional.serieReps(s, base?.reps ?: 10)
                TipoMedida.CARGA_REPS -> s
            }
        }
        linhas = (linhas + linhaDe(nova, medidaDe(exercicioId))).sortedBy { it.serie.feitaEmMillis }
        erroLocal = null
    }

    fun salvar() {
        val prontas = linhas.map { l ->
            val nome = dados.catalogo.nomeExercicio(l.serie.exercicioId)
            if (ehCardio(l.serie.exercicioId)) {
                val minutos = l.peso.trim().toIntOrNull()
                val km = l.reps.trim().takeIf { it.isNotEmpty() }?.let { Formatos.lerNumero(it) ?: -1.0 }
                Cardio.validar(minutos, km)?.let { msg ->
                    erroLocal = "$nome: $msg"
                    return
                }
                return@map Cardio.serie(l.serie, minutos!!, km)
            }
            when (medidaDe(l.serie.exercicioId)) {
                TipoMedida.TEMPO -> {
                    val segundos = l.peso.trim().toIntOrNull()
                    Funcional.validarSegundos(segundos)?.let { msg ->
                        erroLocal = "$nome: $msg"
                        return
                    }
                    return@map Funcional.serieTempo(l.serie, segundos!!)
                }
                TipoMedida.REPS -> {
                    val reps = l.reps.trim().toIntOrNull()
                    Funcional.validarReps(reps)?.let { msg ->
                        erroLocal = "$nome: $msg"
                        return
                    }
                    return@map Funcional.serieReps(l.serie, reps!!)
                }
                else -> Unit
            }
            val peso = Formatos.lerNumero(l.peso)
            val reps = l.reps.trim().toIntOrNull()
            CorrecaoSeries.validar(peso, reps)?.let { msg ->
                erroLocal = "$nome: $msg"
                return
            }
            l.serie.copy(pesoKg = peso!!, reps = reps!!, duracaoS = null, distanciaKm = null)
        }
        erroLocal = null
        aoSalvar(prontas)
    }

    val sair = { if (mudou && !salvando) confirmarSaida = true else aoVoltar() }

    if (escolhendo) {
        val presentes = linhas.map { it.serie.exercicioId }.toSet()
        TelaEscolherExercicio(
            titulo = "Incluir exercício",
            exercicios = dados.catalogo.exercicios.values.filter { !it.arquivado && it.id !in presentes },
            catalogo = dados.catalogo,
            aoEscolher = { e ->
                // Comeca com a carga da ultima vez em que foi feito antes deste treino.
                val ultima = dados.historico
                    .filter { it.id != sessao.id && it.inicioMillis < sessao.inicioMillis }
                    .firstNotNullOfOrNull { s -> s.series.lastOrNull { it.exercicioId == e.id } }
                incluir(e.id, ultima, null)
                escolhendo = false
            },
            aoVoltar = { escolhendo = false },
        )
        return
    }

    BackHandler(onBack = sair)

    if (confirmarSaida) {
        AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Descartar as correções?") },
            text = { Text("Nada foi salvo ainda. O treino continua como estava.") },
            confirmButton = {
                TextButton(onClick = { confirmarSaida = false; aoVoltar() }) { Text("Descartar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarSaida = false }) { Text("Continuar corrigindo") }
            },
        )
    }

    // Exercicios na ordem em que foram feitos
    val porExercicio = linhas.groupBy { it.serie.exercicioId }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Corrigir séries")
                        Text(
                            dados.nomeSessao(sessao) + " · " + Datas.formatar(sessao.inicioMillis, "dd/MM/yyyy"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = sair) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)) {
                (erroLocal ?: erro)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = ::salvar,
                    enabled = !salvando,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    if (salvando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Salvar correções")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    if (sessao.series.isEmpty()) {
                        "Este treino foi registrado só com o tempo. Inclua os exercícios e as séries que você fez."
                    } else {
                        "Mude a carga e as repetições, apague uma série lançada por engano ou inclua uma que faltou. " +
                            "Os recordes deste treino são recalculados ao salvar."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(porExercicio.entries.toList(), key = { it.key }) { (exercicioId, doExercicio) ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(dados.catalogo.nomeExercicio(exercicioId), style = MaterialTheme.typography.titleMedium)
                        doExercicio.forEachIndexed { i, l ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${i + 1}", Modifier.width(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val medida = medidaDe(exercicioId)
                                val cardio = medida == TipoMedida.TEMPO_DISTANCIA
                                if (medida != TipoMedida.REPS) {
                                    CampoDecimal(
                                        rotulo = if (cardio || medida == TipoMedida.TEMPO) "Tempo" else "Carga",
                                        texto = l.peso,
                                        aoMudar = { t -> linhas = linhas.map { if (it.serie.id == l.serie.id) it.copy(peso = t) else it } },
                                        sufixo = when (medida) {
                                            TipoMedida.TEMPO_DISTANCIA -> "min"
                                            TipoMedida.TEMPO -> "s"
                                            else -> "kg"
                                        },
                                        decimal = medida == TipoMedida.CARGA_REPS,
                                        modifier = Modifier.weight(if (medida == TipoMedida.TEMPO) 1.8f else 1f),
                                    )
                                }
                                if (medida != TipoMedida.TEMPO) {
                                    CampoDecimal(
                                        rotulo = if (cardio) "Distância" else "Reps",
                                        texto = l.reps,
                                        aoMudar = { t -> linhas = linhas.map { if (it.serie.id == l.serie.id) it.copy(reps = t) else it } },
                                        sufixo = if (cardio) "km" else null,
                                        decimal = cardio,
                                        modifier = Modifier.weight(
                                            when (medida) {
                                                TipoMedida.REPS -> 1.8f
                                                TipoMedida.TEMPO_DISTANCIA -> 1f
                                                else -> 0.8f
                                            },
                                        ),
                                    )
                                }
                                IconButton(onClick = { linhas = linhas.filter { it.serie.id != l.serie.id } }) {
                                    Icon(painterResource(R.drawable.ic_remover), contentDescription = "Apagar a série ${i + 1}")
                                }
                            }
                        }
                        TextButton(
                            onClick = {
                                val ultima = doExercicio.last()
                                val base = if (ehCardio(exercicioId)) {
                                    ultima.serie.copy(
                                        duracaoS = (ultima.peso.trim().toIntOrNull() ?: Cardio.MINUTOS_PADRAO) * 60,
                                        distanciaKm = Formatos.lerNumero(ultima.reps),
                                    )
                                } else if (medidaDe(exercicioId) == TipoMedida.TEMPO) {
                                    ultima.serie.copy(duracaoS = ultima.peso.trim().toIntOrNull() ?: Funcional.SEGUNDOS_PADRAO)
                                } else ultima.serie.copy(
                                    pesoKg = Formatos.lerNumero(ultima.peso) ?: ultima.serie.pesoKg,
                                    reps = ultima.reps.trim().toIntOrNull() ?: ultima.serie.reps,
                                )
                                incluir(exercicioId, base, ultima.serie.exercicioPrevistoId)
                            },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("+ Incluir série") }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { escolhendo = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Incluir exercício")
                }
            }
        }
    }
}
