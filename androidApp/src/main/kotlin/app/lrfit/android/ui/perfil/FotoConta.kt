package app.lrfit.android.ui.perfil

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Foto da conta Google no Perfil. Guarda uma copia no aparelho (aparece sem internet)
 * e baixa de novo quando o endereco muda (a pessoa trocou a foto no Google).
 */
@Composable
fun fotoDaConta(url: String?): ImageBitmap? {
    val contexto = LocalContext.current.applicationContext
    val foto by produceState<ImageBitmap?>(null, url) {
        value = if (url == null) null else withContext(Dispatchers.IO) { FotoConta.carregar(contexto, url) }
    }
    return foto
}

internal object FotoConta {
    private const val PASTA = "conta"

    fun carregar(contexto: Context, url: String): ImageBitmap? {
        val pasta = File(contexto.filesDir, PASTA).apply { mkdirs() }
        val arquivo = File(pasta, "foto-${url.hashCode().toUInt()}.img")
        if (!arquivo.exists()) {
            try {
                baixar(maior(url), arquivo)
                pasta.listFiles()?.filter { it != arquivo }?.forEach { it.delete() }
            } catch (e: Exception) {
                Log.w("FotoConta", "Nao foi possivel baixar a foto da conta", e)
                arquivo.delete()
                return null
            }
        }
        return BitmapFactory.decodeFile(arquivo.path)?.asImageBitmap()
    }

    /** O Google entrega a foto com 96 px ("=s96-c"); pede 192 px para ficar nitida. */
    private fun maior(url: String) = url.replace(Regex("=s\\d+-c$"), "=s192-c")

    private fun baixar(url: String, destino: File) {
        val conexao = URL(url).openConnection() as HttpURLConnection
        try {
            conexao.connectTimeout = 10_000
            conexao.readTimeout = 10_000
            check(conexao.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${conexao.responseCode}" }
            val temporario = File(destino.path + ".tmp")
            conexao.inputStream.use { entrada -> temporario.outputStream().use { entrada.copyTo(it) } }
            check(BitmapFactory.decodeFile(temporario.path) != null) { "imagem invalida" }
            temporario.renameTo(destino)
        } finally {
            conexao.disconnect()
        }
    }
}
