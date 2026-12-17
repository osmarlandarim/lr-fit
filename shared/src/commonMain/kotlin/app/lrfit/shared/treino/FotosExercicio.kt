package app.lrfit.shared.treino

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType

/** Fotos num bucket privado do Storage, na pasta do usuario (`<usuario_id>/...`). */
interface ArmazemFotos {
    /** Envia a foto (JPEG) e devolve o caminho no bucket. */
    suspend fun enviar(prefixo: String, jpeg: ByteArray, agoraMillis: Long): String
    suspend fun baixar(caminho: String): ByteArray
    suspend fun apagar(caminho: String)
}

/**
 * Bucket privado do Storage. Caminho: `<usuario_id>/<prefixo>-<millis>.jpg` (um nome novo a cada
 * troca, entao a copia guardada no aparelho nunca fica desatualizada).
 */
open class FotosBucket(private val supabase: SupabaseClient, nomeBucket: String) : ArmazemFotos {

    private val bucket = supabase.storage.from(nomeBucket)

    override suspend fun enviar(prefixo: String, jpeg: ByteArray, agoraMillis: Long): String {
        val usuario = supabase.auth.currentUserOrNull()?.id ?: error("Sem usuário logado")
        val caminho = "$usuario/$prefixo-$agoraMillis.jpg"
        bucket.upload(caminho, jpeg) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        return caminho
    }

    override suspend fun baixar(caminho: String): ByteArray = bucket.downloadAuthenticated(caminho)

    override suspend fun apagar(caminho: String) {
        bucket.delete(caminho)
    }
}

/** RF16 — Foto do aparelho dos exercicios da usuaria, no bucket privado `fotos-exercicio`. */
class FotosExercicio(supabase: SupabaseClient) : FotosBucket(supabase, BUCKET) {
    companion object {
        const val BUCKET = "fotos-exercicio"
    }
}

/** RF15 — Fotos de progresso (frente, lado, costas), no bucket privado `fotos-progresso`. */
class FotosProgresso(supabase: SupabaseClient) : FotosBucket(supabase, BUCKET) {
    companion object {
        const val BUCKET = "fotos-progresso"
    }
}
