package app.lrfit.android.ui.ficha

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.treino.TelaEscolherExercicio
import app.lrfit.shared.domain.CasamentoExercicio.Tipo
import app.lrfit.shared.domain.DiasSemana
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.treino.Catalogo

/** RF01 — Revisao da ficha lida do PDF antes de salvar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaImportarFicha(
    ui: ImportarFichaUi,
    catalogo: Catalogo,
    vm: ImportarFichaViewModel,
    /** Ja existe ficha ativa (sera arquivada ao salvar). */
    temFichaAtual: Boolean,
    aoCriarExercicio: (Exercicio) -> Unit,
    aoSalvar: () -> Unit,
    aoVoltar: () -> Unit,
) {
    val sairDescartando = {
        vm.limpar()
        aoVoltar()
    }

    when {
        ui.lendo -> {
            BackHandler(onBack = sairDescartando)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator()
                    Text("Lendo o PDF…")
                }
            }
            return
        }
        ui.erroLeitura != null -> {
            BackHandler(onBack = sairDescartando)
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Mensagem(ui.erroLeitura, erro = true)
                Button(onClick = sairDescartando, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }
            }
            return
        }
    }

    val treino = ui.treinos.getOrNull(ui.treinoAtual)
    val ativos = catalogo.exercicios.values.filter { !it.arquivado }

    val trocando = ui.trocando
    if (trocando != null && treino != null) {
        val item = treino.itens.getOrNull(trocando)
        TelaEscolherExercicio(
            titulo = "Escolher exercício",
            subtitulo = item?.let { "No PDF: ${it.importado.nome}" },
            exercicios = ativos.sortedBy { it.nome.lowercase() },
            catalogo = catalogo,
            filtrarPorMusculo = false,
            aoEscolher = { vm.usarExercicio(trocando, it.id) },
            aoVoltar = { vm.abrirTroca(null) },
            aoCriar = { busca, musculo -> vm.marcarNovo(trocando, busca, musculo) },
        )
        return
    }

    var confirmarSaida by rememberSaveable { mutableStateOf(false) }
    var confirmarRemocao by rememberSaveable { mutableStateOf(false) }
    BackHandler { confirmarSaida = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Importar ficha") },
                navigationIcon = {
                    IconButton(onClick = { confirmarSaida = true }) {
                        Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar")
                    }
                },
                actions = {
                    if (ui.salvando) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).width(24.dp))
                    } else {
                        TextButton(onClick = { vm.salvar(catalogo, aoCriarExercicio, aoSalvar) }) { Text("Salvar") }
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
                    if (ui.escaneado) {
                        Mensagem(
                            "Este PDF é uma imagem (escaneado). Li as letras da imagem: confira os nomes, as séries e as repetições antes de salvar.",
                            erro = false,
                        )
                    }
                    val itens = ui.treinos.flatMap { it.itens }
                    val conferir = itens.count { it.tipo == Tipo.PARECIDO }
                    val novos = itens.count { it.tipo == Tipo.NOVO }
                    Text(
                        buildString {
                            append("Encontrei ${ui.treinos.size} ${if (ui.treinos.size == 1) "treino" else "treinos"} ")
                            append("com ${itens.size} exercícios. ")
                            if (conferir > 0) append("Confira os $conferir marcados com ≈. ")
                            if (novos > 0) append("$novos ${if (novos == 1) "será criado" else "serão criados"} como exercício novo. ")
                            if (temFichaAtual) append("Ao salvar, esta vira sua ficha ativa e a atual fica arquivada (o histórico continua).")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = ui.nomeFicha,
                        onValueChange = vm::alterarNome,
                        label = { Text("Nome da ficha") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                PrimaryScrollableTabRow(selectedTabIndex = ui.treinoAtual.coerceIn(0, (ui.treinos.size - 1).coerceAtLeast(0))) {
                    ui.treinos.forEachIndexed { i, t ->
                        Tab(selected = i == ui.treinoAtual, onClick = { vm.selecionarTreino(i) }, text = { Text("Treino ${t.nome}") })
                    }
                }
            }
            if (treino != null) {
                treino.titulo?.let { titulo ->
                    item {
                        Text(titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
                if (treino.diasSemana.isNotEmpty()) {
                    item {
                        Text(
                            "Agenda: " + DiasSemana.resumo(treino.diasSemana),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                itemsIndexed(treino.itens) { i, item ->
                    CartaoImportado(
                        item = item,
                        catalogo = catalogo,
                        aoConfirmar = { vm.confirmar(i) },
                        aoTrocar = { vm.abrirTroca(i) },
                        aoAjustarNovo = { vm.abrirAjusteNovo(i) },
                        aoRemover = { vm.removerItem(i) },
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { confirmarRemocao = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) { Text("Não importar o treino ${treino.nome}") }
                }
            }
        }
    }

    val ajustando = ui.ajustandoNovo
    val itemNovo = ajustando?.let { treino?.itens?.getOrNull(it) }
    if (ajustando != null && itemNovo != null) {
        DialogoNovoExercicio(
            item = itemNovo,
            catalogo = catalogo,
            aoConfirmar = { musculo, equipamento -> vm.ajustarNovo(ajustando, musculo, equipamento) },
            aoCancelar = { vm.abrirAjusteNovo(null) },
        )
    }
    if (confirmarSaida) {
        AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Descartar a importação?") },
            text = { Text("Nada foi salvo ainda. Sua ficha atual continua como está.") },
            confirmButton = { TextButton(onClick = { confirmarSaida = false; sairDescartando() }) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { confirmarSaida = false }) { Text("Continuar revisando") } },
        )
    }
    if (confirmarRemocao && treino != null) {
        AlertDialog(
            onDismissRequest = { confirmarRemocao = false },
            title = { Text("Não importar o treino ${treino.nome}?") },
            confirmButton = { TextButton(onClick = { confirmarRemocao = false; vm.removerTreinoAtual() }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { confirmarRemocao = false }) { Text("Cancelar") } },
        )
    }
}

/** Cores dos estados: verde = igual, ambar = conferir, azul = novo (sempre com simbolo e texto). */
private val VERDE = Color(0xFF2E7D32)
private val AMBAR = Color(0xFFB26A00)

@Composable
private fun CartaoImportado(
    item: ItemRevisao,
    catalogo: Catalogo,
    aoConfirmar: () -> Unit,
    aoTrocar: () -> Unit,
    aoAjustarNovo: () -> Unit,
    aoRemover: () -> Unit,
) {
    val p = item.importado
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.nome, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(
                            "${p.series} × ${p.repsAlvo ?: "?"}",
                            if (p.superserie) "supersérie" else p.descansoS?.let { "descanso ${descanso(it)}" },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = aoRemover) {
                    Icon(painterResource(R.drawable.ic_remover), contentDescription = "Não importar este exercício")
                }
            }
            val (simbolo, cor, texto) = when (item.tipo) {
                Tipo.IGUAL -> Triple("✓", VERDE, ligado(catalogo, item))
                Tipo.PARECIDO -> Triple("≈", AMBAR, ligado(catalogo, item) + "?")
                Tipo.NOVO -> Triple(
                    "+",
                    MaterialTheme.colorScheme.primary,
                    "Novo · " + listOf(
                        item.musculo?.let(catalogo::nomeMusculo) ?: "escolha o músculo",
                        NOMES_EQUIPAMENTO[item.equipamento] ?: "",
                    ).joinToString(" · "),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
                Text("$simbolo ", color = cor, fontWeight = FontWeight.Bold)
                Text(texto, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                when (item.tipo) {
                    Tipo.PARECIDO -> TextButton(onClick = aoConfirmar) { Text("É esse") }
                    Tipo.NOVO -> TextButton(onClick = aoAjustarNovo) { Text("Ajustar") }
                    Tipo.IGUAL -> Unit
                }
                TextButton(onClick = aoTrocar) { Text("Trocar") }
            }
        }
    }
}

/** Exercicio do cadastro ligado; o nome do PDF e o que aparece na ficha. */
private fun ligado(catalogo: Catalogo, item: ItemRevisao): String {
    val nome = catalogo.nomeExercicio(item.exercicioId.orEmpty())
    return if (ImportarFichaViewModel.nomeNaFicha(item, catalogo) == null) nome else "Ligado a " + nome
}

private fun descanso(s: Int): String = when {
    s == 0 -> "sem"
    s % 60 == 0 -> "${s / 60} min"
    s > 60 -> "${s / 60} min ${s % 60} s"
    else -> "$s s"
}

@Composable
private fun DialogoNovoExercicio(
    item: ItemRevisao,
    catalogo: Catalogo,
    aoConfirmar: (String?, Equipamento) -> Unit,
    aoCancelar: () -> Unit,
) {
    var musculo by rememberSaveable(item.importado.nome) { mutableStateOf(item.musculo) }
    var equipamento by rememberSaveable(item.importado.nome) { mutableStateOf(item.equipamento) }
    AlertDialog(
        onDismissRequest = aoCancelar,
        title = { Text(item.importado.nome) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Será criado na sua lista de exercícios.", style = MaterialTheme.typography.bodySmall)
                Text("Músculo principal", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    catalogo.musculos.values.sortedBy { it.nome }.forEach { m ->
                        FilterChip(selected = musculo == m.id, onClick = { musculo = m.id }, label = { Text(m.nome) })
                    }
                }
                Text("Equipamento", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NOMES_EQUIPAMENTO.forEach { (eq, nome) ->
                        FilterChip(selected = equipamento == eq, onClick = { equipamento = eq }, label = { Text(nome) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { aoConfirmar(musculo, equipamento) }, enabled = musculo != null) { Text("OK") } },
        dismissButton = { TextButton(onClick = aoCancelar) { Text("Cancelar") } },
    )
}
