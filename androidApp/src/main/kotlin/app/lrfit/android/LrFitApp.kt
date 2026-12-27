package app.lrfit.android

import android.app.Application
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.lrfit.android.atualizacao.Atualizador
import app.lrfit.shared.atualizacao.VersaoAppRepositorio
import app.lrfit.android.descanso.CronometroTreino
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.android.lembrete.LembreteMedidasAparelho
import app.lrfit.android.musica.ControleMusica
import app.lrfit.android.relogio.PonteRelogio
import app.lrfit.android.sync.SincronizacaoWorker
import app.lrfit.shared.admin.PainelAdminRepositorio
import app.lrfit.shared.auth.AuthRepositorio
import app.lrfit.shared.auth.SupabaseAuthRepositorio
import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.perfil.PerfilRepositorio
import app.lrfit.shared.perfil.SupabasePerfilRemoto
import app.lrfit.shared.supabase.LinksApp
import app.lrfit.shared.supabase.criarClienteSupabase
import app.lrfit.shared.suplemento.SupabaseSuplementoRemoto
import app.lrfit.shared.suplemento.SuplementoRepositorio
import app.lrfit.shared.treino.FotosExercicio
import app.lrfit.shared.treino.FotosProgresso
import app.lrfit.shared.treino.Sincronizador
import app.lrfit.shared.treino.SupabaseTreinoRemoto
import app.lrfit.shared.treino.TreinoRepositorio
import app.lrfit.shared.treino.TreinoRepositorioOffline
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.io.File

/** Dependencias do app, criadas uma vez (sem framework de injecao por enquanto). */
class LrFitApp : Application(), androidx.lifecycle.ViewModelStoreOwner {

    /**
     * ViewModels que vivem enquanto o processo vive (nao so enquanto a tela existe): o treino em
     * andamento continua recebendo o relogio quando a usuaria sai do app ou o Android fecha a
     * tela (o TreinoService mantem o processo).
     */
    override val viewModelStore = androidx.lifecycle.ViewModelStore()


    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val supabase: SupabaseClient by lazy {
        criarClienteSupabase(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY)
    }

    val authRepositorio: AuthRepositorio by lazy {
        SupabaseAuthRepositorio(supabase, escopo, LinksApp.BASE)
    }

    /** Banco no aparelho: o treino e gravado aqui primeiro (offline-first). */
    private val banco: BancoLrFit by lazy {
        BancoLrFit(AndroidSqliteDriver(BancoLrFit.Schema, this, "lrfit.db"))
    }

    private val remoto by lazy { SupabaseTreinoRemoto(supabase) }

    val usuarioId: () -> String? = { supabase.auth.currentUserOrNull()?.id }

    val treinoRepositorio: TreinoRepositorio by lazy {
        TreinoRepositorioOffline(
            remoto = remoto,
            banco = banco,
            usuarioId = usuarioId,
            aoMudar = { SincronizacaoWorker.agendar(this) },
            agora = System::currentTimeMillis,
        )
    }

    val perfilRepositorio: PerfilRepositorio by lazy {
        PerfilRepositorio(SupabasePerfilRemoto(supabase), banco, usuarioId, System::currentTimeMillis)
    }

    /** Suplementos e os dias em que foram tomados (vale sem internet; envia depois). */
    val suplementos: SuplementoRepositorio by lazy {
        SuplementoRepositorio(SupabaseSuplementoRemoto(supabase), banco, usuarioId, System::currentTimeMillis) {
            SincronizacaoWorker.agendar(this)
        }
    }

    /** Versoes novas para os testadores (APK fora da loja). */
    val atualizador: Atualizador by lazy { Atualizador(this, VersaoAppRepositorio(supabase)) }

    /** Painel do administrador: versao/ultimo acesso e numeros de uso do app. */
    val painelAdmin: PainelAdminRepositorio by lazy { PainelAdminRepositorio(supabase) }

    /** RF16 — Fotos de aparelho dos exercicios da usuaria. */
    val fotos: FotosAparelho by lazy { FotosAparelho(this, FotosExercicio(supabase)) }

    /** RF15 — Fotos de progresso (frente, lado, costas); copia so no armazenamento privado do app. */
    val fotosProgresso: FotosAparelho by lazy { FotosAparelho(this, FotosProgresso(supabase), PASTA_FOTOS_PROGRESSO) }

    val sincronizador: Sincronizador by lazy { Sincronizador(remoto, banco, usuarioId) }

    /** Bipes e vibracao do descanso, da serie cronometrada e do circuito (escolha no Perfil). */
    val avisos by lazy { app.lrfit.android.descanso.Avisos(this) }

    /** Preferencia de manter a tela ligada (durante o treino, sempre ou nao). */
    val telaLigada by lazy { app.lrfit.android.ui.perfil.TelaLigada(this) }
    val preferenciasTreino by lazy { app.lrfit.android.ui.perfil.PreferenciasTreino(this) }
    val travaFotos by lazy { app.lrfit.android.ui.perfil.TravaFotos(this) }

    /** Cor de destaque e modo claro/escuro (Perfil > Aparencia). */
    val aparencia by lazy { app.lrfit.android.ui.perfil.Aparencia(this) }

    /** Cronometro do treino e do descanso, compartilhado entre a tela e a notificacao. */
    val cronometro = CronometroTreino()

    /** Relogio (Wear OS): recebe o treino em andamento e devolve as series marcadas no pulso. */
    val relogio by lazy { PonteRelogio(this) }

    /** RF17 — Mini player da tela do treino (sessao de midia do app de musica). */
    val musica by lazy { ControleMusica(this) }

    /** RF15 — Lembrete para registrar as medidas. */
    val lembreteMedidas by lazy { LembreteMedidasAparelho(this) }

    /** Atividades de fora (pedal, corrida...) em arquivo .FIT: compartilhado ou da pasta vigiada. */
    val importadorAtividades by lazy { app.lrfit.android.importacao.ImportadorAtividades(this) }

    /** LGPD — Exclusao da conta: apaga o que o aparelho guarda da pessoa. */
    suspend fun apagarDadosLocais(usuarioId: String) = withContext(Dispatchers.IO) {
        banco.treinoQueries.apagarDadosDoUsuario(usuarioId)
        listOf(File(filesDir, "fotos_exercicio"), File(filesDir, PASTA_FOTOS_PROGRESSO), File(filesDir, "conta"), File(cacheDir, "fotos"), File(cacheDir, "compartilhar"), File(cacheDir, "pdf_recebido"), File(cacheDir, "pdf_ficha"), File(cacheDir, "ocr"))
            .forEach { it.deleteRecursively() }
        cronometro.encerrarTreino()
        deleteSharedPreferences(app.lrfit.android.ui.sessao.EstadoSaida.ARQUIVO)
        deleteSharedPreferences("lembrete_medidas")
        deleteSharedPreferences(app.lrfit.android.descanso.Avisos.ARQUIVO)
        deleteSharedPreferences(app.lrfit.android.ui.perfil.TelaLigada.ARQUIVO)
        deleteSharedPreferences(app.lrfit.android.ui.perfil.TravaFotos.ARQUIVO)
        deleteSharedPreferences(app.lrfit.android.ui.perfil.PreferenciasTreino.ARQUIVO)
        importadorAtividades.esquecerPasta()
        deleteSharedPreferences(app.lrfit.android.importacao.ImportadorAtividades.ARQUIVO)
        app.lrfit.android.lembrete.LembreteSuplementos.cancelarTodos(this@LrFitApp)
    }

    override fun onCreate() {
        super.onCreate()
        relogio.iniciar()
        // Envia o que ficou pendente de um treino anterior (roda quando houver internet).
        SincronizacaoWorker.agendar(this)
    }

    companion object {
        /** Copias das fotos de progresso no armazenamento privado do app (fora da galeria). */
        const val PASTA_FOTOS_PROGRESSO = "fotos_progresso"
    }
}
