package app.lrfit.android.ui.perfil

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate

/** LGPD — Salva o JSON com os dados da conta e abre o "Compartilhar" do Android. */
object ExportarDados {

    fun compartilhar(contexto: Context, json: String) {
        val pasta = File(contexto.cacheDir, "compartilhar").apply { mkdirs() }
        val arquivo = File(pasta, "lrfit-meus-dados-${LocalDate.now()}.json")
        arquivo.writeText(json)
        val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", arquivo)
        val envio = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Meus dados do LR-FIT")
            clipData = ClipData.newRawUri(arquivo.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        contexto.startActivity(
            Intent.createChooser(envio, "Salvar ou enviar meus dados").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
