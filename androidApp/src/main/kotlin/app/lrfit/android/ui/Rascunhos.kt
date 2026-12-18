package app.lrfit.android.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.lrfit.android.ui.auth.Mensagem
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Rascunhos de formularios (perfil, ficha, exercicio): o que esta sendo editado fica no aparelho
 * (privado do app) enquanto a tela esta aberta. Ao sair da tela normalmente (salvar, descartar,
 * voltar) o rascunho e apagado; se o Android fechar o app no meio, a tela nao chega a sair e o
 * rascunho fica para a proxima vez que a tela abrir.
 */
object Rascunhos {
    private const val USUARIO = "_usuario"

    val json = Json { ignoreUnknownKeys = true }

    private fun prefs(c: Context) = c.getSharedPreferences("rascunhos", Context.MODE_PRIVATE)

    fun ler(c: Context, chave: String): String? = prefs(c).getString(chave, null)

    fun salvar(c: Context, chave: String, valor: String) = prefs(c).edit().putString(chave, valor).apply()

    fun apagar(c: Context, chave: String) = prefs(c).edit().remove(chave).apply()

    /** Outra conta entrou: os rascunhos (dados pessoais e de saude) da anterior nao ficam. */
    fun trocarUsuario(c: Context, usuarioId: String) {
        val p = prefs(c)
        if (p.getString(USUARIO, null) == usuarioId) return
        p.edit().clear().putString(USUARIO, usuarioId).apply()
        app.lrfit.android.ui.perfil.RascunhoMedida.apagarTudo(c)
    }

    fun apagarTudo(c: Context) = prefs(c).edit().clear().apply()

    private val serializadorMapa = MapSerializer(String.serializer(), String.serializer())

    fun mapa(m: Map<String, String>): String = json.encodeToString(serializadorMapa, m)

    fun lerMapa(s: String): Map<String, String>? = runCatching { json.decodeFromString(serializadorMapa, s) }.getOrNull()
}

/** Guarda [valor] em [chave] a cada mudanca (nulo = sem mudanca, apaga) e apaga ao sair da tela. */
@Composable
fun GuardarRascunho(chave: String, valor: String?) {
    val contexto = LocalContext.current
    LaunchedEffect(chave, valor) {
        if (valor == null) Rascunhos.apagar(contexto, chave) else Rascunhos.salvar(contexto, chave, valor)
    }
    DisposableEffect(chave) { onDispose { Rascunhos.apagar(contexto, chave) } }
}

/** Aviso de rascunho recuperado, com a opcao de voltar ao que estava salvo. */
@Composable
fun AvisoRascunho(textoDescartar: String, aoDescartar: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Mensagem("Recuperamos o que você estava preenchendo.", erro = false)
        TextButton(onClick = aoDescartar, modifier = Modifier.align(Alignment.End)) { Text(textoDescartar) }
    }
}
