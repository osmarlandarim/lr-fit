package app.lrfit.android.ui.sugestao

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.exercicios.DetalheExercicio
import app.lrfit.android.ui.exercicios.NomeComInfo
import app.lrfit.android.ui.exercicios.rotulo
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.android.ui.treino.TelaEscolherExercicio
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Sugestao
import app.lrfit.shared.domain.TipoDia
import app.lrfit.shared.domain.UltimaCarga

/** RF02 — Treino por tipo de dia: escolhe o tipo, ajusta a lista sugerida e inicia. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TelaMontarTreino(
    vm: SugestaoViewModel,
    ui: SugestaoUi,
    dados: DadosTreino,
    iniciando: Boolean,
    erro: String?,
    aoIniciar: () -> Unit,
    aoVoltar: () -> Unit,
    /** Salva os musculos escolhidos como tipo de dia; [aoTerminar] recebe o erro, ou nulo se deu certo. */
    aoSalvarTipo: (nome: String, aoTerminar: (String?) -> Unit) -> Unit = { _, fim -> fim(null) },
    /** Apaga um tipo de dia criado pela usuaria. */
    aoExcluirTipo: (tipo: TipoDia, aoTerminar: (String?) -> Unit) -> Unit = { _, fim -> fim(null) },
) {
    val catalogo = dados.catalogo
    if (ui.escolhendoExercicio) {
        TelaEscolherExercicio(
            titulo = "Adicionar exercício",
            subtitulo = ui.nome,
            exercicios = catalogo.exercicios.values.filter { !it.arquivado }.sortedBy { it.nome.lowercase() },
            catalogo = catalogo,
            aoEscolher = { vm.adicionar(it.id, dados) },
            aoVoltar = { vm.abrirEscolha(false) },
        )
        return
    }

    BackHandler(onBack = aoVoltar)

    var info by remember { mutableStateOf<Exercicio?>(null) }
    info?.let { DetalheExercicio(it, catalogo) { info = null } }

    var salvandoTipo by remember { mutableStateOf(false) }
    if (salvandoTipo) {
        DialogoSalvarTipo(
            existentes = catalogo.tiposDia.map { it.nome },
            aoSalvar = aoSalvarTipo,
            aoFechar = { salvandoTipo = false },
        )
    }
    var excluindoTipo by remember { mutableStateOf<TipoDia?>(null) }
    excluindoTipo?.let { tipo ->
        DialogoExcluirTipo(tipo, aoExcluir = aoExcluirTipo, aoFechar = { excluindoTipo = null })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (ui.funcional) "Treino funcional" else "Treino por tipo de dia") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
        bottomBar = {
            if (ui.itens.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = aoIniciar,
                        enabled = !iniciando,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    ) {
                        Text(
                            if (iniciando) "Iniciando…"
                            else "Iniciar treino (${ui.itens.size} ${if (ui.itens.size == 1) "exercício" else "exercícios"})",
                        )
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (erro != null) item { Mensagem(erro, erro = true) }

            if (ui.funcional) item {
                Text(
                    "Exercícios funcionais variados, com descanso curto. Troque, reordene ou toque em " +
                        "\"Sugerir de novo\" para outra combinação.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("O que vai treinar hoje?", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // O funcional tem o seu proprio cartao no Inicio.
                        dados.catalogo.tiposDia.filter { !it.funcional }.forEach { tipo ->
                            FilterChip(
                                selected = ui.tipo?.id == tipo.id,
                                onClick = { vm.escolherTipo(tipo, dados) },
                                label = { Text(tipo.nome) },
                            )
                        }
                        FilterChip(
                            selected = ui.personalizado,
                            onClick = { vm.escolherPersonalizado(dados) },
                            label = { Text("Escolher músculos") },
                        )
                    }
                    ui.tipo?.takeIf { it.proprio }?.let { tipo ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Tipo criado por você: " + tipo.musculos.joinToString(", ") { catalogo.nomeMusculo(it) },
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { excluindoTipo = tipo }) { Text("Excluir tipo") }
                        }
                    }
                }
            }

            if (ui.personalizado) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Músculos", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            catalogo.musculos.values.forEach { m ->
                                FilterChip(
                                    selected = m.id in ui.musculos,
                                    onClick = { vm.alternarMusculo(m.id, dados) },
                                    label = { Text(m.nome) },
                                )
                            }
                        }
                        if (ui.musculos.isNotEmpty()) {
                            TextButton(onClick = { salvandoTipo = true }, contentPadding = PaddingValues(0.dp)) {
                                Text("Salvar estes músculos como tipo de dia")
                            }
                        }
                    }
                }
            }

            if (!ui.algumaEscolha) {
                item {
                    Text(
                        "Escolha o tipo do dia. O app sugere de ${Sugestao.MINIMO} a ${Sugestao.MAXIMO} exercícios, " +
                            "primeiro os da sua ficha, com as séries e repetições da última vez.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (ui.funcional || ui.musculos.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Quantos exercícios", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { vm.alterarQuantidade(-1, dados) }, enabled = ui.quantidade > Sugestao.MINIMO) {
                            Icon(painterResource(R.drawable.ic_menos), contentDescription = "Menos exercícios")
                        }
                        Text(ui.quantidade.toString(), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { vm.alterarQuantidade(1, dados) }, enabled = ui.quantidade < Sugestao.MAXIMO) {
                            Icon(painterResource(R.drawable.ic_mais), contentDescription = "Mais exercícios")
                        }
                    }
                }
                if (ui.itens.isEmpty()) {
                    item {
                        Text(
                            if (ui.funcional) "Nenhum exercício funcional no catálogo. Adicione manualmente."
                            else "Nenhum exercício do catálogo para esses músculos. Adicione manualmente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(ui.itens, key = { _, it -> it.exercicioId }) { i, item ->
                    val exercicio = catalogo.exercicios[item.exercicioId]
                    val ultima = UltimaCarga.buscar(dados.historico, item.exercicioId)?.series?.firstOrNull()
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                NomeComInfo(
                                    catalogo.nomeItem(item),
                                    MaterialTheme.typography.titleSmall,
                                    { info = exercicio },
                                )
                                Text(
                                    listOfNotNull(
                                        "${item.series} × ${item.repsAlvo ?: "—"}",
                                        exercicio?.let { catalogo.nomeMusculo(it.musculoPrincipal) },
                                        exercicio?.equipamento?.takeIf { it != Equipamento.OUTRO }?.rotulo(),
                                        ultima?.let { "última: " + Formatos.serie(it) },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { vm.mover(i, -1) }, enabled = i > 0) {
                                Icon(painterResource(R.drawable.ic_subir), contentDescription = "Mover para cima")
                            }
                            IconButton(onClick = { vm.mover(i, 1) }, enabled = i < ui.itens.lastIndex) {
                                Icon(painterResource(R.drawable.ic_descer), contentDescription = "Mover para baixo")
                            }
                            IconButton(onClick = { vm.remover(i) }) {
                                Icon(painterResource(R.drawable.ic_remover), contentDescription = "Remover exercício")
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.abrirEscolha(true) }, modifier = Modifier.weight(1f)) {
                            Text("Adicionar exercício")
                        }
                        TextButton(onClick = { vm.refazer(dados) }) { Text("Sugerir de novo") }
                    }
                }
            }
        }
    }
}

/** RF02 — Nome do tipo de dia novo, com os musculos escolhidos. */
@Composable
private fun DialogoSalvarTipo(
    existentes: List<String>,
    aoSalvar: (nome: String, aoTerminar: (String?) -> Unit) -> Unit,
    aoFechar: () -> Unit,
) {
    var nome by remember { mutableStateOf("") }
    var salvando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    val limpo = nome.trim()
    val repetido = existentes.any { it.equals(limpo, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = { if (!salvando) aoFechar() },
        title = { Text("Salvar tipo de dia") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "O tipo aparece junto com os outros e monta o treino com estes músculos.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = nome,
                    onValueChange = { nome = it.take(MAXIMO_NOME_TIPO); erro = null },
                    label = { Text("Nome (ex.: Glúteo e posterior)") },
                    singleLine = true,
                    isError = repetido,
                    supportingText = if (repetido) ({ Text("Já existe um tipo com esse nome.") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    salvando = true
                    aoSalvar(limpo) { e ->
                        salvando = false
                        if (e == null) aoFechar() else erro = e
                    }
                },
                enabled = limpo.isNotEmpty() && !repetido && !salvando,
            ) { Text(if (salvando) "Salvando…" else "Salvar") }
        },
        dismissButton = { TextButton(onClick = aoFechar, enabled = !salvando) { Text("Cancelar") } },
    )
}

/** RF02 — Confirma a exclusao de um tipo de dia criado pela usuaria. */
@Composable
private fun DialogoExcluirTipo(
    tipo: TipoDia,
    aoExcluir: (tipo: TipoDia, aoTerminar: (String?) -> Unit) -> Unit,
    aoFechar: () -> Unit,
) {
    var excluindo by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!excluindo) aoFechar() },
        title = { Text("Excluir o tipo \u201c${tipo.nome}\u201d?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Os treinos já feitos com ele continuam no histórico, mas passam a aparecer como \u201cTreino livre\u201d.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    excluindo = true
                    aoExcluir(tipo) { e ->
                        excluindo = false
                        if (e == null) aoFechar() else erro = e
                    }
                },
                enabled = !excluindo,
            ) { Text(if (excluindo) "Excluindo…" else "Excluir") }
        },
        dismissButton = { TextButton(onClick = aoFechar, enabled = !excluindo) { Text("Cancelar") } },
    )
}

private const val MAXIMO_NOME_TIPO = 30
