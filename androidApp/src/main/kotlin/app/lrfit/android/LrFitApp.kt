package app.lrfit.android

import android.app.Application
import app.lrfit.shared.auth.AuthRepositorio
import app.lrfit.shared.auth.SupabaseAuthRepositorio
import app.lrfit.shared.supabase.LinksApp
import app.lrfit.shared.supabase.criarClienteSupabase
import app.lrfit.shared.treino.SupabaseTreinoRepositorio
import app.lrfit.shared.treino.TreinoRepositorio
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Dependencias do app, criadas uma vez (sem framework de injecao por enquanto). */
class LrFitApp : Application() {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val supabase: SupabaseClient by lazy {
        criarClienteSupabase(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY)
    }

    val authRepositorio: AuthRepositorio by lazy {
        SupabaseAuthRepositorio(supabase, escopo, LinksApp.BASE)
    }

    val treinoRepositorio: TreinoRepositorio by lazy { SupabaseTreinoRepositorio(supabase) }
}
