package app.lrfit.android.ui.exercicios

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.lrfit.android.LrFitApp
import app.lrfit.android.R
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.android.ui.ficha.NovoExercicioUi
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.treino.Catalogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun fotosAparelho(): FotosAparelho = (LocalContext.current.applicationContext as LrFitApp).fotos

/** Nome do exercicio com o icone de informacao; tocar abre "como fazer" (RF16). */
@Composable
fun NomeComInfo(nome: String, style: TextStyle, aoClicar: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(4.dp)).clickable(onClickLabel = "Como fazer", onClick = aoClicar),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(nome, style = style, modifier = Modifier.weight(1f, fill = false))
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = "Como fazer",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Foto do aparelho: [arquivoLocal] (recem-escolhida, ainda nao enviada) ou [caminho] no Storage
 * (copia do aparelho ou download). Nao mostra nada se nao houver foto ou se ela nao abrir.
 */
@Composable
fun FotoExercicio(caminho: String?, arquivoLocal: String? = null, modifier: Modifier = Modifier) {
    val fotos = fotosAparelho()
    val estado by produceState<Pair<Boolean, Bitmap?>>(true to null, caminho, arquivoLocal) {
        value = true to null
        val bitmap = when {
            arquivoLocal != null -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(arquivoLocal) }
            caminho != null -> fotos.carregar(caminho)
            else -> null
        }
        value = false to bitmap
    }
    if (caminho == null && arquivoLocal == null) return
    val (carregando, bitmap) = estado
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Foto do aparelho",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).clip(RoundedCornerShape(12.dp)),
            )
            carregando -> CircularProgressIndicator(Modifier.size(32.dp))
            else -> Text(
                "Não foi possível abrir a foto (sem internet?).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** RF16 — Painel "como fazer": musculos, equipamento, descricao, foto e busca no YouTube. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetalheExercicio(
    exercicio: Exercicio,
    catalogo: Catalogo,
    /** Nome como esta na ficha da treinadora (RF01), quando diferente do cadastro. */
    nomeFicha: String? = null,
    aoFechar: () -> Unit,
) {
    val context = LocalContext.current
    val nomeNaFicha = nomeFicha?.trim()?.takeIf { it.isNotEmpty() && !it.equals(exercicio.nome, ignoreCase = true) }
    ModalBottomSheet(onDismissRequest = aoFechar) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(nomeNaFicha ?: exercicio.nome, style = MaterialTheme.typography.titleLarge)
            if (nomeNaFicha != null) Linha("Exercício do cadastro", exercicio.nome)
            FotoExercicio(exercicio.fotoPath)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Linha("Músculo principal", catalogo.nomeMusculo(exercicio.musculoPrincipal))
                if (exercicio.musculosSecundarios.isNotEmpty()) {
                    Linha("Secundários", exercicio.musculosSecundarios.joinToString(", ") { catalogo.nomeMusculo(it) })
                }
                Linha("Equipamento", exercicio.equipamento.rotulo())
            }

            val descricao = exercicio.descricao?.takeIf { it.isNotBlank() }
            when {
                descricao != null -> Text(descricao, style = MaterialTheme.typography.bodyLarge)
                exercicio.proprio -> Text(
                    "Sem descrição. Você pode escrever uma e colocar a foto do aparelho em Perfil › Meus exercícios.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedButton(onClick = { abrirYoutube(context, nomeNaFicha ?: exercicio.nome) }, modifier = Modifier.fillMaxWidth()) {
                Text("Ver no YouTube")
            }
            Text(
                if (nomeNaFicha != null) {
                    "Busca pelo nome que está na sua ficha (precisa de internet)."
                } else {
                    "Abre a busca pelo nome do exercício no YouTube (precisa de internet)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Linha(rotulo: String, valor: String) {
    Text(
        "$rotulo: $valor",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun abrirYoutube(context: Context, nome: String) {
    val busca = Uri.encode("$nome exercício como fazer")
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$busca"))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}

/** RF16 — Campo de foto do aparelho no formulario do exercicio: camera, galeria ou remover. */
@Composable
fun CampoFotoAparelho(ui: NovoExercicioUi, aoMudar: ((NovoExercicioUi) -> NovoExercicioUi) -> Unit) {
    val fotos = fotosAparelho()
    val escopo = rememberCoroutineScope()
    var preparando by rememberSaveable { mutableStateOf(false) }
    var falhou by rememberSaveable { mutableStateOf(false) }
    var arquivoCamera by rememberSaveable { mutableStateOf<String?>(null) }

    fun usar(uri: Uri) {
        preparando = true
        falhou = false
        escopo.launch {
            val pronta = fotos.preparar(uri)
            preparando = false
            if (pronta == null) falhou = true else aoMudar { it.copy(fotoNova = pronta) }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val arquivo = arquivoCamera
        if (ok && arquivo != null) usar(Uri.fromFile(java.io.File(arquivo)))
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usar(uri)
    }

    Text("Foto do aparelho (opcional)", style = MaterialTheme.typography.titleSmall)
    Text(
        "Ajuda a reconhecer a máquina da sua academia. Fica visível só para você.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FotoExercicio(caminho = ui.fotoAtual, arquivoLocal = ui.fotoNova)
    if (preparando) CircularProgressIndicator(Modifier.size(32.dp))
    if (falhou) {
        Text("Não foi possível abrir essa imagem.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    val temFoto = ui.fotoNova != null || ui.fotoAtual != null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                val (arquivo, uri) = fotos.novoArquivoCamera()
                arquivoCamera = arquivo.absolutePath
                camera.launch(uri)
            },
            enabled = !ui.salvando && !preparando,
        ) { Text(if (temFoto) "Nova foto" else "Tirar foto") }
        OutlinedButton(
            onClick = { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !ui.salvando && !preparando,
        ) { Text("Galeria") }
        if (temFoto) {
            TextButton(onClick = { aoMudar { it.copy(fotoNova = null, fotoAtual = null) } }, enabled = !ui.salvando) {
                Text("Remover")
            }
        }
    }
}
