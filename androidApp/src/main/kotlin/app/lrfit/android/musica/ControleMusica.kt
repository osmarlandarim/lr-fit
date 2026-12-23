package app.lrfit.android.musica

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A musica que toca em outro app (Spotify, YouTube Music, Samsung Music...). */
data class MusicaTocando(
    val titulo: String,
    val artista: String?,
    val capa: Bitmap?,
    val tocando: Boolean,
)

/**
 * RF17 — Mini player na tela do treino: le a sessao de midia do player que estiver tocando e
 * manda tocar/pausar, avancar e voltar. Funciona com qualquer player, mas o Android so entrega
 * as sessoes de midia a apps com acesso as notificacoes ([OuvinteNotificacoes]).
 * A opcao e desligada por padrao e fica so no aparelho.
 */
class ControleMusica(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)
    private val componente = ComponentName(app, OuvinteNotificacoes::class.java)
    private val sessoes by lazy { app.getSystemService(MediaSessionManager::class.java) }
    private val principal = Handler(Looper.getMainLooper())

    private val _ligado = MutableStateFlow(prefs.getBoolean(CHAVE_LIGADO, false))
    /** A usuaria ligou o mini player no Perfil. */
    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()

    private val _musica = MutableStateFlow<MusicaTocando?>(null)
    /** O que esta tocando agora (nulo = nada tocando ou sem acesso). */
    val musica: StateFlow<MusicaTocando?> = _musica.asStateFlow()

    private var controles: List<MediaController> = emptyList()
    private var atual: MediaController? = null
    private var observando = false

    /** Quem quer acompanhar o player agora: a tela do treino e/ou o relogio. */
    private val interessados = mutableSetOf<String>()

    fun ligar(ligado: Boolean) {
        prefs.edit { putBoolean(CHAVE_LIGADO, ligado) }
        _ligado.value = ligado
        if (!ligado) desligar() else if (interessados.isNotEmpty()) comecar()
    }

    /** O Android liberou o acesso as notificacoes para o LR-FIT. */
    fun temAcesso(): Boolean = app.packageName in NotificationManagerCompat.getEnabledListenerPackages(app)

    /**
     * Comeca a acompanhar o player: [quem] e a tela do treino ([TELA]) ou o relogio ([RELOGIO]),
     * que precisa da musica mesmo com o celular bloqueado durante o treino.
     */
    fun observar(quem: String = TELA) {
        interessados += quem
        comecar()
    }

    /** [quem] nao precisa mais do player; para de acompanhar quando ninguem mais precisa. */
    fun parar(quem: String = TELA) {
        interessados -= quem
        if (interessados.isEmpty()) desligar()
    }

    private fun comecar() {
        if (observando || !_ligado.value || !temAcesso()) return
        try {
            sessoes.addOnActiveSessionsChangedListener(aoMudarSessoes, componente, principal)
            observando = true
            trocarControles(sessoes.getActiveSessions(componente))
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem acesso as sessoes de midia", e)
        }
    }

    private fun desligar() {
        if (observando) runCatching { sessoes.removeOnActiveSessionsChangedListener(aoMudarSessoes) }
        observando = false
        trocarControles(emptyList())
    }

    fun tocarOuPausar() {
        val c = atual ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun proxima() = atual?.transportControls?.skipToNext() ?: Unit
    fun anterior() = atual?.transportControls?.skipToPrevious() ?: Unit

    /**
     * Abre o app de musica: o que esta tocando; senao o ultimo usado no treino; senao o app de
     * musica padrao do celular. Devolve falso se nao achou nenhum.
     */
    fun abrirApp(context: Context): Boolean {
        atual?.sessionActivity?.let { pendente ->
            try {
                // Android 14+: a tela do player so abre se o LR-FIT (que esta na frente) autorizar.
                val opcoes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle()
                } else {
                    null
                }
                pendente.send(context, 0, null, null, null, null, opcoes)
                return true
            } catch (_: PendingIntent.CanceledException) {
            }
        }
        val candidatos = listOfNotNull(
            atual?.packageName?.let { context.packageManager.getLaunchIntentForPackage(it) },
            prefs.getString(CHAVE_ULTIMO_APP, null)?.let { context.packageManager.getLaunchIntentForPackage(it) },
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC),
        )
        for (intent in candidatos) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    /** Tela do Android onde a usuaria libera o acesso as notificacoes para o LR-FIT. */
    fun intentLiberarAcesso(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, componente.flattenToString())
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }

    // --- Sessoes de midia -------------------------------------------------------------------

    private val aoMudarSessoes = MediaSessionManager.OnActiveSessionsChangedListener { lista ->
        trocarControles(lista.orEmpty())
    }

    private val aoMudarPlayer = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = escolher()
        override fun onMetadataChanged(metadata: MediaMetadata?) = escolher()
        override fun onSessionDestroyed() = escolher()
    }

    private fun trocarControles(novos: List<MediaController>) {
        controles.forEach { runCatching { it.unregisterCallback(aoMudarPlayer) } }
        controles = novos
        novos.forEach { it.registerCallback(aoMudarPlayer, principal) }
        escolher()
    }

    /** O player que esta tocando; se nenhum, o primeiro da lista (o mais recente). */
    private fun escolher() {
        val c = controles.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controles.firstOrNull { it.metadata != null }
        atual = c
        val meta = c?.metadata
        val titulo = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
        if (c == null || titulo == null) {
            _musica.value = null
            return
        }
        prefs.edit { putString(CHAVE_ULTIMO_APP, c.packageName) }
        _musica.value = MusicaTocando(
            titulo = titulo,
            artista = (meta.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))
                ?.takeIf { it.isNotBlank() },
            capa = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART),
            tocando = c.playbackState?.state == PlaybackState.STATE_PLAYING,
        )
    }

    companion object {
        const val TELA = "tela"
        const val RELOGIO = "relogio"
        private const val TAG = "ControleMusica"
        private const val ARQUIVO = "musica"
        private const val CHAVE_LIGADO = "mini_player"
        private const val CHAVE_ULTIMO_APP = "ultimo_app"
    }
}
