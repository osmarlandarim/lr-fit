package app.lrfit.android.ui.suplementos

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import app.lrfit.android.R
import androidx.compose.ui.res.painterResource
import app.lrfit.android.lembrete.LembreteSuplementos
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.CicloTreino
import app.lrfit.shared.domain.FrequenciaSuplemento
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.Suplemento
import app.lrfit.shared.domain.SuplementoTomado
import app.lrfit.shared.domain.Suplementos
import app.lrfit.shared.suplemento.SuplementoRepositorio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Suplementos no app: datas no fuso do aparelho. */
object SuplementosApp {
    private val ptBr = Locale.forLanguageTag("pt-BR")
    fun hoje(): LocalDate = LocalDate.now()
    fun hojeTexto(): String = hoje().toString()
    fun data(dia: Long, padrao: String = "dd/MM"): String = DateTimeFormatter.ofPattern(padrao, ptBr).format(LocalDate.ofEpochDay(dia))
    fun data(texto: String, padrao: String = "dd/MM/yyyy"): String = CicloTreino.diaDe(texto)?.let { data(it, padrao) } ?: texto
    fun hora(millis: Long): String =
        DateTimeFormatter.ofPattern("HH:mm", ptBr).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

    /** Dias (epoch day local) com treino: finalizados e o em andamento. */
    fun diasTreino(dados: DadosTreino?): Set<Long> {
        if (dados == null) return emptySet()
        val zona = ZoneId.systemDefault()
        return (dados.historico + listOfNotNull(dados.sessaoAberta))
            .map { Instant.ofEpochMilli(it.inicioMillis).atZone(zona).toLocalDate().toEpochDay() }.toSet()
    }

    /** Media de treinos por semana nas ultimas 4 semanas (para estimar o pote dos de dia de treino). */
    fun treinosPorSemana(dados: DadosTreino?): Double {
        val hoje = hoje().toEpochDay()
        return diasTreino(dados).count { it in (hoje - 27)..hoje } / 4.0
    }

    /** Previstos para hoje (os de dia de treino aparecem sempre: podem ser tomados antes de ir). */
    fun deHoje(suplementos: List<Suplemento>): List<Suplemento> {
        val hoje = hoje().toEpochDay()
        return suplementos.filter { it.ativo && Suplementos.previsto(it, hoje, treinou = true) }
    }

    fun resumo(s: Suplemento): String =
        listOf(Suplementos.textoDose(s.dose, s.unidade), Suplementos.textoFrequencia(s), s.horario.orEmpty())
            .filter { it.isNotEmpty() }.joinToString(" · ")
}

@Composable
private fun repositorio(): SuplementoRepositorio = (LocalContext.current.applicationContext as LrFitApp).suplementos

/** Le a copia do aparelho e tenta atualizar do servidor (sem internet, fica a copia). */
@Composable
private fun AbrirSuplementos(repo: SuplementoRepositorio) {
    LaunchedEffect(repo) {
        repo.abrir()
        runCatching { repo.sincronizar() }
    }
}

/** Reagenda os lembretes sempre que a lista ou as marcacoes de hoje mudam. */
@Composable
fun ManterLembretesSuplementos() {
    val contexto = LocalContext.current
    val repo = repositorio()
    AbrirSuplementos(repo)
    val dados by repo.dados.collectAsStateWithLifecycle()
    val hoje = SuplementosApp.hojeTexto()
    val chave = dados.suplementos to dados.tomados.filter { it.data == hoje }.map { it.suplementoId }.toSet()
    LaunchedEffect(chave) {
        withContext(Dispatchers.IO) {
            runCatching { LembreteSuplementos.agendar(contexto, dados.suplementos) { dados.tomado(it, hoje) } }
        }
    }
}

/** Perfil › Treino — entrada da tela de suplementos. */
@Composable
fun ItemPerfilSuplementos(aoAbrir: () -> Unit) {
    val estado by repositorio().dados.collectAsStateWithLifecycle()
    val n = estado.ativos.size
    ListItem(
        headlineContent = { Text("Suplementos") },
        supportingContent = {
            Text(
                when (n) { 0 -> "Registrar creatina, whey e outros"; 1 -> "1 em uso"; else -> "$n em uso" },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.clickable(onClick = aoAbrir),
    )
}

/** Inicio — suplementos de hoje, com um toque para marcar como tomado. */
@Composable
fun CartaoSuplementosHoje(dados: DadosTreino, aoGerenciar: () -> Unit) {
    val repo = repositorio()
    val estado by repo.dados.collectAsStateWithLifecycle()
    val deHoje = SuplementosApp.deHoje(estado.suplementos)
    if (deHoje.isEmpty()) return
    val escopo = rememberCoroutineScope()
    val hoje = SuplementosApp.hojeTexto()
    val porSemana = SuplementosApp.treinosPorSemana(dados)
    val feitos = deHoje.count { estado.tomado(it.id, hoje) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Suplementos de hoje", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$feitos de ${deHoje.size} " + if (deHoje.size == 1) "tomado" else "tomados",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = aoGerenciar) { Text("Ver todos") }
            }
            deHoje.forEach { s ->
                val tomado = estado.tomados.firstOrNull { it.suplementoId == s.id && it.data == hoje }
                LinhaMarcar(s, tomado, Suplementos.estoque(s, estado.tomados, porSemana)) { marcar ->
                    escopo.launch { repo.marcar(s.id, hoje, marcar) }
                }
            }
            if (estado.pendentes > 0) {
                Text(
                    "Marcado no aparelho; envia quando houver internet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LinhaMarcar(s: Suplemento, tomado: SuplementoTomado?, estoque: Suplementos.Estoque?, aoMarcar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.nome, style = MaterialTheme.typography.bodyLarge)
            val detalhe = listOfNotNull(
                Suplementos.textoDose(s.dose, s.unidade).takeIf { it.isNotEmpty() },
                if (s.frequencia == FrequenciaSuplemento.TREINO) "dia de treino" else s.horario,
                tomado?.tomadoEmMillis?.let { "tomado às " + SuplementosApp.hora(it) } ?: tomado?.let { "tomado" },
            ).joinToString(" · ")
            if (detalhe.isNotEmpty()) {
                Text(detalhe, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (estoque?.acabando == true) {
                Text(textoEstoque(estoque, s), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        FilledIconToggleButton(checked = tomado != null, onCheckedChange = aoMarcar) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = if (tomado != null) "Desmarcar ${s.nome}" else "Marcar ${s.nome} como tomado")
        }
    }
}

private fun textoEstoque(e: Suplementos.Estoque, s: Suplemento): String = when {
    e.restante <= 0.0 -> "O pote deve ter acabado"
    e.diasRestantes != null -> "Restam cerca de ${Formatos.numero(e.restante)} ${s.unidade} no pote (~${e.diasRestantes} " +
        (if (e.diasRestantes == 1) "dia" else "dias") + ")"
    else -> "Restam cerca de ${Formatos.numero(e.restante)} ${s.unidade} no pote"
}

/** Tela do treino — suplementos de dia de treino ainda nao marcados hoje (o pre-treino). */
@Composable
fun LembreteSuplementosTreino() {
    val repo = repositorio()
    val estado by repo.dados.collectAsStateWithLifecycle()
    val hoje = SuplementosApp.hojeTexto()
    val pendentes = estado.ativos.filter {
        it.frequencia == FrequenciaSuplemento.TREINO && it.lembrete && !estado.tomado(it.id, hoje) &&
            Suplementos.previsto(it, SuplementosApp.hoje().toEpochDay(), treinou = true)
    }
    if (pendentes.isEmpty()) return
    val escopo = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("Suplemento do dia de treino", style = MaterialTheme.typography.titleSmall)
            pendentes.forEach { s ->
                LinhaMarcar(s, null, null) { escopo.launch { repo.marcar(s.id, hoje, true) } }
            }
        }
    }
}

/** Perfil › Suplementos — cadastro, adesao e pote. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaSuplementos(dados: DadosTreino?, aoVoltar: () -> Unit) {
    BackHandler(onBack = aoVoltar)
    val repo = repositorio()
    AbrirSuplementos(repo)
    val estado by repo.dados.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()
    var editando by remember { mutableStateOf<Suplemento?>(null) }
    var novo by rememberSaveable { mutableStateOf(false) }
    val diasTreino = remember(dados) { SuplementosApp.diasTreino(dados) }
    val porSemana = remember(dados) { SuplementosApp.treinosPorSemana(dados) }
    val hoje = SuplementosApp.hoje().toEpochDay()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Suplementos") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { novo = true },
                icon = { Icon(painterResource(R.drawable.ic_mais), contentDescription = null) },
                text = { Text("Adicionar") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Registre o que você usa ou o que foi prescrito por um profissional. O LR-FIT não sugere produto, dose nem protocolo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (estado.suplementos.isEmpty()) {
                item {
                    Text(
                        "Nenhum suplemento ainda. Toque em Adicionar para cadastrar, por exemplo, creatina 5 g todo dia.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            val (ativos, arquivados) = estado.suplementos.partition { it.ativo }
            items(ativos, key = { it.id }) { s ->
                CartaoSuplemento(s, estado, diasTreino, porSemana, hoje) { editando = s }
            }
            if (arquivados.isNotEmpty()) {
                item { Text("Parei de usar", style = MaterialTheme.typography.titleMedium) }
                items(arquivados, key = { it.id }) { s ->
                    CartaoSuplemento(s, estado, diasTreino, porSemana, hoje) { editando = s }
                }
            }
            if (estado.pendentes > 0) {
                item {
                    Text(
                        "Mudanças salvas no aparelho; enviam quando houver internet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (novo || editando != null) {
        DialogoSuplemento(
            inicial = editando,
            aoSalvar = { s ->
                escopo.launch { repo.salvar(s) }
                novo = false
                editando = null
            },
            aoApagar = { id ->
                escopo.launch { repo.apagar(id) }
                editando = null
            },
            aoCancelar = {
                novo = false
                editando = null
            },
        )
    }
}

@Composable
private fun CartaoSuplemento(
    s: Suplemento,
    estado: SuplementoRepositorio.Dados,
    diasTreino: Set<Long>,
    porSemana: Double,
    hoje: Long,
    aoEditar: () -> Unit,
) {
    val fim = fimAdesao(s, estado, hoje)
    val de = maxOf(fim - 29, CicloTreino.diaDe(s.inicio) ?: fim)
    val adesao = Suplementos.adesao(s, de, fim, estado.tomados, diasTreino)
    val estoque = if (s.ativo) Suplementos.estoque(s, estado.tomados, porSemana) else null
    Card(onClick = aoEditar, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.nome, style = MaterialTheme.typography.titleMedium)
            Text(SuplementosApp.resumo(s), style = MaterialTheme.typography.bodyMedium)
            Text(
                "Desde ${SuplementosApp.data(s.inicio)}" + (s.arquivadoEm?.let { " até ${SuplementosApp.data(it)}" } ?: "") +
                    (if (s.lembrete && s.ativo) " · lembrete ligado" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            adesao.percentual?.let {
                val dias = (fim - de + 1).toInt()
                Text(
                    (if (dias == 1) "Último dia" else "Últimos $dias dias") + ": tomado em ${adesao.cumpridos} de ${adesao.previstos} " +
                        (if (adesao.previstos == 1) "dia previsto" else "dias previstos") + " ($it%)",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (estoque != null) {
                Text(
                    textoEstoque(estoque, s),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (estoque.acabando) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DialogoSuplemento(inicial: Suplemento?, aoSalvar: (Suplemento) -> Unit, aoApagar: (String) -> Unit, aoCancelar: () -> Unit) {
    val contexto = LocalContext.current
    val hoje = SuplementosApp.hojeTexto()
    var nome by rememberSaveable { mutableStateOf(inicial?.nome.orEmpty()) }
    var dose by rememberSaveable { mutableStateOf(inicial?.dose?.let(Formatos::numero).orEmpty()) }
    var unidade by rememberSaveable { mutableStateOf(inicial?.unidade ?: "g") }
    var frequencia by rememberSaveable { mutableStateOf(inicial?.frequencia ?: FrequenciaSuplemento.DIARIO) }
    var dias by rememberSaveable { mutableStateOf(inicial?.diasSemana?.toList() ?: listOf(1, 3, 5)) }
    var horario by rememberSaveable { mutableStateOf(inicial?.horario) }
    var lembrete by rememberSaveable { mutableStateOf(inicial?.lembrete ?: false) }
    var pote by rememberSaveable { mutableStateOf(inicial?.quantidadePote?.let(Formatos::numero).orEmpty()) }
    var poteAberto by rememberSaveable { mutableStateOf(inicial?.poteAbertoEm) }
    var arquivar by rememberSaveable { mutableStateOf(inicial?.arquivadoEm != null) }
    var escolherHora by remember { mutableStateOf(false) }
    var confirmarApagar by remember { mutableStateOf(false) }

    val pedirNotificacao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val doseNum = Formatos.lerNumero(dose)?.takeIf { it > 0 }
    val poteNum = Formatos.lerNumero(pote)?.takeIf { it > 0 }
    val valido = nome.isNotBlank() && nome.trim().length <= 60 && (dose.isBlank() || doseNum != null) &&
        (pote.isBlank() || poteNum != null) && (frequencia != FrequenciaSuplemento.DIAS || dias.isNotEmpty())

    AlertDialog(
        onDismissRequest = aoCancelar,
        title = { Text(if (inicial == null) "Novo suplemento" else "Editar suplemento") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nome, { nome = it.take(60) }, label = { Text("Nome") }, placeholder = { Text("Creatina") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        dose, { dose = it.take(8) },
                        label = { Text("Dose") },
                        singleLine = true,
                        isError = dose.isNotBlank() && doseNum == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    EscolhaUnidade(unidade, { unidade = it }, Modifier.weight(1f))
                }
                Text("Quando", style = MaterialTheme.typography.titleSmall)
                FrequenciaSuplemento.entries.forEach { f ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = frequencia == f, role = Role.RadioButton) { frequencia = f },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = frequencia == f, onClick = null)
                        Text(f.rotulo, Modifier.padding(start = 8.dp))
                    }
                }
                if (frequencia == FrequenciaSuplemento.DIAS) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Suplementos.NOMES_DIAS.forEachIndexed { i, n ->
                            val d = i + 1
                            FilterChip(selected = d in dias, onClick = { dias = if (d in dias) dias - d else dias + d }, label = { Text(n) })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Horário: " + (horario ?: "sem horário"), Modifier.weight(1f))
                    TextButton(onClick = { escolherHora = true }) { Text(if (horario == null) "Definir" else "Mudar") }
                    if (horario != null) TextButton(onClick = { horario = null }) { Text("Tirar") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Lembrete")
                        Text(
                            when {
                                frequencia == FrequenciaSuplemento.TREINO -> "Aparece na tela do treino enquanto não for marcado."
                                horario == null -> "Defina um horário para receber o aviso."
                                else -> "Notificação às $horario nos dias previstos, com o botão Tomei."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = lembrete,
                        enabled = frequencia == FrequenciaSuplemento.TREINO || horario != null,
                        onCheckedChange = { ligar ->
                            lembrete = ligar
                            if (ligar && frequencia != FrequenciaSuplemento.TREINO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    )
                }
                HorizontalDivider()
                Text("Pote (opcional)", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    pote, { pote = it.take(8) },
                    label = { Text("Quantidade no pote ($unidade)") },
                    singleLine = true,
                    isError = pote.isNotBlank() && poteNum == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Com a dose, o app avisa quando o pote estiver acabando.") },
                )
                if (poteNum != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Aberto em " + SuplementosApp.data(poteAberto ?: inicial?.inicio ?: hoje),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { poteAberto = hoje }, enabled = poteAberto != hoje) { Text("Abri um novo hoje") }
                    }
                }
                if (inicial != null) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Parei de usar", Modifier.weight(1f))
                        Switch(checked = arquivar, onCheckedChange = { arquivar = it })
                    }
                    OutlinedButton(onClick = { confirmarApagar = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Apagar suplemento e registros", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valido,
                onClick = {
                    aoSalvar(
                        Suplemento(
                            id = inicial?.id ?: UUID.randomUUID().toString(),
                            nome = nome.trim(),
                            dose = doseNum,
                            unidade = unidade,
                            frequencia = frequencia,
                            diasSemana = if (frequencia == FrequenciaSuplemento.DIAS) dias.toSet() else emptySet(),
                            horario = horario,
                            lembrete = lembrete && (frequencia == FrequenciaSuplemento.TREINO || horario != null),
                            quantidadePote = poteNum,
                            poteAbertoEm = if (poteNum != null) poteAberto ?: hoje else null,
                            inicio = inicial?.inicio ?: hoje,
                            arquivadoEm = if (arquivar) inicial?.arquivadoEm ?: hoje else null,
                        ),
                    )
                },
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = aoCancelar) { Text("Cancelar") } },
    )

    if (escolherHora) {
        val (h, m) = (horario ?: "08:00").split(":").map { it.toInt() }
        val estado = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = true)
        AlertDialog(
            onDismissRequest = { escolherHora = false },
            title = { Text("Horário") },
            text = { TimePicker(estado) },
            confirmButton = {
                TextButton(onClick = {
                    horario = "%02d:%02d".format(estado.hour, estado.minute)
                    escolherHora = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { escolherHora = false }) { Text("Cancelar") } },
        )
    }

    if (confirmarApagar && inicial != null) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Apagar ${inicial.nome}?") },
            text = { Text("O suplemento e todos os dias marcados como tomado serão apagados. Para guardar o histórico, use \"Parei de usar\".") },
            confirmButton = { TextButton(onClick = { aoApagar(inicial.id) }) { Text("Apagar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmarApagar = false }) { Text("Voltar") } },
        )
    }
}

@Composable
private fun EscolhaUnidade(unidade: String, aoMudar: (String) -> Unit, modifier: Modifier) {
    var aberto by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(modifier) {
        OutlinedButton(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Unidade: $unidade") }
        androidx.compose.material3.DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            Suplementos.UNIDADES.forEach { u ->
                DropdownMenuItem(text = { Text(u) }, onClick = {
                    aoMudar(u)
                    aberto = false
                })
            }
        }
    }
}

/** Evolucao — adesao de cada suplemento nos ultimos 30 dias, ao lado do peso desde que comecou. */
@Composable
fun CartaoSuplementosEvolucao(dados: DadosTreino, medidas: List<Medida>, aoGerenciar: () -> Unit) {
    val repo = repositorio()
    val estado by repo.dados.collectAsStateWithLifecycle()
    if (estado.suplementos.isEmpty()) return
    val hoje = SuplementosApp.hoje().toEpochDay()
    val diasTreino = remember(dados) { SuplementosApp.diasTreino(dados) }
    val pesos = medidas.mapNotNull { m -> m.pesoKg?.let { p -> CicloTreino.diaDe(m.data)?.let { it to p } } }.sortedBy { it.first }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Suplementos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = aoGerenciar) { Text("Gerenciar") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                estado.suplementos.forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider()
                    val inicio = CicloTreino.diaDe(s.inicio) ?: hoje
                    val fim = fimAdesao(s, estado, hoje)
                    val a = Suplementos.adesao(s, maxOf(fim - 29, inicio), fim, estado.tomados, diasTreino)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(s.nome + if (!s.ativo) " (parou)" else "", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Desde ${SuplementosApp.data(inicio, "dd/MM/yyyy")}" +
                                (a.percentual?.let { " · tomado em ${a.cumpridos} de ${a.previstos} " + (if (a.previstos == 1) "dia previsto" else "dias previstos") + " (até 30 dias, $it%)" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        // Peso do registro mais proximo do inicio (ate 14 dias antes) e o mais recente.
                        val antes = pesos.lastOrNull { it.first <= inicio && it.first >= inicio - 14 } ?: pesos.firstOrNull { it.first in inicio..(inicio + 7) }
                        val depois = pesos.lastOrNull { it.first <= fim }
                        if (antes != null && depois != null && depois.first > antes.first) {
                            Text(
                                "Peso: ${Formatos.kg(antes.second)} em ${SuplementosApp.data(antes.first)} → ${Formatos.kg(depois.second)} em ${SuplementosApp.data(depois.first)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Ultimo dia que entra na adesao: a vespera do arquivamento; ou hoje, se ja foi tomado hoje
 * (senao ontem, para o dia ainda em curso nao contar como falta).
 */
private fun fimAdesao(s: Suplemento, estado: SuplementoRepositorio.Dados, hoje: Long): Long =
    s.arquivadoEm?.let(CicloTreino::diaDe)?.minus(1)
        ?: if (estado.tomado(s.id, LocalDate.ofEpochDay(hoje).toString())) hoje else hoje - 1

/** Ciclos de treino — "Creatina 90% · Whey 70%" no periodo do ciclo; nulo sem suplemento previsto. */
fun textoSuplementosCiclo(suplementos: List<Suplemento>, tomados: List<SuplementoTomado>, diasTreino: Set<Long>, de: Long, ate: Long): String? {
    val hoje = SuplementosApp.hoje().toEpochDay()
    val hojeTexto = SuplementosApp.hojeTexto()
    val partes = suplementos.mapNotNull { s ->
        // Hoje so conta se ja foi tomado.
        val fim = if (ate >= hoje && tomados.none { it.suplementoId == s.id && it.data == hojeTexto }) hoje - 1 else ate
        if (fim < de) return@mapNotNull null
        Suplementos.adesao(s, de, fim, tomados, diasTreino).percentual?.let { "${s.nome} $it%" }
    }
    return partes.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
