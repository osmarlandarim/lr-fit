package app.lrfit.android.ui.inicio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.exercicios.DetalheExercicio
import app.lrfit.android.ui.exercicios.NomeComInfo
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.DiasSemana
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.domain.UltimaCarga

/** Ver o treino da ficha sem iniciar: exercicios, series, descanso, observacoes e ultima carga. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaVerTreino(
    treino: Treino,
    dados: DadosTreino,
    iniciando: Boolean,
    /** Nulo quando ja existe um treino em andamento. */
    aoIniciar: (() -> Unit)?,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    var info by rememberSaveable { mutableStateOf<Int?>(null) }
    info?.let { i ->
        val item = treino.itens.getOrNull(i)
        val exercicio = item?.let { dados.catalogo.exercicios[it.exercicioId] }
        if (exercicio != null) DetalheExercicio(exercicio, dados.catalogo, item.nomeExibicao) { info = null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Treino ${treino.nome}")
                        Text(
                            listOf("${treino.itens.size} exercícios", DiasSemana.resumo(treino.diasSemana))
                                .filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
        bottomBar = {
            if (aoIniciar != null) {
                Button(
                    onClick = aoIniciar,
                    enabled = !iniciando,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                ) { Text(if (iniciando) "Iniciando…" else "Iniciar treino") }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(treino.itens) { i, item ->
                val ultima = UltimaCarga.buscar(dados.historico, item.exercicioId)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${i + 1}.  ",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            NomeComInfo(dados.catalogo.nomeItem(item), MaterialTheme.typography.titleMedium, { info = i }, Modifier.weight(1f))
                        }
                        Text(
                            listOfNotNull(
                                "${item.series} × ${item.repsAlvo ?: "—"}",
                                item.cargaAlvoKg?.let { "carga ${Formatos.kg(it)}" },
                                item.descansoS?.let { descanso(it) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        ultima?.series?.let { series ->
                            Text(
                                "Última vez (${Datas.formatar(ultima.dataMillis, "dd/MM")}): " +
                                    series.joinToString(", ") { Formatos.cargaReps(it.pesoKg, it.reps) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        item.observacao?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private fun descanso(s: Int): String = when {
    s == 0 -> "sem descanso"
    s % 60 == 0 -> "descanso ${s / 60} min"
    s > 60 -> "descanso ${s / 60} min ${s % 60} s"
    else -> "descanso $s s"
}
