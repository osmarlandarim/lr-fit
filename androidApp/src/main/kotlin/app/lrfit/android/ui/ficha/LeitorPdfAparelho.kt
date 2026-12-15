package app.lrfit.android.ui.ficha

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.lrfit.shared.domain.LinhaPdf
import app.lrfit.shared.domain.PalavraPdf
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * RF01 — Le o texto do PDF no proprio aparelho (o arquivo nao sai do celular), com a posicao
 * horizontal de cada palavra para separar as colunas da tabela.
 */
object LeitorPdfAparelho {

    /** PDF maior que isso nao e uma ficha (evita estourar a memoria). */
    private const val TAMANHO_MAXIMO = 30L * 1024 * 1024

    class PdfInvalido(mensagem: String) : Exception(mensagem)

    suspend fun ler(contexto: Context, uri: Uri): List<LinhaPdf> = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(contexto.applicationContext)
        val tamanho = tamanho(contexto, uri)
        if (tamanho != null && tamanho > TAMANHO_MAXIMO) throw PdfInvalido("O arquivo é grande demais para uma ficha.")
        val entrada = contexto.contentResolver.openInputStream(uri) ?: throw PdfInvalido("Não foi possível abrir o arquivo.")
        val documento = try {
            entrada.use { PDDocument.load(it) }
        } catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
            throw PdfInvalido("O PDF tem senha. Peça uma versão sem senha à treinadora.")
        } catch (e: java.io.IOException) {
            throw PdfInvalido("O arquivo não parece ser um PDF válido.")
        }
        documento.use { Extrator().ler(it) }
    }

    /** Nome do arquivo sem ".pdf", para sugerir o nome da ficha. */
    fun nomeArquivo(contexto: Context, uri: Uri): String? =
        consultar(contexto, uri, OpenableColumns.DISPLAY_NAME)?.substringBeforeLast(".pdf")?.substringBeforeLast(".PDF")?.trim()

    private fun tamanho(contexto: Context, uri: Uri): Long? = consultar(contexto, uri, OpenableColumns.SIZE)?.toLongOrNull()

    private fun consultar(contexto: Context, uri: Uri, coluna: String): String? = try {
        contexto.contentResolver.query(uri, arrayOf(coluna), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }

    private class Extrator : PDFTextStripper() {
        private val linhas = mutableListOf<LinhaPdf>()
        private val atual = mutableListOf<PalavraPdf>()

        init {
            sortByPosition = true
        }

        fun ler(doc: PDDocument): List<LinhaPdf> {
            getText(doc)
            fecharLinha()
            return linhas
        }

        override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
            // Um trecho pode ter espacos; separa as palavras pela posicao de cada letra.
            var inicio = -1
            val sb = StringBuilder()
            for ((i, p) in textPositions.withIndex()) {
                val c = p.unicode
                if (c.isNullOrBlank()) {
                    if (sb.isNotEmpty()) atual += PalavraPdf(sb.toString(), textPositions[inicio].xDirAdj)
                    sb.clear()
                    inicio = -1
                } else {
                    if (inicio < 0) inicio = i
                    sb.append(c)
                }
            }
            if (sb.isNotEmpty()) atual += PalavraPdf(sb.toString(), textPositions[inicio].xDirAdj)
        }

        override fun writeLineSeparator() = fecharLinha()

        override fun writePageEnd() {
            fecharLinha()
            super.writePageEnd()
        }

        private fun fecharLinha() {
            if (atual.isNotEmpty()) linhas += LinhaPdf(currentPageNo, atual.toList())
            atual.clear()
        }
    }
}
