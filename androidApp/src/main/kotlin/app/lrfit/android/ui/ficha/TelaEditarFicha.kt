package app.lrfit.android.ui.ficha

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.AvisoRascunho
import app.lrfit.android.ui.GuardarRascunho
import app.lrfit.android.ui.Rascunhos
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.treino.TelaEscolherExercicio
import app.lrfit.shared.domain.DiasSemana
import app.lrfit.android.ui.exercicios.DetalheExercicio
import app.lrfit.android.ui.exercicios.NomeComInfo
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.treino.Catalogo

/** RF01 — Montar ou editar a ficha manualmente (ou trocar por uma importada do PDF). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaEditarFicha(
    ui: EditorFichaUi,
    catalogo: Catalogo,
    vm: EditorFichaViewModel,
    aoSalvar: () -> Unit,
    aoVoltar: () -> Unit,
    /** Exercicio novo criado pela usuaria: o app inclui no catalogo em memoria. */
    aoCriarExercicio: (Exercicio) -> Unit,
    /** Escolher o PDF de uma ficha nova (substitui a atual ao salvar a importacao). */
    aoImportarPdf: () -> Unit,
    /** Caminho do PDF original da ficha no Storage (nulo = a ficha nao veio de PDF guardado). */
    pdfOriginal: String? = null,
) {
    val treino = ui.ficha.treinos.getOrNull(ui.treinoAtual)
    // Se o Android fechar o app no meio da edicao, as alteracoes voltam ao abrir o editor de novo.
    GuardarRascunho(
        ui.chaveRascunho,
        if (ui.alterada) Rascunhos.json.encodeToString(app.lrfit.shared.domain.Ficha.serializer(), ui.ficha) else null,
    )

    val novo = ui.novoExercicio
    if (novo != null) {
        TelaNovoExercicio(
            ui = novo,
            catalogo = catalogo,
            vm = vm,
            aoSalvar = { vm.salvarNovoExercicio(catalogo.exercicios.values.filter { !it.arquivado }, aoCriarExercicio) },
            textoSalvar = if (ui.trocandoItem != null) "Salvar e trocar" else "Salvar e adicionar ao treino",
        )
        return
    }

    val trocandoItem = ui.trocandoItem
    val itemTrocado = trocandoItem?.let { treino?.itens?.getOrNull(it) }
    if (itemTrocado != null) {
        val noTreino = treino?.itens.orEmpty().map { it.exercicioId }.toSet()
        TelaEscolherExercicio(
            titulo = "Trocar exercício",
            subtitulo = "No lugar de " + catalogo.nomeItem(itemTrocado),
            exercicios = catalogo.exercicios.values.filter { !it.arquivado && it.id !in noTreino }.sortedBy { it.nome.lowercase() },
            catalogo = catalogo,
            aoEscolher = { vm.trocarItem(trocandoItem, it, catalogo.exercicios[itemTrocado.exercicioId]) },
            aoVoltar = { vm.abrirTrocaItem(null) },
            aoCriar = vm::abrirNovoExercicio,
        )
        return
    }

    if (ui.escolhendoExercicio) {
        TelaEscolherExercicio(
            titulo = "Adicionar exercício",
            subtitulo = treino?.let { "Treino ${it.nome}" },
            exercicios = catalogo.exercicios.values.filter { !it.arquivado }.sortedBy { it.nome.lowercase() },
            catalogo = catalogo,
            aoEscolher = { vm.adicionarExercicio(it.id) },
            aoVoltar = { vm.abrirEscolhaExercicio(false) },
            aoCriar = vm::abrirNovoExercicio,
        )
        return
    }

    var confirmarSaida by rememberSaveable { mutableStateOf(false) }
    var confirmarRemocao by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    val sair = { if (ui.alterada) confirmarSaida = true else aoVoltar() }
    BackHandler(onBack = sair)

    info?.let { id ->
        catalogo.exercicios[id]?.let {
            val nomeFicha = treino?.itens?.firstOrNull { item -> item.exercicioId == id }?.nomeExibicao
            DetalheExercicio(it, catalogo, nomeFicha) { info = null }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (ui.ficha.id == null) "Nova ficha" else "Editar ficha") },
                navigationIcon = {
                    IconButton(onClick = sair) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
                actions = {
                    if (ui.salvando) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).width(24.dp))
                    } else {
                        TextButton(onClick = { vm.salvar(aoSalvar) }) { Text("Salvar") }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (ui.erro != null) Mensagem(ui.erro, erro = true)
                    if (ui.recuperado) AvisoRascunho("Descartar alterações", vm::descartarRascunho)
                    OutlinedTextField(
                        value = ui.ficha.nome,
                        onValueChange = vm::alterarNomeFicha,
                        label = { Text("Nome da ficha") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // Ciclo de treino: semana atual no Inicio e comparacao entre ciclos na Evolucao.
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        app.lrfit.android.ui.perfil.CampoData(
                            "Início do ciclo",
                            ui.ficha.inicioCiclo?.let(app.lrfit.android.ui.ciclo.CiclosApp::dataIso),
                            vm::alterarInicioCiclo,
                            Modifier.weight(1f),
                            permitirVazio = true,
                        )
                        app.lrfit.android.ui.perfil.CampoDecimal(
                            "Duração",
                            ui.ficha.semanas?.toString().orEmpty(),
                            vm::alterarSemanasCiclo,
                            Modifier.weight(1f),
                            sufixo = "semanas",
                            decimal = false,
                        )
                    }
                    Text(
                        "O ciclo começa no dia da importação, se não escolher outro. Com a duração, o Início mostra a semana " +
                            "do ciclo e avisa quando ele está acabando.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = aoImportarPdf, modifier = Modifier.fillMaxWidth()) {
                        Text(if (ui.ficha.id == null) "Importar do PDF" else "Importar nova ficha do PDF")
                    }
                    if (pdfOriginal != null && ui.ficha.id != null) BotaoPdfOriginal(pdfOriginal)
                }
            }
            item {
                PrimaryScrollableTabRow(selectedTabIndex = ui.treinoAtual.coerceIn(0, ui.ficha.treinos.size)) {
                    ui.ficha.treinos.forEachIndexed { i, t ->
                        Tab(
                            selected = i == ui.treinoAtual,
                            onClick = { vm.selecionarTreino(i) },
                            text = { Text("Treino ${t.nome.ifBlank { "?" }}") },
                        )
                    }
                    Tab(selected = false, onClick = vm::adicionarTreino, text = { Text("+ Treino") })
                }
            }
            if (treino == null) {
                item {
                    Text(
                        "Adicione um treino para começar.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = treino.nome,
                            onValueChange = vm::alterarNomeTreino,
                            label = { Text("Nome do treino (ex.: A, Costas e bíceps)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("Dias da semana (opcional)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DiasSemana.NOMES_CURTOS.forEach { (dia, nome) ->
                                FilterChip(
                                    selected = dia in treino.diasSemana,
                                    onClick = { vm.alternarDia(dia) },
                                    label = { Text(nome) },
                                )
                            }
                        }
                    }
                }
                itemsIndexed(treino.itens) { i, item ->
                    CartaoItem(
                        nome = catalogo.nomeItem(item),
                        nomeCadastro = catalogo.nomeExercicio(item.exercicioId),
                        aoInfo = { info = item.exercicioId },
                        item = item,
                        primeiro = i == 0,
                        ultimo = i == treino.itens.lastIndex,
                        aoAlterar = { f -> vm.alterarItem(i, f) },
                        aoMover = { d -> vm.moverItem(i, d) },
                        aoTrocar = { vm.abrirTrocaItem(i) },
                        aoRemover = { vm.removerItem(i) },
                    )
                }
                item {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.abrirEscolhaExercicio(true) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Adicionar exercício")
                        }
                        OutlinedButton(onClick = { confirmarRemocao = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Remover treino ${treino.nome}")
                        }
                    }
                }
            }
        }
    }

    if (confirmarSaida) {
        AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Descartar alterações?") },
            text = { Text("As mudanças na ficha não foram salvas.") },
            confirmButton = { TextButton(onClick = { confirmarSaida = false; aoVoltar() }) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { confirmarSaida = false }) { Text("Continuar editando") } },
        )
    }
    if (confirmarRemocao && treino != null) {
        AlertDialog(
            onDismissRequest = { confirmarRemocao = false },
            title = { Text("Remover o treino ${treino.nome}?") },
            text = { Text("Os treinos já feitos continuam no histórico.") },
            confirmButton = {
                TextButton(onClick = { confirmarRemocao = false; vm.removerTreinoAtual() }) { Text("Remover") }
            },
            dismissButton = { TextButton(onClick = { confirmarRemocao = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun CartaoItem(
    nome: String,
    nomeCadastro: String,
    aoInfo: () -> Unit,
    item: ItemTreino,
    primeiro: Boolean,
    ultimo: Boolean,
    aoAlterar: ((ItemTreino) -> ItemTreino) -> Unit,
    aoMover: (Int) -> Unit,
    aoTrocar: () -> Unit,
    aoRemover: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NomeComInfo(nome, MaterialTheme.typography.titleMedium, aoInfo, Modifier.weight(1f))
                IconButton(onClick = { aoMover(-1) }, enabled = !primeiro) {
                    Icon(painterResource(R.drawable.ic_subir), contentDescription = "Mover para cima")
                }
                IconButton(onClick = { aoMover(1) }, enabled = !ultimo) {
                    Icon(painterResource(R.drawable.ic_descer), contentDescription = "Mover para baixo")
                }
                IconButton(onClick = aoTrocar) {
                    Icon(painterResource(R.drawable.ic_trocar), contentDescription = "Trocar exercício")
                }
                IconButton(onClick = aoRemover) {
                    Icon(painterResource(R.drawable.ic_remover), contentDescription = "Remover exercício")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoNumero(
                    rotulo = "Séries",
                    valor = item.series.toString(),
                    aoMudar = { t -> t.toIntOrNull()?.let { n -> aoAlterar { it.copy(series = n.coerceIn(1, 20)) } } },
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = item.repsAlvo.orEmpty(),
                    onValueChange = { t -> aoAlterar { it.copy(repsAlvo = t) } },
                    label = { Text("Repetições") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoNumero(
                    rotulo = "Carga (kg)",
                    valor = item.cargaAlvoKg?.let(Formatos::numero).orEmpty(),
                    decimal = true,
                    aoMudar = { t -> aoAlterar { it.copy(cargaAlvoKg = Formatos.lerNumero(t)) } },
                    modifier = Modifier.weight(1f),
                )
                CampoNumero(
                    rotulo = "Descanso (s)",
                    valor = item.descansoS?.toString().orEmpty(),
                    aoMudar = { t -> aoAlterar { it.copy(descansoS = t.toIntOrNull()?.coerceIn(0, 900)) } },
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = item.nomeExibicao.orEmpty(),
                onValueChange = { t -> aoAlterar { it.copy(nomeExibicao = t.take(80).ifEmpty { null }) } },
                label = { Text("Nome na ficha (opcional)") },
                placeholder = { Text(nomeCadastro) },
                supportingText = if (item.nomeExibicao.isNullOrBlank()) null else {
                    { Text("Exercício do cadastro: " + nomeCadastro) }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = item.observacao.orEmpty(),
                onValueChange = { t -> aoAlterar { it.copy(observacao = t) } },
                label = { Text("Observação (ex.: banco no 4)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Campo numerico que guarda o texto digitado enquanto a pessoa edita
 * (assim "22," nao vira "22" no meio da digitacao).
 */
@Composable
private fun CampoNumero(
    rotulo: String,
    valor: String,
    aoMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
) {
    var texto by rememberSaveable { mutableStateOf(valor) }
    // Valor mudou por fora (outro treino, item movido): mostra o novo. Campo vazio fica vazio
    // enquanto a pessoa digita.
    if (texto.isNotEmpty() && Formatos.lerNumero(texto) != Formatos.lerNumero(valor)) texto = valor
    OutlinedTextField(
        value = texto,
        onValueChange = { t ->
            val permitido = if (decimal) t.all { it.isDigit() || it == ',' || it == '.' } else t.all { it.isDigit() }
            if (permitido && t.length <= 6) {
                texto = t
                aoMudar(t)
            }
        },
        label = { Text(rotulo) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}
