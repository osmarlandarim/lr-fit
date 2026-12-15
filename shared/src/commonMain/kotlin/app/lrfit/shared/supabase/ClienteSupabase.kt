package app.lrfit.shared.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage

/** Endereco dos links de e-mail (confirmacao de cadastro e nova senha) que abrem o app. */
object LinksApp {
    const val ESQUEMA = "lrfit"
    const val HOST = "auth"
    const val BASE = "$ESQUEMA://$HOST"
    const val CAMINHO_RECUPERAR = "/recuperar"
}

/**
 * Cria o cliente do Supabase usado em todo o app.
 * A chave e a publishable key (publica); a seguranca dos dados vem do RLS no banco.
 */
fun criarClienteSupabase(url: String, chavePublica: String): SupabaseClient =
    createSupabaseClient(supabaseUrl = url, supabaseKey = chavePublica) {
        install(Auth) {
            flowType = FlowType.PKCE
            scheme = LinksApp.ESQUEMA
            host = LinksApp.HOST
            autoLoadFromStorage = true
            alwaysAutoRefresh = true
        }
        install(Postgrest)
        install(Storage)
    }
