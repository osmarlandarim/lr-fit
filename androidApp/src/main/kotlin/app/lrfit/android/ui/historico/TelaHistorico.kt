package app.lrfit.android.ui.historico

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.sessao.Numero
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.Evolucao
import app.lrfit.shared.domain.Sessao
import java.time.LocalDate
import java.time.YearMonth

/**
 * RF08 — Historico: calendario do mes com os dias treinados na cor do treino (A, B, C...),
 * contadores do mes e, como alternativa, a lista cronologica.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaHistorico(
    dados: DadosTreino,
    /** Meta de treinos por semana (RF09); nula = qualquer semana com treino conta. */
    metaSemanal: Int?,
    mes: YearMonth,
    aoMudarMes: (YearMonth) -> Unit,
    emLista: Boolean,
    aoMudarModo: (Boolean) -> Unit,
    aoAbrirSessao: (String) -> Unit,
    aoVoltar: () -> Unit,
    mostrarVoltar: Boolean = true,
) {
    BackHandler(onBack = aoVoltar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Histórico") },
                navigationIcon = {
                    if (mostrarVoltar) {
                        IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                    }
                },
            )
        },
    ) { padding ->
        val porDia = Evolucao.porDia(dados.historico) { Datas.dia(it).toEpochDay() }
        var diaEscolhido by rememberSaveable { mutableStateOf<Long?>(null) }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = !emLista, onClick = { aoMudarModo(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Calendário") }
                    SegmentedButton(selected = emLista, onClick = { aoMudarModo(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Lista") }
                }
            }
            if (dados.historico.isEmpty()) {
                item {
                    Text(
                        "Nenhum treino finalizado ainda. Os treinos aparecem aqui ao finalizar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (emLista) {
                // historico ja vem do mais recente para o mais antigo
                val porMes = dados.historico.groupBy { YearMonth.from(Datas.dia(it.inicioMillis)) }
                porMes.forEach { (m, sessoes) ->
                    item(key = "mes-$m") {
                        Text(nomeMes(m), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(sessoes, key = { it.id }) { s -> CartaoSessao(s, dados) { aoAbrirSessao(s.id) } }
                }
            } else {
                item {
                    CabecalhoMes(mes, aoMudarMes = {
                        diaEscolhido = null
                        aoMudarMes(it)
                    })
                }
                item {
                    Calendario(mes, porDia, dados, diaEscolhido) { dia ->
                        val sessoes = porDia[dia].orEmpty()
                        when (sessoes.size) {
                            0 -> diaEscolhido = null
                            1 -> aoAbrirSessao(sessoes.first().id)
                            else -> diaEscolhido = dia
                        }
                    }
                }
                val escolhidas = diaEscolhido?.let { porDia[it] }.orEmpty()
                if (escolhidas.isNotEmpty()) {
                    item {
                        Text(
                            Datas.formatar(LocalDate.ofEpochDay(diaEscolhido!!), "EEEE, dd 'de' MMMM").replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    items(escolhidas, key = { it.id }) { s -> CartaoSessao(s, dados) { aoAbrirSessao(s.id) } }
                }
                item { Legenda(dados) }
                item { Contadores(dados, mes, metaSemanal) }
            }
        }
    }
}

private fun nomeMes(m: YearMonth): String =
    Datas.formatar(m.atDay(1), "MMMM 'de' yyyy").replaceFirstChar { it.uppercase() }

@Composable
private fun CabecalhoMes(mes: YearMonth, aoMudarMes: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { aoMudarMes(mes.minusMonths(1)) }) {
            Icon(painterResource(R.drawable.ic_anterior), contentDescription = "Mês anterior")
        }
        Text(nomeMes(mes), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        IconButton(onClick = { aoMudarMes(mes.plusMonths(1)) }, enabled = mes < YearMonth.now()) {
            Icon(painterResource(R.drawable.ic_proximo), contentDescription = "Próximo mês")
        }
    }
}

private val DIAS = listOf("S", "T", "Q", "Q", "S", "S", "D")

@Composable
private fun Calendario(
    mes: YearMonth,
    porDia: Map<Long, List<Sessao>>,
    dados: DadosTreino,
    escolhido: Long?,
    aoTocar: (Long) -> Unit,
) {
    val hoje = LocalDate.now()
    val primeiro = mes.atDay(1)
    val vazios = primeiro.dayOfWeek.value - 1 // segunda = 0
    val celulas = vazios + mes.lengthOfMonth()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row {
            DIAS.forEach { d ->
                Text(
                    d,
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        for (semana in 0 until (celulas + 6) / 7) {
            Row {
                for (col in 0 until 7) {
                    val n = semana * 7 + col - vazios + 1
                    Box(Modifier.weight(1f).aspectRatio(0.85f), contentAlignment = Alignment.Center) {
                        if (n in 1..mes.lengthOfMonth()) {
                            val data = mes.atDay(n)
                            Dia(data, porDia[data.toEpochDay()].orEmpty(), dados, data == hoje, data.toEpochDay() == escolhido) {
                                aoTocar(data.toEpochDay())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dia(data: LocalDate, sessoes: List<Sessao>, dados: DadosTreino, hoje: Boolean, escolhido: Boolean, aoTocar: () -> Unit) {
    val primeira = sessoes.firstOrNull()
    val letras = sessoes.map { dados.letraTreino(it.treinoId) }.distinct().joinToString("+")
    val descricao = buildString {
        append(Datas.formatar(data, "d 'de' MMMM"))
        if (sessoes.isNotEmpty()) append(", ").append(sessoes.joinToString { dados.nomeSessao(it) })
    }
    Column(
        Modifier
            .clickable(enabled = sessoes.isNotEmpty(), onClick = aoTocar)
            .semantics(mergeDescendants = true) { contentDescription = descricao }
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var circulo = Modifier.size(34.dp)
        if (primeira != null) circulo = circulo.background(CoresTreino.cor(dados, primeira.treinoId), CircleShape)
        if (hoje || escolhido) {
            circulo = circulo.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
        }
        Box(circulo, contentAlignment = Alignment.Center) {
            Text(
                data.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (primeira != null) CoresTreino.texto(dados, primeira.treinoId) else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            letras,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun Legenda(dados: DadosTreino) {
    val treinos = dados.ficha?.treinos.orEmpty()
    if (treinos.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        treinos.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Bolinha(CoresTreino.cor(dados, t.id))
                Text("Treino ${t.nome}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Contadores(dados: DadosTreino, mes: YearMonth, meta: Int?) {
    val inicio = Datas.inicio(mes.atDay(1))
    val fim = Datas.inicio(mes.plusMonths(1).atDay(1))
    val doMes = dados.historico.filter { it.inicioMillis in inicio until fim }
    val resumo = Evolucao.resumo(dados.historico, inicio, fim, dados.catalogo.exercicios)
    val seguidas = Evolucao.semanasSeguidas(dados.historico, System.currentTimeMillis(), Datas.inicioDaSemana, minimo = meta ?: 1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Numero("Treinos no mês", resumo.treinos.toString(), Modifier.weight(1f))
            Numero(if (meta != null) "Semanas na meta" else "Semanas seguidas", seguidas.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Numero("Volume no mês", Formatos.kg(resumo.volumeKg), Modifier.weight(1f))
            Numero("Recordes no mês", resumo.recordes.toString(), Modifier.weight(1f))
        }
        val frequencia = Evolucao.frequenciaPorTreino(doMes)
        if (frequencia.isNotEmpty()) {
            Text("Frequência por treino", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                frequencia.entries.sortedBy { dados.letraTreino(it.key) }.forEach { (treinoId, n) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Bolinha(CoresTreino.cor(dados, treinoId))
                        Text("${dados.nomeTreino(treinoId)}: ${n}×", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
