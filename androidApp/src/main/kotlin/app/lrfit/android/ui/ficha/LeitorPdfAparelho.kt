package app.lrfit.android.ui.ficha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import app.lrfit.shared.domain.LeitorOcr
import app.lrfit.shared.domain.LinhaPdf
import app.lrfit.shared.domain.PalavraPdf
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * RF01 — Le o texto do PDF no proprio aparelho (o arquivo nao sai do celular), com a posicao
 * horizontal de cada palavra para separar as colunas da tabela. PDF escaneado (sem texto): cada
 * pagina vira imagem e o texto e reconhecido no aparelho (ML Kit), com a posicao de cada palavra.
 */
object LeitorPdfAparelho {

    /** PDF maior que isso nao e uma ficha (evita estourar a memoria). */
    private const val TAMANHO_MAXIMO = 30L * 1024 * 1024

    /** Escaneado: no maximo estas paginas (uma ficha tem poucas). */
    private const val PAGINAS_ESCANEADAS = 8

    /** Pontos do PDF -> pixels da imagem reconhecida (3 = cerca de 216 dpi). */
    private const val ESCALA = 3f

    class PdfInvalido(mensagem: String) : Exception(mensagem)

    /** [bytes]: o arquivo, para guardar no Storage depois de salvar a ficha. */
    class Leitura(val linhas: List<LinhaPdf>, val bytes: ByteArray, val escaneado: Boolean)

    suspend fun ler(contexto: Context, uri: Uri): Leitura = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(contexto.applicationContext)
        val tamanho = tamanho(contexto, uri)
        if (tamanho != null && tamanho > TAMANHO_MAXIMO) throw PdfInvalido("O arquivo é grande demais para uma ficha.")
        val bytes = contexto.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw PdfInvalido("Não foi possível abrir o arquivo.")
        if (bytes.size > TAMANHO_MAXIMO) throw PdfInvalido("O arquivo é grande demais para uma ficha.")
        val documento = try {
            PDDocument.load(bytes)
        } catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
            throw PdfInvalido("O PDF tem senha. Peça uma versão sem senha à treinadora.")
        } catch (e: java.io.IOException) {
            throw PdfInvalido("O arquivo não parece ser um PDF válido.")
        }
        val linhas = documento.use { Extrator().ler(it) }
        if (linhas.sumOf { it.palavras.size } >= LeitorOcr.MINIMO_PALAVRAS_TEXTO) return@withContext Leitura(linhas, bytes, false)
        // Sem texto: PDF escaneado ou foto da ficha.
        Leitura(reconhecer(contexto, bytes), bytes, true)
    }

    /** Desenha cada pagina e reconhece o texto no aparelho; x e y voltam em pontos do PDF. */
    private suspend fun reconhecer(contexto: Context, bytes: ByteArray): List<LinhaPdf> {
        val pasta = File(contexto.cacheDir, "ocr").apply { mkdirs() }
        val arquivo = File(pasta, "ficha.pdf").apply { writeBytes(bytes) }
        val reconhecedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val linhas = mutableListOf<LinhaPdf>()
            ParcelFileDescriptor.open(arquivo, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    for (i in 0 until minOf(renderer.pageCount, PAGINAS_ESCANEADAS)) {
                        val bmp = renderer.openPage(i).use { pagina ->
                            Bitmap.createBitmap((pagina.width * ESCALA).toInt(), (pagina.height * ESCALA).toInt(), Bitmap.Config.ARGB_8888).also {
                                it.eraseColor(Color.WHITE)
                                pagina.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                        val texto = try {
                            suspendCancellableCoroutine<com.google.mlkit.vision.text.Text> { cont ->
                                reconhecedor.process(InputImage.fromBitmap(bmp, 0))
                                    .addOnSuccessListener { cont.resume(it) }
                                    .addOnFailureListener { cont.resumeWithException(it) }
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            throw PdfInvalido(
                                "Este PDF não tem texto (é uma imagem) e não consegui reconhecer as letras. " +
                                    "Se for a primeira vez, confira a internet: o celular baixa o leitor de texto uma vez.",
                            )
                        } finally {
                            bmp.recycle()
                        }
                        val palavras = texto.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { e ->
                            val caixa = e.boundingBox ?: return@mapNotNull null
                            LeitorOcr.PalavraOcr(e.text, caixa.left / ESCALA, caixa.exactCenterY() / ESCALA, caixa.height() / ESCALA)
                        }
                        linhas += LeitorOcr.linhas(i + 1, palavras)
                    }
                }
            }
            return linhas
        } catch (e: PdfInvalido) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw PdfInvalido("Não foi possível ler este PDF.")
        } finally {
            reconhecedor.close()
            arquivo.delete()
        }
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
