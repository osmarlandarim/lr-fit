package app.lrfit.android

import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.widget.Toast
import app.lrfit.android.ui.ficha.PdfRecebido
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.lrfit.android.descanso.TreinoService
import app.lrfit.android.importacao.ImportadorAtividades
import app.lrfit.android.ui.AppRaiz
import app.lrfit.android.ui.perfil.PerfilViewModel
import app.lrfit.android.ui.exercicios.MeusExerciciosViewModel
import app.lrfit.android.ui.LrFitTheme
import app.lrfit.android.ui.temaEscuro
import app.lrfit.android.ui.auth.AuthViewModel
import app.lrfit.android.ui.ficha.EditorFichaViewModel
import app.lrfit.android.ui.sessao.SessaoViewModel
import app.lrfit.android.ui.treino.TreinoViewModel
import app.lrfit.shared.supabase.LinksApp
import io.github.jan.supabase.auth.handleDeeplinks
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// FragmentActivity: a confirmacao por digital (BiometricPrompt) precisa dela.
class MainActivity : FragmentActivity() {

    private val app get() = application as LrFitApp

    private val authViewModel: AuthViewModel by viewModels { AuthViewModel.fabrica(app.authRepositorio, app::apagarDadosLocais) }
    private val treinoViewModel: TreinoViewModel by viewModels { TreinoViewModel.fabrica(app.treinoRepositorio) }
    private val editorViewModel: EditorFichaViewModel by viewModels { EditorFichaViewModel.fabrica(app.treinoRepositorio, app.fotos) }
    // Do app, nao da tela: o "Marcar série" do relogio funciona mesmo depois de sair do app pelo voltar.
    private val sessaoViewModel: SessaoViewModel by lazy {
        androidx.lifecycle.ViewModelProvider(app, SessaoViewModel.fabrica(app.treinoRepositorio, app.cronometro, app.relogio, app.fotos, app.musica))[SessaoViewModel::class.java]
    }
    private val perfilViewModel: PerfilViewModel by viewModels { PerfilViewModel.fabrica(app.perfilRepositorio) }
    private val meusExerciciosViewModel: MeusExerciciosViewModel by viewModels { MeusExerciciosViewModel.fabrica(app.treinoRepositorio, app.fotos) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tratarLink(intent)
        // Recriada (ex.: girou a tela): o PDF desse intent ja foi recebido.
        if (savedInstanceState == null) {
            receberPdf(intent)
            receberAtividade(intent)
        }
        manterNotificacaoDoTreino()
        setContent {
            val escuro = temaEscuro()
            // Icones da barra de status conforme o tema do app (que pode ser diferente do celular).
            DisposableEffect(escuro) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { escuro },
                    navigationBarStyle = SystemBarStyle.auto(CORTINA_CLARA, CORTINA_ESCURA) { escuro },
                )
                onDispose {}
            }
            LrFitTheme(escuro = escuro) {
                AppRaiz(authViewModel, treinoViewModel, editorViewModel, sessaoViewModel, perfilViewModel, meusExerciciosViewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.travaFotos.appVoltou()
        // Testadores: procura versao nova ao abrir ou voltar ao app (no maximo uma vez por hora).
        lifecycleScope.launch { app.atualizador.verificar() }
        // Pasta de atividades (.FIT): procura arquivos novos ao abrir o app.
        lifecycleScope.launch { app.importadorAtividades.verificarAoAbrir() }
    }

    override fun onStop() {
        super.onStop()
        app.travaFotos.appSaiu()
        app.atualizador.appSaiu()
    }

    /** Toque em qualquer lugar do app: reinicia a contagem do limite da tela ligada. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) app.telaLigada.tocou()
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tratarLink(intent)
        receberPdf(intent)
        receberAtividade(intent)
    }

    /** Arquivo .FIT vindo do iGPSPORT, relogio etc. (Compartilhar ou "Abrir com"). */
    private fun receberAtividade(intent: Intent?) {
        if (intent == null || intent.type == "application/pdf") return
        lifecycleScope.launch {
            // Le o nome do arquivo fora da thread da tela.
            val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ImportadorAtividades.uriDoIntent(this@MainActivity, intent)
            }
            if (uri == null) {
                // Texto ou link compartilhado com "Importar atividade".
                if (intent.action == Intent.ACTION_SEND) {
                    app.importadorAtividades.avisar("Nada para importar", "Para importar uma atividade, compartilhe o arquivo .FIT do pedal ou da corrida.")
                }
                return@launch
            }
            app.importadorAtividades.importarArquivo(uri)
        }
    }

    /** RF01 — PDF da ficha vindo do WhatsApp (Compartilhar) ou de "Abrir com". */
    private fun receberPdf(intent: Intent?) {
        val uri = PdfRecebido.uriDoIntent(intent) ?: return
        lifecycleScope.launch {
            if (!PdfRecebido.receber(this@MainActivity, uri)) {
                Toast.makeText(this@MainActivity, "Não foi possível abrir o PDF.", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Com treino em andamento, mantem o servico da notificacao (descanso com a tela bloqueada).
     * O servico so pode ser iniciado com o app aberto; ele se encerra sozinho quando o treino acaba.
     */
    private fun manterNotificacaoDoTreino() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.cronometro.estado.map { it != null }.distinctUntilChanged().collect { ativo ->
                    if (ativo) TreinoService.iniciar(this@MainActivity)
                }
            }
        }
    }

    /** Links dos e-mails do Supabase: confirmacao de conta (entra direto) e nova senha. */
    private fun tratarLink(intent: Intent?) {
        val dados = intent?.data ?: return
        if (dados.scheme != LinksApp.ESQUEMA || dados.host != LinksApp.HOST) return
        val recuperacao = dados.path == LinksApp.CAMINHO_RECUPERAR
        app.supabase.handleDeeplinks(intent, onSessionSuccess = {
            if (recuperacao) authViewModel.abrirNovaSenha()
        })
    }
}

/** Fundo da barra de navegacao por botoes (os mesmos do enableEdgeToEdge padrao). */
private val CORTINA_CLARA = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val CORTINA_ESCURA = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)
