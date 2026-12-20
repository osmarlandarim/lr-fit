package app.lrfit.android.atualizacao

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.lrfit.android.BuildConfig
import app.lrfit.shared.atualizacao.VersaoApp
import app.lrfit.shared.atualizacao.VersaoAppRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Atualizacao dos testadores fora da loja:
 * 1. [verificar] pergunta ao Supabase se ha versionCode maior que o instalado;
 * 2. [baixarEInstalar] baixa o APK do bucket "apk" do proprio Supabase do app, confere o SHA-256
 *    e entrega ao instalador do Android (PackageInstaller).
 *
 * O Android so aceita a atualizacao se o APK novo tiver o mesmo applicationId e a mesma
 * assinatura do instalado: um APK trocado no servidor nao instala.
 */
class Atualizador(
    private val contexto: Context,
    private val repositorio: VersaoAppRepositorio,
) {

    sealed interface Estado {
        data object Nada : Estado
        data class Disponivel(val versao: VersaoApp) : Estado
        data class Baixando(val versao: VersaoApp, val progresso: Float) : Estado
        /** Precisa liberar "Instalar apps desconhecidos" para o LR-FIT (uma vez so). */
        data class PrecisaPermissao(val versao: VersaoApp) : Estado
        data class Instalando(val versao: VersaoApp) : Estado
        data class Falhou(val versao: VersaoApp, val mensagem: String) : Estado
    }

    private val _estado = MutableStateFlow<Estado>(Estado.Nada)
    val estado: StateFlow<Estado> = _estado.asStateFlow()

    /**
     * "Depois" vale ate o app ficar mais de [FORA_PARA_LEMBRAR] fora da tela (fechar e abrir de novo).
     * Nao depende do processo morrer: no Samsung ele costuma continuar vivo depois de fechar o app.
     * Versao obrigatoria nao pode ser adiada.
     */
    private var adiadaAte: Int = 0
    private var saiuEm = 0L
    private var ultimaVerificacao = 0L
    /** Ultima versao nova encontrada: volta a aparecer sem consultar o servidor de novo. */
    private var encontrada: VersaoApp? = null

    /** Com treino em andamento o aviso espera: atualizar reinicia o app no meio do treino. */
    private val _emTreino = MutableStateFlow(false)
    val emTreino: StateFlow<Boolean> = _emTreino.asStateFlow()

    fun treinoEmAndamento(sim: Boolean) {
        _emTreino.value = sim
    }

    /** O app saiu da tela (MainActivity.onStop). */
    fun appSaiu() {
        saiuEm = System.currentTimeMillis()
    }

    private val pasta get() = File(contexto.cacheDir, "atualizacao")

    /** Ao abrir o app (no maximo uma vez por hora, a nao ser que [forcar]). */
    suspend fun verificar(forcar: Boolean = false) {
        // Build de debug (".debug") e outro app: nao se atualiza por aqui.
        if (BuildConfig.DEBUG) return
        val agora = System.currentTimeMillis()
        if (saiuEm != 0L && agora - saiuEm > FORA_PARA_LEMBRAR) adiadaAte = 0
        saiuEm = 0L

        val versao = if (forcar || agora - ultimaVerificacao >= UMA_HORA) {
            ultimaVerificacao = agora
            limparArquivosAntigos()
            // Sem internet, fica com a que ja tinha encontrado.
            repositorio.maisNova(BuildConfig.VERSION_CODE).fold({ it.also { v -> encontrada = v } }, { encontrada })
        } else {
            encontrada
        } ?: return
        if (!versao.obrigatoria && versao.codigo <= adiadaAte && !forcar) return
        // Ja esta mostrando, baixando ou pedindo permissao: nao volta para o comeco.
        if (_estado.value != Estado.Nada) return
        _estado.value = Estado.Disponivel(versao)
    }

    fun adiar() {
        val atual = _estado.value
        val versao = (atual as? Estado.Disponivel)?.versao ?: (atual as? Estado.Falhou)?.versao ?: (atual as? Estado.PrecisaPermissao)?.versao
        if (versao?.obrigatoria == true) return
        adiadaAte = versao?.codigo ?: adiadaAte
        _estado.value = Estado.Nada
    }

    fun podeInstalar(): Boolean = contexto.packageManager.canRequestPackageInstalls()

    /** Tela do sistema "Instalar apps desconhecidos" ja aberta no LR-FIT. */
    fun intentPermissao(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${contexto.packageName}"))

    suspend fun baixarEInstalar(versao: VersaoApp) {
        if (!podeInstalar()) {
            _estado.value = Estado.PrecisaPermissao(versao)
            return
        }
        try {
            val apk = baixar(versao)
            _estado.value = Estado.Instalando(versao)
            instalar(apk)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _estado.value = Estado.Falhou(versao, e.message ?: "Erro ao baixar a atualizacao")
        }
    }

    /** Chamado pelo [ResultadoInstalacao] quando o Android recusa ou o usuario cancela. */
    internal fun instalacaoTerminou(sucesso: Boolean, mensagem: String?) {
        val versao = when (val atual = _estado.value) {
            is Estado.Instalando -> atual.versao
            else -> return
        }
        _estado.value = if (sucesso) Estado.Nada else Estado.Falhou(versao, mensagem ?: "Instalacao cancelada")
    }

    private suspend fun baixar(versao: VersaoApp): File = withContext(Dispatchers.IO) {
        pasta.mkdirs()
        val destino = File(pasta, "lrfit-${versao.codigo}.apk")
        // Ja baixado antes e integro: nao baixa de novo.
        if (destino.length() == versao.tamanho && sha256(destino) == versao.sha256) return@withContext destino

        val temporario = File(pasta, "${destino.name}.parcial")
        // URL sempre do Supabase deste app; do banco so vem o nome do arquivo (ja validado).
        val url = URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/storage/v1/object/public/apk/${versao.arquivo}")
        val conexao = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (conexao.responseCode != 200) throw IOException("Servidor respondeu ${conexao.responseCode}")
            val digest = MessageDigest.getInstance("SHA-256")
            var lidos = 0L
            _estado.value = Estado.Baixando(versao, 0f)
            conexao.inputStream.use { entrada ->
                temporario.outputStream().use { saida ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(buffer)
                        if (n < 0) break
                        saida.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        lidos += n
                        if (lidos > versao.tamanho) throw IOException("Arquivo maior que o esperado")
                        _estado.value = Estado.Baixando(versao, lidos.toFloat() / versao.tamanho)
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (lidos != versao.tamanho || hash != versao.sha256) {
                temporario.delete()
                throw IOException("O arquivo baixado nao confere. Tente de novo.")
            }
            if (!temporario.renameTo(destino)) throw IOException("Nao consegui salvar o arquivo")
            destino
        } finally {
            conexao.disconnect()
        }
    }

    /** Entrega o APK ao PackageInstaller; o resultado chega em [ResultadoInstalacao]. */
    private suspend fun instalar(apk: File) = withContext(Dispatchers.IO) {
        val instalador = contexto.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(contexto.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+: quando o proprio LR-FIT foi quem instalou a versao atual,
                // o sistema pode atualizar sem pedir confirmacao. Senao, pede (STATUS_PENDING_USER_ACTION).
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = instalador.createSession(params)
        instalador.openSession(id).use { sessao ->
            sessao.openWrite("lrfit.apk", 0, apk.length()).use { saida ->
                apk.inputStream().use { it.copyTo(saida) }
                sessao.fsync(saida)
            }
            val intent = Intent(contexto, ResultadoInstalacao::class.java).setAction(ResultadoInstalacao.ACAO)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pendente = PendingIntent.getBroadcast(contexto, id, intent, flags)
            sessao.commit(pendente.intentSender)
        }
    }

    private fun limparArquivosAntigos() {
        pasta.listFiles()?.forEach { arquivo ->
            val codigo = arquivo.name.removePrefix("lrfit-").substringBefore('.').toIntOrNull()
            if (codigo == null || codigo <= BuildConfig.VERSION_CODE) arquivo.delete()
        }
    }

    private fun sha256(arquivo: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        arquivo.inputStream().use { entrada ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = entrada.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val UMA_HORA = 60 * 60 * 1000L
        const val FORA_PARA_LEMBRAR = 30 * 1000L
    }
}
