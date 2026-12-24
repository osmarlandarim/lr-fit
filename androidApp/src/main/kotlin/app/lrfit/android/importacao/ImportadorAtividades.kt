package app.lrfit.android.importacao

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import app.lrfit.android.LrFitApp
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.historico.Datas
import app.lrfit.shared.auth.EstadoSessao
import app.lrfit.shared.domain.ArquivoFit
import app.lrfit.shared.treino.Importacao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Atividades de fora do app (pedal, corrida...) em arquivo .FIT, de tres jeitos:
 * - arquivo compartilhado ou aberto com o LR-FIT (iGPSPORT › Compartilhar › LR-FIT);
 * - arquivo escolhido no Perfil;
 * - pasta vigiada: a pessoa escolhe a pasta uma vez e o app procura arquivos novos ao abrir e,
 *   se ligado, uma vez por dia em segundo plano.
 * So o resumo vai para o treino; o arquivo (com a rota) fica onde esta.
 */
class ImportadorAtividades(private val app: LrFitApp) {

    /** Mensagem para a tela (importou, ja existia, arquivo invalido...). */
    data class Aviso(val titulo: String, val texto: String, val importou: Boolean = false)

    private val prefs = app.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)
    private val trava = Mutex()

    private val _pasta = MutableStateFlow(prefs.getString(CHAVE_PASTA, null))
    /** Uri da pasta vigiada (arvore do seletor de pastas), ou nulo. */
    val pasta: StateFlow<String?> = _pasta.asStateFlow()

    private val _diario = MutableStateFlow(prefs.getBoolean(CHAVE_DIARIO, true))
    /** Procurar uma vez por dia em segundo plano (alem de ao abrir o app). */
    val diario: StateFlow<Boolean> = _diario.asStateFlow()

    private val _aviso = MutableStateFlow<Aviso?>(null)
    val aviso: StateFlow<Aviso?> = _aviso.asStateFlow()

    private val _verificando = MutableStateFlow(false)
    val verificando: StateFlow<Boolean> = _verificando.asStateFlow()

    private var ultimaAoAbrir = 0L

    fun avisar(titulo: String, texto: String) {
        _aviso.value = Aviso(titulo, texto)
    }

    fun consumirAviso() {
        _aviso.value = null
    }

    /** "Download/Pedais" a partir da uri da pasta. */
    fun nomePasta(uri: String?): String? = uri?.let {
        runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(it)).substringAfter(':').ifBlank { "Armazenamento interno" } }.getOrNull()
    }

    suspend fun escolherPasta(uri: Uri) {
        val cr = app.contentResolver
        cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        _pasta.value?.let { antiga -> if (antiga != uri.toString()) soltar(antiga) }
        prefs.edit().putString(CHAVE_PASTA, uri.toString()).remove(CHAVE_PROCESSADOS).apply()
        _pasta.value = uri.toString()
        ImportacaoAtividadesWorker.agendar(app, _diario.value)
        verificarPasta(manual = true)
    }

    fun esquecerPasta() {
        _pasta.value?.let(::soltar)
        prefs.edit().remove(CHAVE_PASTA).remove(CHAVE_PROCESSADOS).apply()
        _pasta.value = null
        ImportacaoAtividadesWorker.agendar(app, false)
    }

    fun diario(ligar: Boolean) {
        prefs.edit().putBoolean(CHAVE_DIARIO, ligar).apply()
        _diario.value = ligar
        ImportacaoAtividadesWorker.agendar(app, ligar && _pasta.value != null)
    }

    private fun soltar(uri: String) {
        runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    /** Arquivo compartilhado, aberto com o app ou escolhido no Perfil. */
    suspend fun importarArquivo(uri: Uri) {
        if (!logado()) {
            _aviso.value = Aviso("Arquivo não importado", "Entre na sua conta no LR-FIT e compartilhe o arquivo de novo.")
            return
        }
        _aviso.value = try {
            val bytes = ler(uri)
            avisoDe(importar(bytes), origem = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ArquivoFit.ArquivoInvalido) {
            Aviso("Arquivo não importado", e.message ?: "Este arquivo não é um .FIT.")
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem permissao para ler o arquivo", e)
            Aviso("Arquivo não importado", "O LR-FIT não recebeu permissão para ler o arquivo. Compartilhe de novo ou use Perfil › Importar um arquivo.")
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao importar arquivo", e)
            Aviso("Arquivo não importado", erro(e))
        }
    }

    /** Ao abrir o app: procura arquivos novos na pasta (no maximo a cada 5 minutos). */
    suspend fun verificarAoAbrir() {
        val agora = System.currentTimeMillis()
        if (_pasta.value == null || agora - ultimaAoAbrir < 5 * 60_000L) return
        if (!logado()) return
        ultimaAoAbrir = agora
        verificarPasta(manual = false)
    }

    /**
     * Le os .FIT novos da pasta. [manual]: sempre mostra o resultado; senao, so se importou algo.
     * Devolve as atividades novas (para a notificacao do segundo plano).
     */
    suspend fun verificarPasta(manual: Boolean): List<Importacao.Nova> = trava.withLock {
        val arvore = _pasta.value?.let(Uri::parse) ?: return emptyList()
        _verificando.value = true
        try {
            val arquivos = withContext(Dispatchers.IO) { listar(arvore) }
            val processados = prefs.getStringSet(CHAVE_PROCESSADOS, emptySet()).orEmpty()
            val novos = arquivos.filter { it.chave !in processados }
            val feitos = mutableSetOf<String>()
            val resultados = mutableListOf<Importacao>()
            var invalidos = 0
            var falhou: Exception? = null
            for (a in novos) {
                try {
                    resultados += importar(ler(a.uri))
                    feitos += a.chave
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ArquivoFit.ArquivoInvalido) {
                    invalidos++
                    feitos += a.chave // nao adianta tentar de novo o mesmo arquivo
                } catch (e: Exception) {
                    Log.w(TAG, "Falha ao importar ${a.nome}", e)
                    falhou = e // sem internet, por exemplo: tenta de novo na proxima
                }
            }
            // Guarda so os arquivos que ainda estao na pasta.
            val atuais = arquivos.map { it.chave }.toSet()
            prefs.edit().putStringSet(CHAVE_PROCESSADOS, (processados + feitos).intersect(atuais)).apply()

            val novas = resultados.filterIsInstance<Importacao.Nova>()
            if (manual || novas.isNotEmpty()) {
                _aviso.value = when {
                    resultados.isNotEmpty() -> avisoDe(resultados, origem = nomePasta(_pasta.value), invalidos = invalidos)
                    falhou != null -> Aviso("Pasta não verificada", erro(falhou))
                    invalidos > 0 -> Aviso("Nenhuma atividade nova", "$invalidos arquivo(s) .FIT da pasta não puderam ser lidos.")
                    else -> Aviso("Nenhuma atividade nova", "Não há arquivos .FIT novos em ${nomePasta(_pasta.value)}.")
                }
            }
            novas
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            if (manual) _aviso.value = Aviso("Pasta não encontrada", "Escolha a pasta de atividades de novo no Perfil.")
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao verificar a pasta", e)
            if (manual) _aviso.value = Aviso("Pasta não verificada", erro(e))
            emptyList()
        } finally {
            _verificando.value = false
        }
    }

    /** Espera o login carregar (no segundo plano o app acabou de abrir). */
    suspend fun logado(): Boolean =
        withTimeoutOrNull(15_000) { app.authRepositorio.estado.first { it !is EstadoSessao.Carregando } } is EstadoSessao.Logado

    private suspend fun importar(bytes: ByteArray): List<Importacao> {
        val resumos = withContext(Dispatchers.Default) { ArquivoFit.ler(bytes) }
        return app.treinoRepositorio.importarAtividades(resumos)
    }

    private suspend fun ler(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val cr = app.contentResolver
        val tamanho = cr.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
        if (tamanho != null && tamanho > TAMANHO_MAXIMO) throw ArquivoFit.ArquivoInvalido("O arquivo é grande demais para uma atividade.")
        val entrada = cr.openInputStream(uri) ?: throw ArquivoFit.ArquivoInvalido("Não foi possível abrir o arquivo.")
        entrada.use { e ->
            val bytes = e.readNBytesCompat(TAMANHO_MAXIMO + 1)
            if (bytes.size > TAMANHO_MAXIMO) throw ArquivoFit.ArquivoInvalido("O arquivo é grande demais para uma atividade.")
            bytes
        }
    }

    private data class ArquivoPasta(val uri: Uri, val nome: String, val chave: String)

    /** Arquivos .FIT da pasta (sem subpastas). */
    private fun listar(arvore: Uri): List<ArquivoPasta> {
        val raiz = DocumentsContract.getTreeDocumentId(arvore)
        val filhos = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, raiz)
        val colunas = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val lista = mutableListOf<ArquivoPasta>()
        app.contentResolver.query(filhos, colunas, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val nome = c.getString(1) ?: continue
                if (!nome.endsWith(".fit", ignoreCase = true)) continue
                val modificado = if (c.isNull(2)) 0L else c.getLong(2)
                val tamanho = if (c.isNull(3)) 0L else c.getLong(3)
                lista += ArquivoPasta(DocumentsContract.buildDocumentUriUsingTree(arvore, id), nome, "$id|$modificado|$tamanho")
            }
        }
        return lista
    }

    private fun avisoDe(resultados: List<Importacao>, origem: String?, invalidos: Int = 0): Aviso {
        val novas = resultados.filterIsInstance<Importacao.Nova>()
        val repetidas = resultados.filterIsInstance<Importacao.JaExistia>()
        val recusadas = resultados.filterIsInstance<Importacao.Recusada>()
        val titulo = when {
            novas.size == 1 -> "${novas.single().nome} importado"
            novas.size > 1 -> "${novas.size} atividades importadas"
            repetidas.isNotEmpty() -> "Atividade já estava no app"
            else -> "Atividade não importada"
        }
        val linhas = buildList {
            novas.forEach { add(linha(it.sessao, it.nome)) }
            if (repetidas.isNotEmpty()) {
                if (novas.isEmpty() && repetidas.size == 1) add(linha(repetidas.single().sessao, repetidas.single().nome))
                else add("${repetidas.size} já estava(m) no histórico.")
            }
            recusadas.forEach { add(it.motivo) }
            if (invalidos > 0) add("$invalidos arquivo(s) não puderam ser lidos.")
            if (novas.isNotEmpty()) add(if (origem != null) "Da pasta $origem. Está no Histórico." else "Está no Histórico.")
        }
        return Aviso(titulo, linhas.joinToString("\n"), importou = novas.isNotEmpty())
    }

    private fun linha(s: app.lrfit.shared.domain.Sessao, nome: String): String {
        val serie = s.series.firstOrNull()
        return listOfNotNull(
            nome,
            Datas.formatar(s.inicioMillis, "EEE, dd/MM HH:mm"),
            serie?.duracaoS?.let { Formatos.duracao(it * 1000L) },
            serie?.distanciaKm?.let { "${Formatos.numero(it)} km" },
        ).joinToString(" · ")
    }

    private fun erro(e: Exception): String =
        if (e.message?.contains("logado") == true) "Entre na sua conta no LR-FIT e tente de novo."
        else "Sem conexão ou erro ao gravar. Tente de novo em instantes."

    companion object {
        private const val TAG = "LrFitAtividades"
        const val ARQUIVO = "atividades_fit"
        private const val CHAVE_PASTA = "pasta"
        private const val CHAVE_DIARIO = "diario"
        private const val CHAVE_PROCESSADOS = "processados"
        private const val TAMANHO_MAXIMO = 50 * 1024 * 1024

        /** Tipos com que os apps costumam mandar um .FIT. */
        val TIPOS = setOf("application/vnd.ant.fit", "application/fit", "application/x-fit", "application/octet-stream")

        /** Arquivo .FIT que veio no intent (Compartilhar ou Abrir com), ou nulo. */
        fun uriDoIntent(contexto: Context, intent: Intent?): Uri? {
            if (intent == null) return null
            val uri = when (intent.action) {
                Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
                Intent.ACTION_VIEW -> intent.data?.takeIf { it.scheme == "content" || it.scheme == "file" }
                else -> null
            } ?: return null
            if (intent.type == "application/pdf") return null
            // Compartilhar: qualquer arquivo vem para ca e e conferido na leitura (nao sendo .FIT, avisa).
            if (intent.action == Intent.ACTION_SEND) return uri
            val nome = runCatching {
                contexto.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment
            return uri.takeIf { nome?.endsWith(".fit", ignoreCase = true) == true || intent.type in TIPOS }
        }
    }
}

/** InputStream.readNBytes so existe no Android 13+. */
private fun java.io.InputStream.readNBytesCompat(limite: Int): ByteArray {
    val saida = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (saida.size() < limite) {
        val n = read(buffer, 0, minOf(buffer.size, limite - saida.size()))
        if (n < 0) break
        saida.write(buffer, 0, n)
    }
    return saida.toByteArray()
}
