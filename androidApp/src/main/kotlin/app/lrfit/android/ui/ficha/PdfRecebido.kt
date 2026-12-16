package app.lrfit.android.ui.ficha

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * RF01 — PDF recebido de outro app (WhatsApp › Compartilhar, ou "Abrir com" LR-FIT).
 * O arquivo e copiado na hora para o cache do app (a permissao de leitura dada pelo outro app
 * e temporaria) e fica aqui ate a tela de importacao abrir, inclusive depois do login.
 */
object PdfRecebido {

    data class Pendente(val arquivo: File, val nome: String?)

    private val _pendente = MutableStateFlow<Pendente?>(null)
    val pendente: StateFlow<Pendente?> = _pendente.asStateFlow()

    const val PASTA = "pdf_recebido"

    /** PDF que veio no intent, ou nulo se o intent nao traz um PDF. */
    fun uriDoIntent(intent: Intent?): Uri? {
        if (intent == null) return null
        val tipoPdf = intent.type == "application/pdf"
        return when (intent.action) {
            Intent.ACTION_SEND -> if (!tipoPdf) null else if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            Intent.ACTION_VIEW -> intent.data?.takeIf { tipoPdf && it.scheme != "lrfit" }
            else -> null
        }
    }

    /** Copia o PDF para o app e deixa pendente. Devolve false se nao conseguiu ler. */
    suspend fun receber(contexto: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val nome = LeitorPdfAparelho.nomeArquivo(contexto, uri)
            val pasta = File(contexto.cacheDir, PASTA).apply { mkdirs() }
            val destino = File(pasta, "ficha.pdf")
            val entrada = contexto.contentResolver.openInputStream(uri) ?: return@withContext false
            entrada.use { e -> destino.outputStream().use { e.copyTo(it) } }
            _pendente.value = Pendente(destino, nome)
            true
        } catch (e: Exception) {
            Log.w("LrFit", "PDF recebido ilegivel: " + uri, e)
            false
        }
    }

    fun consumir() {
        _pendente.value = null
    }
}
