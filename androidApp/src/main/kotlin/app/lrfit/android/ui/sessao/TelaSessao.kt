package app.lrfit.android.ui.sessao

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.descanso.Descanso
import app.lrfit.android.ui.musica.BotaoAppMusica
import app.lrfit.android.ui.musica.MiniPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.Exercicio
import app.lrfit.android.ui.ficha.FormularioExercicio
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.exercicios.DetalheExercicio
import app.lrfit.android.ui.exercicios.NomeComInfo
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.historico.nomeSessao
import app.lrfit.shared.domain.BaseTreino
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.RadioButton
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.android.ui.treino.TelaEscolherExercicio
import app.lrfit.shared.domain.Execucao
import app.lrfit.shared.domain.TipoMedida
import kotlinx.coroutines.delay

/** RF04 / RF05 / RF06 — Tela do treino em andamento. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaSessao(
    ui: SessaoUi,
    dados: DadosTreino,
    vm: SessaoViewModel,
    aoSair: () -> Unit,
    /** Ficha salva com um exercicio incluido ou trocado durante o treino. */
    aoMudarFicha: (Ficha) -> Unit = {},
    /** Exercicio criado durante o treino (entra no catalogo do app). */
    aoCriarExercicio: (Exercicio) -> Unit = {},
) {
    val novo = ui.novoExercicio
    if (novo != null) {
        FormularioExercicio(
            titulo = "Novo exercício",
            ui = novo,
            catalogo = dados.catalogo,
            aoMudar = vm::editarNovoExercicio,
            textoSalvar = if (ui.trocando != null) "Salvar e trocar" else "Salvar e incluir no treino",
            aoSalvar = { vm.salvarNovoExercicio(aoCriarExercicio, aoMudarFicha) },
            aoVoltar = vm::fecharNovoExercicio,
            chaveRascunho = app.lrfit.android.ui.ficha.CHAVE_EXERCICIO_NOVO,
        )
        return
    }

    val trocando = ui.trocando
    if (trocando != null) {
        val exercicio = ui.exercicios[trocando]
        val previsto = dados.catalogo.exercicios[exercicio.previstoId]
        val alternativas = previsto?.let {
            listOf(it).filter { exercicio.trocado } +
                Execucao.alternativas(it, dados.catalogo.exercicios.values, dados.historico).filter { e -> e.id != exercicio.executadoId }
        }.orEmpty()
        // Primeiro os do mesmo musculo; depois todo o catalogo (ha musculo com um exercicio so).
        val outros = dados.catalogo.exercicios.values
            .filter { e -> !e.arquivado && e.id != exercicio.executadoId && alternativas.none { it.id == e.id } }
            .sortedBy { it.nome.lowercase() }
        val daFicha = vm.podeTrocarNaFicha(trocando)
        var naFicha by rememberSaveable { mutableStateOf(false) }
        TelaEscolherExercicio(
            titulo = "Trocar exercício",
            subtitulo = "No lugar de " + exercicio.nomePrevisto(dados.catalogo),
            exercicios = alternativas + outros,
            catalogo = dados.catalogo,
            aoEscolher = { vm.trocar(trocando, it.id, naFicha = daFicha && naFicha && !dados.offline, aoSalvarFicha = aoMudarFicha) },
            aoVoltar = { vm.abrirTroca(null) },
            aoCriar = { busca, musculo -> vm.abrirNovoExercicio(busca, musculo, daFicha && naFicha) },
            cabecalho = if (!daFicha) null else {
                {
                    OpcaoNaFicha(
                        titulo = "Trocar também na ficha",
                        descricao = "Nos próximos treinos, o escolhido entra no lugar de " + exercicio.nomePrevisto(dados.catalogo) + ".",
                        marcado = naFicha && !dados.offline,
                        ativo = !dados.offline,
                        aoMudar = { naFicha = it },
                    )
                }
            },
            detalhe = { e ->
                when {
                    e.id == exercicio.previstoId -> "Voltar ao da ficha"
                    else -> vm.ultimaCarga(e.id)?.series?.firstOrNull()?.let { "Última: " + Formatos.serie(it) }
                }
            },
        )
        return
    }

    if (ui.incluindo) {
        val presentes = ui.exercicios.map { it.executadoId }.toSet()
        val daFicha = vm.podeIncluirNaFicha()
        var naFicha by rememberSaveable { mutableStateOf(false) }
        TelaEscolherExercicio(
            titulo = "Incluir exercício",
            subtitulo = ui.treinoNome,
            exercicios = dados.catalogo.exercicios.values.filter { !it.arquivado && it.id !in presentes }.sortedBy { it.nome.lowercase() },
            catalogo = dados.catalogo,
            aoEscolher = { vm.incluirExercicio(it.id, naFicha = daFicha && naFicha && !dados.offline, aoSalvarFicha = aoMudarFicha) },
            aoVoltar = { vm.abrirInclusao(false) },
            aoCriar = { busca, musculo -> vm.abrirNovoExercicio(busca, musculo, daFicha && naFicha) },
            cabecalho = if (!daFicha) null else {
                {
                    OpcaoNaFicha(
                        titulo = "Incluir também na ficha",
                        descricao = "Fica no fim de ${ui.treinoNome} nos próximos treinos.",
                        marcado = naFicha && !dados.offline,
                        ativo = !dados.offline,
                        aoMudar = { naFicha = it },
                    )
                }
            },
            detalhe = { e -> vm.ultimaCarga(e.id)?.series?.firstOrNull()?.let { "Última: " + Formatos.serie(it) } },
        )
        return
    }

    val treinoAtivo by vm.treinoAtivo.collectAsStateWithLifecycle()
    val localizacao = pedirPermissoesDoTreino()


    // Funcional, etapa 2 — circuito em tela cheia.
    ui.circuito?.let { c ->
        TelaCircuito(ui, c, dados, vm)
        return
    }
    var configurandoCircuito by rememberSaveable { mutableStateOf(false) }
    val participantes = ui.exercicios.count { !it.cardio }
    if (configurandoCircuito) {
        DialogoCircuito(
            exercicios = participantes,
            aoComecar = { config ->
                configurandoCircuito = false
                vm.iniciarCircuito(config)
            },
            aoFechar = { configurandoCircuito = false },
        )
    }

    var confirmarFim by rememberSaveable { mutableStateOf(false) }
    var saiuDaAcademia by rememberSaveable { mutableStateOf(false) }
    ui.sessaoId?.let { id -> VigiarSaidaDaAcademia(id, localizacao, aoSair = { saiuDaAcademia = true }) }
    if (saiuDaAcademia && !ui.finalizando) {
        DialogoSaiuDaAcademia(
            aoFinalizar = { saiuDaAcademia = false; confirmarFim = true },
            aoContinuar = { saiuDaAcademia = false },
        )
    }
    var confirmarDescarte by rememberSaveable { mutableStateOf(false) }
    // Serie cronometrada: indice do exercicio escolhendo o tempo.
    var cronometrando by rememberSaveable { mutableStateOf<Int?>(null) }
    // Exercicio a remover do treino de hoje (pede confirmacao).
    var removendo by remember { mutableStateOf<String?>(null) }
    removendo?.let { chave ->
        val i = ui.exercicios.indexOfFirst { it.chave == chave }
        val ex = ui.exercicios.getOrNull(i)
        if (ex == null) {
            removendo = null
        } else {
            val feitas = ex.series.count { it.feita }
            AlertDialog(
                onDismissRequest = { removendo = null },
                title = { Text("Remover ${ex.nome(dados.catalogo)}?") },
                text = {
                    Text(
                        "Sai só do treino de hoje; a ficha não muda." + when (feitas) {
                            0 -> ""
                            1 -> " A série já feita será apagada."
                            else -> " As $feitas séries já feitas serão apagadas."
                        },
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.removerExercicio(i)
                        removendo = null
                    }) { Text("Remover", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { removendo = null }) { Text("Voltar") } },
            )
        }
    }
    val avisos = (LocalContext.current.applicationContext as app.lrfit.android.LrFitApp).avisos
    cronometrando?.let { i ->
        val ex = ui.exercicios.getOrNull(i)
        if (ex == null) cronometrando = null else {
            val pendente = ex.series.firstOrNull { !it.feita }
            val sugestao = pendente?.pesoTexto?.trim()?.toIntOrNull()?.takeIf { ex.medida == TipoMedida.TEMPO && it > 0 }
                ?: avisos.ultimoTempoSerieS
            DialogoSerieCronometrada(
                nome = ex.nome(dados.catalogo),
                segundosIniciais = sugestao,
                aoComecar = { s ->
                    cronometrando = null
                    avisos.ultimoTempoSerieS = s
                    vm.cronometrarSerie(i, s)
                },
                aoFechar = { cronometrando = null },
            )
        }
    }
    var escolhendoBase by rememberSaveable { mutableStateOf(false) }
    // Ordem dos exercicios: segurar e arrastar o cartao.
    val lista = androidx.compose.foundation.lazy.rememberLazyListState()
    val escopo = androidx.compose.runtime.rememberCoroutineScope()
    val vibracao = androidx.compose.ui.platform.LocalHapticFeedback.current
    val arraste = androidx.compose.runtime.remember(lista) {
        Arraste(
            lista = lista,
            escopo = escopo,
            aoComecar = { vibracao.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
            aoMover = { de, para ->
                val chaves = vm.ui.value.exercicios.map { it.chave }
                vm.moverExercicio(chaves.indexOf(de), chaves.indexOf(para))
            },
        )
    }
    arraste.chaves = ui.exercicios.map { it.chave }.toSet()

    val prefsTreino = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.lrfit.android.LrFitApp).preferenciasTreino
    val rolagemInteligente by prefsTreino.rolagemInteligente.collectAsStateWithLifecycle()
    val recordeAoVivo by prefsTreino.recordeAoVivo.collectAsStateWithLifecycle()
    val opcoesDeBase = androidx.compose.runtime.remember(ui.sessaoId) { vm.opcoesDeBase() }
    // Itens da lista antes do primeiro exercicio (mesmas condicoes da LazyColumn abaixo).
    val inicioExercicios = listOf(
        ui.erro != null,
        true,
        ui.avisoFicha != null,
        opcoesDeBase.isNotEmpty() && ui.exercicios.any { e -> e.series.any { !it.feita } },
        ui.exercicios.size > 1,
    ).count { it }

    // Rolagem inteligente: terminou as series de um exercicio -> rola ate o proximo com series a fazer.
    val completos = ui.exercicios.filter { ex -> ex.series.isNotEmpty() && ex.series.all { it.feita } }.map { it.chave }.toSet()
    var completosAntes by androidx.compose.runtime.remember(ui.sessaoId) { mutableStateOf(completos) }
    LaunchedEffect(completos) {
        val acabou = completos - completosAntes
        completosAntes = completos
        if (!rolagemInteligente || acabou.isEmpty() || arraste.chave != null || ui.circuito != null) return@LaunchedEffect
        val exercicios = ui.exercicios
        val i = exercicios.indexOfFirst { it.chave in acabou }.takeIf { it >= 0 } ?: return@LaunchedEffect
        val proximo = ((i + 1 until exercicios.size) + (0 until i)).firstOrNull { j -> exercicios[j].series.any { !it.feita } }
            ?: return@LaunchedEffect
        delay(350) // deixa ver a serie marcada antes de rolar
        lista.animateScrollToItem(inicioExercicios + proximo)
    }

    // Recorde pessoal ao vivo: so recordes marcados agora (nao os que ja estavam ao retomar o treino).
    val recordes = ui.exercicios.flatMap { ex -> ex.series.filter { it.recorde }.map { "${ex.chave}#${it.numero}" } }.toSet()
    var recordesAntes by androidx.compose.runtime.remember(ui.sessaoId) { mutableStateOf(recordes) }
    var celebrando by androidx.compose.runtime.remember { mutableStateOf<Celebracao?>(null) }
    LaunchedEffect(recordes) {
        val novos = recordes - recordesAntes
        recordesAntes = recordes
        if (!recordeAoVivo || novos.isEmpty()) return@LaunchedEffect
        val recente = System.currentTimeMillis() - JANELA_RECORDE_MS
        ui.exercicios.forEach { ex ->
            ex.series.firstOrNull { "${ex.chave}#${it.numero}" in novos && (it.feitaEmMillis ?: 0L) >= recente }?.let { s ->
                celebrando = Celebracao(
                    id = "${ex.chave}#${s.numero}",
                    exercicio = ex.nome(dados.catalogo),
                    marca = "${s.pesoTexto.trim()} kg × ${s.repsTexto.trim()}",
                )
            }
        }
    }
    celebrando?.let { c -> CelebracaoRecorde(c) { if (celebrando?.id == c.id) celebrando = null } }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler { aoSair() }

    var agora by androidx.compose.runtime.remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            agora = System.currentTimeMillis()
            delay(250)
        }
    }

    info?.let { id ->
        dados.catalogo.exercicios[id]?.let {
            val nomeFicha = ui.exercicios.firstOrNull { e -> e.executadoId == id && !e.trocado }?.nomeFicha
            DetalheExercicio(it, dados.catalogo, nomeFicha) { info = null }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(ui.treinoNome)
                        Text(
                            Formatos.cronometro((agora - ui.inicioMillis) / 1000) +
                                // RF13 — Batimentos do relogio, quando estiver lendo.
                                (ui.bpm?.let { "  ·  ♥ $it bpm" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = aoSair) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar ao início") }
                },
                actions = {
                    BotaoAppMusica()
                    if (ui.finalizando) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp))
                    } else {
                        TextButton(onClick = { confirmarFim = true }) { Text("Finalizar") }
                    }
                },
            )
        },
        bottomBar = {
            val descanso = treinoAtivo?.descanso
            val serieCronometrada = ui.serieCronometrada
            Column {
                // RF17 — Mini player (se ligado no Perfil), acima da barra do descanso.
                val proxima = if (descanso == null && serieCronometrada == null && !ui.finalizando) vm.proximaSerie() else null
                MiniPlayer(rodape = descanso == null && serieCronometrada == null && proxima == null)
                if (serieCronometrada != null) {
                    BarraSerieCronometrada(
                        sc = serieCronometrada,
                        nome = ui.exercicios.getOrNull(serieCronometrada.ex)?.nome(dados.catalogo).orEmpty(),
                        agora = agora,
                        aoConcluir = vm::concluirSerieCronometrada,
                        aoCancelar = vm::cancelarSerieCronometrada,
                    )
                } else if (descanso != null) {
                    BarraDescanso(descanso, agora, aoAjustar = vm::ajustarDescanso, aoPular = vm::pularDescanso)
                } else {
                    proxima?.let { (i, s) ->
                        val ex = ui.exercicios[i]
                        BarraProximaSerie(
                            ex = ex,
                            nome = ex.nome(dados.catalogo),
                            serie = s,
                            aoIniciar = { vm.cronometrarSerie(i, null) },
                            aoMarcar = { vm.alternarFeita(i, s) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            state = lista,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ui.erro != null) {
                item { Mensagem(ui.erro, erro = true) }
            }
            item { app.lrfit.android.ui.suplementos.LembreteSuplementosTreino() }
            ui.avisoFicha?.let { aviso ->
                item {
                    Column {
                        Mensagem(aviso, erro = ui.avisoFichaErro)
                        TextButton(onClick = vm::fecharAvisoFicha, modifier = Modifier.align(Alignment.End)) { Text("OK") }
                    }
                }
            }
            if (opcoesDeBase.isNotEmpty() && ui.exercicios.any { e -> e.series.any { !it.feita } }) {
                item { LinhaBase(ui, dados, aoTrocar = { escolhendoBase = true }) }
            }
            if (ui.exercicios.size > 1) {
                item {
                    Text(
                        "Para mudar a ordem, segure o nome do exercício (ou ≡) e arraste.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(ui.exercicios, key = { _, ex -> ex.chave }) { i, ex ->
                val arrastandoEste = arraste.chave == ex.chave
                CartaoExercicio(
                    modifier = if (arrastandoEste) {
                        Modifier.zIndex(1f).graphicsLayer { translationY = arraste.deslocamento; shadowElevation = 24f }
                    } else Modifier.animateItem(),
                    arrastar = if (ui.exercicios.size > 1) arraste.gesto(ex.chave) else null,
                    ex = ex,
                    nome = ex.nome(dados.catalogo),
                    nomePrevisto = ex.nomePrevisto(dados.catalogo),
                    aoTrocar = { vm.abrirTroca(i) },
                    aoInfo = { info = ex.executadoId },
                    aoAlterarPeso = { s, t -> vm.alterarPeso(i, s, t) },
                    aoAlterarReps = { s, t -> vm.alterarReps(i, s, t) },
                    aoSomarPeso = { s, d -> vm.somarPeso(i, s, d) },
                    aoSomarReps = { s, d -> vm.somarReps(i, s, d) },
                    aoMarcar = { s -> vm.alternarFeita(i, s) },
                    aoAdicionarSerie = { vm.adicionarSerie(i) },
                    aoRemoverSerie = { vm.removerUltimaSerie(i) },
                    aoCronometrar = if (ex.cardio || ui.serieCronometrada != null) null else ({ cronometrando = i }),
                    aoRemover = if (ui.circuito != null) null else ({ removendo = ex.chave }),
                )
            }
            item {
                OutlinedButton(onClick = { vm.abrirInclusao(true) }, modifier = Modifier.fillMaxWidth()) {
                    Text("+ Incluir exercício")
                }
            }
            // O circuito aparece quando o treino tem exercicio funcional.
            if (participantes > 0 && ui.exercicios.any { dados.catalogo.exercicios[it.executadoId]?.funcional == true }) {
                item {
                    OutlinedButton(onClick = { configurandoCircuito = true }, enabled = !ui.finalizando, modifier = Modifier.fillMaxWidth()) {
                        Text("Modo circuito: Tabata, EMOM ou AMRAP")
                    }
                }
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
                    if (feitas == 0) {
                        "Nenhuma série foi marcada. O treino fica registrado só com o tempo " +
                            "(${Formatos.duracao(System.currentTimeMillis() - ui.inicioMillis)}) e aparece no histórico."
                    } else if (feitas < total) "Você fez $feitas de $total séries. As séries não marcadas não serão registradas."
                    else "Todas as $total séries foram feitas.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmarFim = false; vm.finalizar() }) { Text("Finalizar") } },
            dismissButton = { TextButton(onClick = { confirmarFim = false }) { Text("Continuar treinando") } },
        )
    }
    if (escolhendoBase) {
        EscolherBase(
            opcoes = opcoesDeBase,
            atual = ui.baseSessaoId,
            dados = dados,
            aoEscolher = { id ->
                escolhendoBase = false
                vm.usarBase(id)
            },
            aoFechar = { escolhendoBase = false },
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
    modifier: Modifier = Modifier,
    /** Gestos de arrastar (segurar e arrastar o cabecalho; arrastar direto pela alca). */
    arrastar: Arraste.Gesto? = null,
    ex: ExercicioUi,
    nome: String,
    nomePrevisto: String,
    aoTrocar: () -> Unit,
    aoInfo: () -> Unit,
    aoAlterarPeso: (Int, String) -> Unit,
    aoAlterarReps: (Int, String) -> Unit,
    aoSomarPeso: (Int, Int) -> Unit,
    aoSomarReps: (Int, Int) -> Unit,
    aoMarcar: (Int) -> Unit,
    aoAdicionarSerie: () -> Unit,
    aoRemoverSerie: () -> Unit,
    aoCronometrar: (() -> Unit)? = null,
    /** Tirar o exercicio do treino de hoje (nulo durante o circuito). */
    aoRemover: (() -> Unit)? = null,
) {
    Card(
        modifier.fillMaxWidth(),
        colors = if (ex.concluido) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).then(arrastar?.aposSegurar ?: Modifier)) {
                    NomeComInfo(nome, MaterialTheme.typography.titleMedium, aoInfo)
                    val detalhes = when (ex.medida) {
                        TipoMedida.TEMPO_DISTANCIA -> "Cardio · tempo e distância (opcional)"
                        TipoMedida.TEMPO -> listOfNotNull(
                            "${ex.series.size} × ${ex.repsAlvo ?: "tempo"}",
                            "funcional",
                            ex.descansoS?.let { "descanso ${it}s" },
                        ).joinToString(" · ")
                        TipoMedida.REPS -> listOfNotNull(
                            "${ex.series.size} × ${ex.repsAlvo ?: "—"}",
                            "peso do corpo",
                            ex.descansoS?.let { "descanso ${it}s" },
                        ).joinToString(" · ")
                        TipoMedida.CARGA_REPS -> listOfNotNull(
                            "${ex.series.size} × ${ex.repsAlvo ?: "—"}",
                            ex.descansoS?.let { "descanso ${it}s" },
                        ).joinToString(" · ")
                    }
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
                if (aoRemover != null) {
                    IconButton(onClick = aoRemover) {
                        Icon(
                            painterResource(R.drawable.ic_remover),
                            contentDescription = "Remover do treino de hoje",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (arrastar != null) {
                    Icon(
                        painterResource(R.drawable.ic_arrastar),
                        contentDescription = "Arrastar para mudar a ordem",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp).padding(8.dp).then(arrastar.direto),
                    )
                }
            }
            HorizontalDivider()
            CabecalhoSeries(ex.medida)
            ex.series.forEachIndexed { i, s ->
                LinhaSerie(
                    s = s,
                    medida = ex.medida,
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
                if (aoCronometrar != null) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = aoCronometrar) { Text("⏱ Cronometrar") }
                }
            }
        }
    }
}

@Composable
private fun LinhaSerie(
    s: SerieUi,
    medida: TipoMedida,
    aoAlterarPeso: (String) -> Unit,
    aoAlterarReps: (String) -> Unit,
    aoSomarPeso: (Int) -> Unit,
    aoSomarReps: (Int) -> Unit,
    aoMarcar: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${s.numero}", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
            val cardio = medida == TipoMedida.TEMPO_DISTANCIA
            // Funcional: um campo so (segundos, ou repeticoes sem carga).
            if (medida != TipoMedida.REPS) {
                Ajuste(
                    valor = s.pesoTexto,
                    rotulo = when (medida) {
                        TipoMedida.TEMPO_DISTANCIA -> "minutos"
                        TipoMedida.TEMPO -> "segundos"
                        else -> "peso"
                    },
                    decimal = medida == TipoMedida.CARGA_REPS,
                    habilitado = !s.feita,
                    aoMudar = aoAlterarPeso,
                    aoSomar = aoSomarPeso,
                    modifier = Modifier.weight(if (medida == TipoMedida.TEMPO) 2.15f else 1.15f),
                )
            }
            if (medida != TipoMedida.TEMPO) {
                Ajuste(
                    valor = s.repsTexto,
                    rotulo = if (cardio) "distância" else "repetições",
                    decimal = cardio,
                    habilitado = !s.feita,
                    aoMudar = aoAlterarReps,
                    aoSomar = aoSomarReps,
                    modifier = Modifier.weight(if (medida == TipoMedida.REPS) 2.15f else 1f),
                )
            }
            FilledIconToggleButton(checked = s.feita, onCheckedChange = { aoMarcar() }) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = if (s.feita) "Desmarcar série" else "Marcar série como feita")
            }
        }
        Row(Modifier.padding(start = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.ultima?.let { "Última: " + it } ?: "Primeira vez",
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
        }
    }
}

/** Titulos das colunas, alinhados com [LinhaSerie] (no lugar do rotulo dentro de cada campo). */
@Composable
private fun CabecalhoSeries(medida: TipoMedida) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val estilo = MaterialTheme.typography.labelMedium
        val cor = MaterialTheme.colorScheme.onSurfaceVariant
        Text("Série", style = estilo, color = cor, maxLines = 1, modifier = Modifier.width(34.dp))
        when (medida) {
            TipoMedida.TEMPO -> Text("Tempo (s)", style = estilo, color = cor, textAlign = TextAlign.Center, modifier = Modifier.weight(2.15f))
            TipoMedida.REPS -> Text("Repetições", style = estilo, color = cor, textAlign = TextAlign.Center, modifier = Modifier.weight(2.15f))
            else -> {
                val cardio = medida == TipoMedida.TEMPO_DISTANCIA
                Text(if (cardio) "Tempo (min)" else "Peso (kg)", style = estilo, color = cor, textAlign = TextAlign.Center, modifier = Modifier.weight(1.15f))
                Text(if (cardio) "Distância (km)" else "Repetições", style = estilo, color = cor, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.width(48.dp))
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
        // Campo compacto: o OutlinedTextField tem margem interna grande e cortava "10" nesta largura.
        val cores = MaterialTheme.colorScheme
        val estado = rememberTextFieldState(valor)
        val valorAtual by rememberUpdatedState(valor)
        val aoMudarAtual by rememberUpdatedState(aoMudar)
        // Valor mudou por fora (botoes +/-, troca de exercicio): mostra no campo.
        LaunchedEffect(valor) {
            if (estado.text.toString() != valor) estado.setTextAndPlaceCursorAtEnd(valor)
        }
        // Digitacao: avisa a tela.
        LaunchedEffect(estado) {
            snapshotFlow { estado.text.toString() }.collect { if (it != valorAtual) aoMudarAtual(it) }
        }
        BasicTextField(
            state = estado,
            enabled = habilitado,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                textAlign = TextAlign.Center,
                color = if (habilitado) cores.onSurface else cores.onSurface.copy(alpha = 0.6f),
            ),
            cursorBrush = SolidColor(cores.primary),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .border(1.dp, if (habilitado) cores.outline else cores.outlineVariant, RoundedCornerShape(8.dp))
                .semantics { contentDescription = rotulo },
            decorator = { campo ->
                Box(Modifier.padding(horizontal = 2.dp), contentAlignment = Alignment.Center) { campo() }
            },
        )
        IconButton(onClick = { aoSomar(1) }, enabled = habilitado, modifier = Modifier.size(32.dp)) {
            Icon(painterResource(R.drawable.ic_mais), contentDescription = "Aumentar $rotulo", modifier = Modifier.size(18.dp))
        }
    }
}

/** Escolha do tempo da serie cronometrada (de 5 s a 10 min). */
@Composable
private fun DialogoSerieCronometrada(nome: String, segundosIniciais: Int, aoComecar: (Int) -> Unit, aoFechar: () -> Unit) {
    var segundos by rememberSaveable { mutableStateOf(segundosIniciais.coerceIn(5, 600)) }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Série cronometrada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(nome, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tempo", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { segundos = (segundos - 5).coerceAtLeast(5) }) { Text("−") }
                    Text(
                        Formatos.cronometro(segundos.toLong()),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(80.dp),
                    )
                    OutlinedButton(onClick = { segundos = (segundos + 5).coerceAtMost(600) }) { Text("+") }
                }
                Text(
                    "Conta o tempo com bipes no fim. Ao terminar, a série é marcada com o que está preenchido " +
                        "e o descanso começa sozinho. O aviso (bipe ou vibração) é escolhido no Perfil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { aoComecar(segundos) }) { Text("Começar") } },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

/**
 * Proxima serie a fazer, fixa no rodape (como o "Marcar série" do relogio): Iniciar conta o
 * tempo da serie; Feita marca direto. As duas comecam o descanso.
 */
@Composable
private fun BarraProximaSerie(ex: ExercicioUi, nome: String, serie: Int, aoIniciar: () -> Unit, aoMarcar: () -> Unit) {
    val s = ex.series[serie]
    val alvo = when (ex.medida) {
        TipoMedida.TEMPO -> s.pesoTexto.takeIf { it.isNotBlank() }?.let { "${it}s" }
        TipoMedida.REPS -> s.repsTexto.takeIf { it.isNotBlank() }?.let { "$it reps" }
        else -> listOfNotNull(s.pesoTexto.takeIf { it.isNotBlank() }?.let { "$it kg" }, s.repsTexto.takeIf { it.isNotBlank() })
            .joinToString(" × ").takeIf { it.isNotBlank() }
    }
    Surface(tonalElevation = 6.dp, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(nome, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    listOfNotNull("Série ${s.numero} de ${ex.series.size}", alvo).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = aoMarcar) { Text("✓ Feita") }
            androidx.compose.material3.Button(onClick = aoIniciar, modifier = Modifier.padding(start = 8.dp)) { Text("▶ Iniciar") }
        }
    }
}

/** Serie em andamento no rodape: contagem para baixo (cronometrada, com bipes do TreinoService) ou para cima. */
@Composable
private fun BarraSerieCronometrada(sc: SerieCronometradaUi, nome: String, agora: Long, aoConcluir: () -> Unit, aoCancelar: () -> Unit) {
    val fim = sc.fimMillis
    val restanteMs = fim?.let { (it - agora).coerceAtLeast(0) }
    Surface(tonalElevation = 6.dp, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (restanteMs != null && sc.segundos != null) {
                LinearProgressIndicator(
                    progress = { (restanteMs / (sc.segundos * 1000f)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val tempo = if (restanteMs != null) (restanteMs + 999) / 1000 else ((agora - sc.inicioMillis).coerceAtLeast(0)) / 1000
                    Text("Série em andamento ${Formatos.cronometro(tempo)}", style = MaterialTheme.typography.titleMedium)
                    Text(nome, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = aoCancelar) { Text("Cancelar") }
                TextButton(onClick = aoConcluir) { Text("Concluir") }
            }
        }
    }
}

/** RF05 — Cronometro de descanso fixo no rodape (os avisos do fim vem do TreinoService). */
@Composable
private fun BarraDescanso(descanso: Descanso, agora: Long, aoAjustar: (Int) -> Unit, aoPular: () -> Unit) {
    val restanteMs = (descanso.fimMillis - agora).coerceAtLeast(0)
    val terminou = restanteMs == 0L
    Surface(tonalElevation = 6.dp, color = if (terminou) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
        // Acima da barra de navegacao do Android (o app desenha de borda a borda).
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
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

/**
 * Android 13+: a notificacao do descanso precisa de permissao. Pede uma vez ao abrir o treino;
 * se negar, o treino funciona igual, so sem o aviso com a tela bloqueada.
 */
@Composable
/**
 * Pede de uma vez as permissoes do treino: notificacao (cronometro e descanso, Android 13+) e
 * localizacao (RF11/RF12: perguntar se encerra ao sair da academia). Devolve se ha localizacao.
 */
private fun pedirPermissoesDoTreino(): Boolean {
    val contexto = LocalContext.current
    var localizacao by remember { mutableStateOf(localizacaoPermitida(contexto)) }
    var jaPediu by rememberSaveable { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        localizacao = localizacaoPermitida(contexto)
    }
    LaunchedEffect(Unit) {
        val faltando = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }.filter { ContextCompat.checkSelfPermission(contexto, it) != PackageManager.PERMISSION_GRANTED }
        if (faltando.isNotEmpty() && !jaPediu) {
            jaPediu = true
            pedir.launch(faltando.toTypedArray())
        }
    }
    return localizacao
}

/** RF06 — De onde vem os valores pre-preenchidos, com a opcao de usar outro treino. */
@Composable
private fun LinhaBase(ui: SessaoUi, dados: DadosTreino, aoTrocar: () -> Unit) {
    val base = ui.baseSessaoId?.let { id -> dados.historico.firstOrNull { it.id == id } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (base == null) "Valores da última vez de cada exercício"
            else "Valores do ${dados.nomeSessao(base)} de ${Datas.formatar(base.inicioMillis, "dd/MM")}",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = aoTrocar) { Text("Usar outro treino") }
    }
}

@Composable
private fun EscolherBase(
    opcoes: List<BaseTreino.Opcao>,
    atual: String?,
    dados: DadosTreino,
    aoEscolher: (String?) -> Unit,
    aoFechar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Preencher com qual treino?") },
        text = {
            LazyColumn {
                item {
                    OpcaoBase(
                        titulo = "Última vez de cada exercício",
                        detalhe = "Padrão",
                        escolhida = atual == null,
                        aoEscolher = { aoEscolher(null) },
                    )
                }
                items(opcoes, key = { it.sessao.id }) { o ->
                    val s = o.sessao
                    OpcaoBase(
                        titulo = "${dados.nomeSessao(s)} · ${Datas.formatar(s.inicioMillis, "EEE, dd/MM")}",
                        detalhe = (if (o.exerciciosEmComum == 1) "1 exercício em comum" else "${o.exerciciosEmComum} exercícios em comum") +
                            " · ${s.series.size} séries · ${Formatos.kg(s.volumeTotalKg)}",
                        escolhida = atual == s.id,
                        aoEscolher = { aoEscolher(s.id) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun OpcaoBase(titulo: String, detalhe: String, escolhida: Boolean, aoEscolher: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = aoEscolher).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = escolhida, onClick = aoEscolher)
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            Text(detalhe, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Nas telas de incluir e de trocar exercicio: leva a mudanca tambem para a ficha (desmarcado). */
@Composable
private fun OpcaoNaFicha(titulo: String, descricao: String, marcado: Boolean, ativo: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = marcado, enabled = ativo, role = Role.Checkbox, onValueChange = aoMudar)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = marcado, onCheckedChange = null, enabled = ativo)
        Column(Modifier.padding(start = 12.dp)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (ativo) descricao else "Precisa de internet. Sem ela, vale só para hoje.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Recorde marcado ha mais tempo que isso nao comemora (ex.: series que voltam ao retomar o treino). */
private const val JANELA_RECORDE_MS = 15_000L
