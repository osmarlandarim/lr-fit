package app.lrfit.shared.treino

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType

/**
 * RF16 — Foto do aparelho dos exercicios da usuaria, no bucket privado `fotos-exercicio`.
 * Caminho: `<usuario_id>/<exercicio_id>-<millis>.jpg` (um nome novo a cada troca, entao a copia
 * guardada no aparelho nunca fica desatualizada).
 */
class FotosExercicio(private val supabase: SupabaseClient) {

    private val bucket get() = supabase.storage.from(BUCKET)

    /** Envia a foto (JPEG) e devolve o caminho para gravar em [app.lrfit.shared.domain.Exercicio.fotoPath]. */
    suspend fun enviar(exercicioId: String, jpeg: ByteArray, agoraMillis: Long): String {
        val usuario = supabase.auth.currentUserOrNull()?.id ?: error("Sem usuário logado")
        val caminho = "$usuario/$exercicioId-$agoraMillis.jpg"
        bucket.upload(caminho, jpeg) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        return caminho
    }

    suspend fun baixar(caminho: String): ByteArray = bucket.downloadAuthenticated(caminho)

    suspend fun apagar(caminho: String) {
        bucket.delete(caminho)
    }

    companion object {
        const val BUCKET = "fotos-exercicio"
    }
}
