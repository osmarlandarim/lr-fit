package app.lrfit.shared.atualizacao

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Versao publicada para os testadores (linha de versao_app, via ultima_versao). */
@Serializable
data class VersaoApp(
    val codigo: Int,
    val nome: String,
    /** Nome do arquivo no bucket "apk" (sem caminho; o banco so aceita [A-Za-z0-9._-]+.apk). */
    val arquivo: String,
    val sha256: String,
    val tamanho: Long,
    val notas: String? = null,
    val obrigatoria: Boolean = false,
)

/** Pergunta ao Supabase se ha versao mais nova que a instalada. */
class VersaoAppRepositorio(private val supabase: SupabaseClient) {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * A versao mais nova acima de [instalada], ou nulo se o app ja esta em dia.
     * Falha (sem rede etc.) volta como Result.failure; quem chama decide se ignora.
     */
    suspend fun maisNova(instalada: Int, plataforma: String = "android"): Result<VersaoApp?> =
        try {
            val texto = supabase.postgrest.rpc(
                "ultima_versao",
                buildJsonObject {
                    put("p_plataforma", plataforma)
                    put("p_instalada", instalada)
                },
            ).data
            val lista = json.decodeFromString(ListSerializer(VersaoApp.serializer()), texto)
            Result.success(lista.firstOrNull()?.takeIf { ARQUIVO_VALIDO.matches(it.arquivo) && SHA_VALIDO.matches(it.sha256) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    companion object {
        private val ARQUIVO_VALIDO = Regex("^[A-Za-z0-9._-]+\\.apk$")
        private val SHA_VALIDO = Regex("^[0-9a-f]{64}$")
    }
}
