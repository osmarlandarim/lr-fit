package app.lrfit.android.ui.ficha

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import app.lrfit.android.LrFitApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * RF01 — Abre o PDF original da ficha (guardado no Storage privado ao importar) no leitor de PDF
 * do aparelho. O arquivo fica so no cache do app e e apagado ao sair da conta.
 */
@Composable
fun BotaoPdfOriginal(caminho: String) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var abrindo by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    TextButton(
        enabled = !abrindo,
        onClick = {
            abrindo = true
            erro = null
            escopo.launch {
                try {
                    val app = contexto.applicationContext as LrFitApp
                    val bytes = app.treinoRepositorio.baixarPdfFicha(caminho)
                    val arquivo = withContext(Dispatchers.IO) {
                        File(contexto.cacheDir, "pdf_ficha").apply { mkdirs() }.resolve("ficha.pdf").apply { writeBytes(bytes) }
                    }
                    val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", arquivo)
                    val abrir = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/pdf")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try {
                        contexto.startActivity(Intent.createChooser(abrir, "Abrir a ficha"))
                    } catch (e: ActivityNotFoundException) {
                        erro = "Nenhum app para abrir PDF neste aparelho."
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    erro = "Não consegui baixar o PDF. Confira a internet e tente de novo."
                } finally {
                    abrindo = false
                }
            }
        },
    ) { Text(if (abrindo) "Abrindo o PDF…" else "Abrir o PDF original da ficha") }
    erro?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}
