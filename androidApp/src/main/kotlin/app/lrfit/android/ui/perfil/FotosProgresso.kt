package app.lrfit.android.ui.perfil

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lrfit.android.LrFitApp
import app.lrfit.android.R
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.android.ui.historico.Datas
import app.lrfit.shared.domain.AnguloFoto
import app.lrfit.shared.domain.Comparacao
import app.lrfit.shared.domain.FotoProgresso
import app.lrfit.shared.domain.Medida
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/*
 * RF15 — Fotos de progresso (frente, lado e costas) e comparacao entre duas datas.
 * As fotos sao do corpo: ficam no bucket privado e na pasta privada do app (nunca na galeria),
 * e as telas que as mostram bloqueiam captura de tela e a miniatura em "recentes" (FLAG_SECURE).
 */

private fun fotosProgresso(context: Context): FotosAparelho = (context.applicationContext as LrFitApp).fotosProgresso

private tailrec fun Context.atividade(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.atividade()
    else -> null
}

/** Bloqueia print e a miniatura em "recentes" enquanto a tela estiver aberta. */
@Composable
private fun TelaProtegida() {
    val janela = LocalContext.current.atividade()?.window
    DisposableEffect(janela) {
        janela?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { janela?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private fun dataLonga(iso: String) = Datas.formatar(LocalDate.parse(iso), "EEE, dd/MM/yyyy")
private fun dataCurta(iso: String) = Datas.formatar(LocalDate.parse(iso), "dd/MM/yyyy")

/**
 * Foto de progresso: do arquivo recem-preparado ([arquivoLocal]) ou da copia no aparelho /
 * Storage ([caminho]). Com [ladoMax], le reduzida (miniaturas).
 */
@Composable
private fun ImagemProgresso(
    caminho: String?,
    arquivoLocal: String? = null,
    descricao: String,
    modifier: Modifier = Modifier,
    ladoMax: Int? = 480,
    recortar: Boolean = true,
) {
    val contexto = LocalContext.current
    val estado by produceState<Pair<Boolean, Bitmap?>>(true to null, caminho, arquivoLocal, ladoMax) {
        value = true to null
        val bitmap = when {
            arquivoLocal != null -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                FotosAparelho.lerArquivo(arquivoLocal, ladoMax)
            }
            caminho != null -> fotosProgresso(contexto).carregar(caminho, ladoMax)
            else -> null
        }
        value = false to bitmap
    }
    val (carregando, bitmap) = estado
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = descricao,
                contentScale = if (recortar) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            caminho == null && arquivoLocal == null -> Text(
                "Sem foto",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            carregando -> CircularProgressIndicator(Modifier.size(28.dp))
            else -> Text(
                "Sem internet?",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

/** RF15 — Fotos de progresso, agrupadas por data. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaFotosProgresso(
    fotos: List<FotoProgresso>,
    podeAlterar: Boolean,
    salvando: Boolean,
    aoAdicionar: () -> Unit,
    aoComparar: () -> Unit,
    aoApagar: (FotoProgresso, () -> Unit) -> Unit,
    aoVoltar: () -> Unit,
) {
    TelaProtegida()
    var abertaId by rememberSaveable { mutableStateOf<String?>(null) }
    val aberta = abertaId?.let { id -> fotos.firstOrNull { it.id == id } }
    if (aberta != null) {
        FotoAberta(aberta, podeAlterar, salvando, aoApagar = { aoApagar(aberta) { abertaId = null } }, aoFechar = { abertaId = null })
        return
    }
    BackHandler(onBack = aoVoltar)
    val porData = fotos.groupBy { it.data }.toSortedMap(reverseOrder())
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Fotos de progresso") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
                actions = { TextButton(onClick = aoComparar) { Text("Comparar") } },
            )
        },
        floatingActionButton = {
            if (podeAlterar) {
                ExtendedFloatingActionButton(
                    onClick = aoAdicionar,
                    icon = { Icon(painterResource(R.drawable.ic_mais), contentDescription = null) },
                    text = { Text("Adicionar fotos") },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    "Só você vê estas fotos: ficam guardadas na sua conta e no app, fora da galeria do celular.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (porData.isEmpty()) {
                item {
                    Text(
                        "Nenhuma foto ainda. Tire fotos de frente, de lado e de costas, sempre no mesmo lugar, " +
                            "com a mesma luz e a mesma distância, para comparar a evolução.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            items(porData.entries.toList(), key = { it.key }) { (data, doDia) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(dataLonga(data), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnguloFoto.entries.forEach { angulo ->
                            val foto = doDia.firstOrNull { it.angulo == angulo }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                ImagemProgresso(
                                    caminho = foto?.arquivoPath,
                                    descricao = "${angulo.rotulo}, ${dataCurta(data)}",
                                    modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f)
                                        .then(if (foto != null) Modifier.clickable { abertaId = foto.id } else Modifier),
                                )
                                Text(angulo.rotulo, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FotoAberta(foto: FotoProgresso, podeAlterar: Boolean, salvando: Boolean, aoApagar: () -> Unit, aoFechar: () -> Unit) {
    BackHandler(onBack = aoFechar)
    var confirmando by rememberSaveable { mutableStateOf(false) }
    if (confirmando) {
        AlertDialog(
            onDismissRequest = { confirmando = false },
            title = { Text("Apagar foto?") },
            text = { Text("A foto de ${foto.angulo.rotulo.lowercase()} de ${dataCurta(foto.data)} será apagada da sua conta.") },
            confirmButton = {
                TextButton(onClick = { confirmando = false; aoApagar() }, enabled = !salvando) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmando = false }) { Text("Cancelar") } },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${foto.angulo.rotulo} · ${dataCurta(foto.data)}") },
                navigationIcon = {
                    IconButton(onClick = aoFechar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
                actions = {
                    if (podeAlterar) TextButton(onClick = { confirmando = true }, enabled = !salvando) { Text("Apagar") }
                },
            )
        },
    ) { padding ->
        ImagemProgresso(
            caminho = foto.arquivoPath,
            descricao = "Foto de ${foto.angulo.rotulo.lowercase()}, ${dataCurta(foto.data)}",
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            ladoMax = null,
            recortar = false,
        )
    }
}

/** RF15 — Novas fotos de progresso: uma data e ate tres angulos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaNovasFotos(
    existentes: List<FotoProgresso>,
    salvando: Boolean,
    erro: String?,
    aoSalvar: (String, Map<AnguloFoto, String>) -> Unit,
    aoVoltar: () -> Unit,
) {
    TelaProtegida()
    BackHandler(enabled = !salvando, onBack = aoVoltar)
    val contexto = LocalContext.current
    val fotos = fotosProgresso(contexto)
    val escopo = rememberCoroutineScope()
    var data by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var frente by rememberSaveable { mutableStateOf<String?>(null) }
    var lado by rememberSaveable { mutableStateOf<String?>(null) }
    var costas by rememberSaveable { mutableStateOf<String?>(null) }
    var preparando by rememberSaveable { mutableStateOf<AnguloFoto?>(null) }
    var falhou by rememberSaveable { mutableStateOf(false) }
    var arquivoCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var anguloCamera by rememberSaveable { mutableStateOf<AnguloFoto?>(null) }

    fun atual(a: AnguloFoto) = when (a) { AnguloFoto.FRENTE -> frente; AnguloFoto.LADO -> lado; AnguloFoto.COSTAS -> costas }
    fun definir(a: AnguloFoto, v: String?) = when (a) {
        AnguloFoto.FRENTE -> frente = v
        AnguloFoto.LADO -> lado = v
        AnguloFoto.COSTAS -> costas = v
    }
    fun usar(a: AnguloFoto, uri: Uri) {
        preparando = a
        falhou = false
        escopo.launch {
            val pronta = fotos.preparar(uri)
            preparando = null
            if (pronta == null) falhou = true else definir(a, pronta)
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val arquivo = arquivoCamera
        val a = anguloCamera
        if (ok && arquivo != null && a != null) usar(a, Uri.fromFile(File(arquivo)))
    }
    var anguloGaleria by rememberSaveable { mutableStateOf<AnguloFoto?>(null) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val a = anguloGaleria
        if (uri != null && a != null) usar(a, uri)
    }
    val novas = AnguloFoto.entries.mapNotNull { a -> atual(a)?.let { a to it } }.toMap()
    val substitui = novas.keys.filter { a -> existentes.any { it.data == data && it.angulo == a } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Novas fotos") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar, enabled = !salvando) {
                        Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CampoData("Data", data, { it?.let { d -> data = d } }, Modifier.fillMaxWidth())
            Text(
                "Dica: mesmo lugar, mesma luz e mesma distância, de preferência pela manhã. " +
                    "As fotos não vão para a galeria do celular.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnguloFoto.entries.forEach { a ->
                val arquivo = atual(a)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(0.4f).aspectRatio(3f / 4f)) {
                        ImagemProgresso(
                            caminho = null,
                            arquivoLocal = arquivo,
                            descricao = "Nova foto de ${a.rotulo.lowercase()}",
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (preparando == a) CircularProgressIndicator(Modifier.size(28.dp).align(Alignment.Center))
                    }
                    Column(Modifier.weight(0.6f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(a.rotulo, style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(
                            onClick = {
                                val (novo, uri) = fotos.novoArquivoCamera()
                                arquivoCamera = novo.absolutePath
                                anguloCamera = a
                                camera.launch(uri)
                            },
                            enabled = !salvando && preparando == null,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (arquivo != null) "Nova foto" else "Tirar foto") }
                        OutlinedButton(
                            onClick = {
                                anguloGaleria = a
                                galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !salvando && preparando == null,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Galeria") }
                        if (arquivo != null) {
                            TextButton(onClick = { definir(a, null) }, enabled = !salvando) { Text("Remover") }
                        }
                    }
                }
            }
            if (falhou) {
                Text("Não foi possível abrir essa imagem.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (substitui.isNotEmpty()) {
                Text(
                    "Substitui a foto de " + substitui.joinToString(" e ") { it.rotulo.lowercase() } + " de ${dataCurta(data)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (erro != null) Text(erro, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = { aoSalvar(data, novas) },
                enabled = novas.isNotEmpty() && !salvando && preparando == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (salvando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Salvar")
            }
        }
    }
}

/** RF15 — Comparar duas datas: fotos lado a lado e medidas com a diferenca. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaCompararDatas(medidas: List<Medida>, fotos: List<FotoProgresso>, aoVoltar: () -> Unit) {
    TelaProtegida()
    BackHandler(onBack = aoVoltar)
    val datas = Comparacao.datas(medidas, fotos)
    val padrao = Comparacao.padrao(datas)
    var antes by rememberSaveable { mutableStateOf(padrao?.first) }
    var depois by rememberSaveable { mutableStateOf(padrao?.second) }
    // Datas que sumiram (registro apagado) voltam ao padrao.
    val a = antes?.takeIf { it in datas } ?: padrao?.first
    val d = depois?.takeIf { it in datas } ?: padrao?.second
    var anguloNome by rememberSaveable { mutableStateOf(AnguloFoto.FRENTE.name) }
    val angulo = AnguloFoto.valueOf(anguloNome)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Comparar datas") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (a == null || d == null) {
                Text(
                    "Para comparar, registre medidas ou fotos em pelo menos duas datas diferentes.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EscolhaData("Antes", a, datas, { antes = it }, Modifier.weight(1f))
                EscolhaData("Depois", d, datas, { depois = it }, Modifier.weight(1f))
            }
            val temFotos = fotos.any { it.data == a || it.data == d }
            if (temFotos) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnguloFoto.entries.forEach { x ->
                        FilterChip(selected = x == angulo, onClick = { anguloNome = x.name }, label = { Text(x.rotulo) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(a, d).forEach { data ->
                        val foto = Comparacao.foto(fotos, data, angulo)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            ImagemProgresso(
                                caminho = foto?.arquivoPath,
                                descricao = "${angulo.rotulo}, ${dataCurta(data)}",
                                modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                                ladoMax = 960,
                            )
                            Text(dataCurta(data), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            val linhas = Comparacao.linhas(medidas, a, d)
            if (linhas.isEmpty()) {
                Text(
                    "Sem medidas registradas nessas datas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column {
                    LinhaTabela("Medida", dataCurta(a), dataCurta(d), "Diferença", cabecalho = true)
                    HorizontalDivider()
                    val doisLados = linhas.any { it.campo.ladoEsquerdo }
                    linhas.forEach { l ->
                        LinhaTabela(
                            l.campo.rotulo(doisLados),
                            l.antes?.let { formatarMedida(l.campo, it) } ?: "—",
                            l.depois?.let { formatarMedida(l.campo, it) } ?: "—",
                            l.diferenca?.let { formatarVariacao(l.campo, it) } ?: "—",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaTabela(campo: String, antes: String, depois: String, diferenca: String, cabecalho: Boolean = false) {
    val estilo = if (cabecalho) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    val cor = if (cabecalho) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(campo, style = estilo, color = cor, modifier = Modifier.weight(1.1f))
        Text(antes, style = estilo, color = cor, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(depois, style = estilo, color = cor, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(
            diferenca,
            style = estilo,
            color = cor,
            fontWeight = if (cabecalho) null else FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EscolhaData(rotulo: String, data: String, datas: List<String>, aoEscolher: (String) -> Unit, modifier: Modifier = Modifier) {
    var aberto by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(rotulo, style = MaterialTheme.typography.labelSmall)
                Text(dataCurta(data))
            }
        }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            datas.forEach { x ->
                DropdownMenuItem(text = { Text(dataLonga(x)) }, onClick = { aberto = false; aoEscolher(x) })
            }
        }
    }
}
