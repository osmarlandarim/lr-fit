package app.lrfit.android.fotos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import app.lrfit.shared.treino.FotosExercicio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * RF16 — Fotos de aparelho: preparo da imagem (camera ou galeria), envio ao Storage e copia
 * no aparelho, para a foto abrir sem internet depois de vista uma vez.
 */
class FotosAparelho(private val context: Context, private val remoto: FotosExercicio) {

    private val pastaNovas get() = File(context.cacheDir, "fotos").apply { mkdirs() }
    private val pastaCopias get() = File(context.filesDir, "fotos_exercicio").apply { mkdirs() }

    private fun copia(caminho: String) = File(pastaCopias, caminho.replace('/', '_'))

    /** Arquivo vazio e o Uri para a camera gravar nele. */
    fun novoArquivoCamera(): Pair<File, Uri> {
        val arquivo = File(pastaNovas, "camera-${System.currentTimeMillis()}.jpg")
        return arquivo to FileProvider.getUriForFile(context, "${context.packageName}.fotos", arquivo)
    }

    /**
     * Le a imagem escolhida, reduz para no maximo [LADO_MAX] px e grava em JPEG.
     * Devolve o caminho do arquivo pronto para enviar, ou null se a imagem nao abriu.
     */
    suspend fun preparar(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodificar(uri) ?: return@withContext null
            val escala = LADO_MAX.toFloat() / max(bitmap.width, bitmap.height)
            val final = if (escala < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * escala).roundToInt(), (bitmap.height * escala).roundToInt(), true)
            } else bitmap
            val destino = File(pastaNovas, "pronta-${System.currentTimeMillis()}.jpg")
            destino.outputStream().use { final.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            destino.absolutePath
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** ImageDecoder ja aplica a rotacao da camera (EXIF); antes do Android 9 fica como veio. */
    private fun decodificar(uri: Uri): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maior = max(info.size.width, info.size.height)
                if (maior > LADO_MAX * 2) decoder.setTargetSampleSize(maior / (LADO_MAX * 2) + 1)
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }

    /** Envia a foto preparada e guarda a copia local. Devolve o caminho no Storage. */
    suspend fun enviar(exercicioId: String, arquivoLocal: String): String {
        val arquivo = File(arquivoLocal)
        val bytes = withContext(Dispatchers.IO) { arquivo.readBytes() }
        val caminho = remoto.enviar(exercicioId, bytes, System.currentTimeMillis())
        withContext(Dispatchers.IO) {
            copia(caminho).writeBytes(bytes)
            arquivo.delete()
        }
        return caminho
    }

    /** Foto do exercicio: da copia no aparelho ou, sem copia, baixada do Storage. Null se nao der. */
    suspend fun carregar(caminho: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val local = copia(caminho)
            if (!local.exists()) local.writeBytes(remoto.baixar(caminho))
            BitmapFactory.decodeFile(local.absolutePath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Apaga do Storage e do aparelho; falha (ex.: sem internet) nao impede o resto. */
    suspend fun apagar(caminho: String) {
        withContext(Dispatchers.IO) { copia(caminho).delete() }
        try {
            remoto.apagar(caminho)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    companion object {
        const val LADO_MAX = 1280
    }
}
