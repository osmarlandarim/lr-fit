package app.lrfit.android.descanso

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Como avisar o fim do descanso, da serie cronometrada e as trocas do circuito. */
enum class ModoAviso(val rotulo: String, val som: Boolean, val vibra: Boolean) {
    SO_VIBRAR("Só vibrar", som = false, vibra = true),
    BIPE("Só bipe", som = true, vibra = false),
    BIPE_E_VIBRAR("Bipe e vibrar", som = true, vibra = true),
}

/**
 * [abaixarMusica]: durante o bipe a musica fica mais baixa e volta sozinha (nao pausa).
 * [contagem]: bipes curtos nos 3 ultimos segundos, alem do longo no fim.
 */
data class ConfigAvisos(
    val modo: ModoAviso = ModoAviso.BIPE_E_VIBRAR,
    val abaixarMusica: Boolean = true,
    val contagem: Boolean = true,
)

/**
 * Bipes e vibracao do treino, guardados neste aparelho. O bipe sai pelo volume de midia (o mesmo
 * da musica): toca no fone e tambem com o celular no silencioso.
 */
class Avisos(private val contexto: Context) {

    private val prefs = contexto.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(ler())
    val config: StateFlow<ConfigAvisos> = _config.asStateFlow()

    private val audio = contexto.getSystemService(AudioManager::class.java)
    private val principal = Handler(Looper.getMainLooper())
    private var tom: ToneGenerator? = null
    private var foco: AudioFocusRequest? = null
    private val devolverFoco = Runnable { liberarFoco() }

    /** Tempo da ultima serie cronometrada (sugestao da proxima). */
    var ultimoTempoSerieS: Int
        get() = prefs.getInt(CHAVE_TEMPO_SERIE, 30)
        set(valor) = prefs.edit().putInt(CHAVE_TEMPO_SERIE, valor).apply()

    fun alterar(nova: ConfigAvisos) {
        prefs.edit()
            .putString(CHAVE_MODO, nova.modo.name)
            .putBoolean(CHAVE_ABAIXAR, nova.abaixarMusica)
            .putBoolean(CHAVE_CONTAGEM, nova.contagem)
            .apply()
        _config.value = nova
    }

    /** Toque curto da contagem (3, 2, 1). */
    fun curto() {
        val c = _config.value
        if (!c.contagem) return
        if (c.modo.som) tocar(ToneGenerator.TONE_PROP_BEEP, 150)
        if (c.modo.vibra) vibrar(longArrayOf(0, 60))
    }

    /** Aviso do fim (descanso, serie cronometrada, troca de fase do circuito). */
    fun longo() {
        val c = _config.value
        if (c.modo.som) tocar(ToneGenerator.TONE_PROP_BEEP2, 600)
        if (c.modo.vibra) vibrar(PADRAO_FIM)
    }

    /** Previa na tela de preferencias. */
    fun testar() = longo()

    private fun tocar(tipo: Int, duracaoMs: Int) {
        if (_config.value.abaixarMusica) pedirFoco()
        val gerador = tom ?: runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull()?.also { tom = it }
        gerador?.startTone(tipo, duracaoMs)
        // A musica volta um pouco depois do ultimo bipe (a contagem 3, 2, 1 segura o volume baixo).
        principal.removeCallbacks(devolverFoco)
        principal.postDelayed(devolverFoco, duracaoMs + 1_200L)
    }

    private fun pedirFoco() {
        if (foco != null) return
        val pedido = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        if (audio.requestAudioFocus(pedido) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) foco = pedido
    }

    private fun liberarFoco() {
        foco?.let { audio.abandonAudioFocusRequest(it) }
        foco = null
    }

    private fun vibrar(padrao: LongArray) {
        val vibrador = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            contexto.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            contexto.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        // Como alarme: com a tela apagada, alguns celulares cortam a vibracao "de toque".
        val efeito = VibrationEffect.createWaveform(padrao, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrador.vibrate(efeito, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrador.vibrate(efeito, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun ler() = ConfigAvisos(
        modo = prefs.getString(CHAVE_MODO, null)?.let { n -> ModoAviso.entries.firstOrNull { it.name == n } } ?: ModoAviso.BIPE_E_VIBRAR,
        abaixarMusica = prefs.getBoolean(CHAVE_ABAIXAR, true),
        contagem = prefs.getBoolean(CHAVE_CONTAGEM, true),
    )

    companion object {
        const val ARQUIVO = "avisos"
        private const val CHAVE_MODO = "modo"
        private const val CHAVE_ABAIXAR = "abaixar_musica"
        private const val CHAVE_CONTAGEM = "contagem"
        private const val CHAVE_TEMPO_SERIE = "tempo_serie"
        private val PADRAO_FIM = longArrayOf(0, 300, 150, 300)
    }
}
