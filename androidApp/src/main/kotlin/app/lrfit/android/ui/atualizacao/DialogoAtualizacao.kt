package app.lrfit.android.ui.atualizacao

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.atualizacao.Atualizador
import app.lrfit.android.atualizacao.Atualizador.Estado
import kotlinx.coroutines.launch
import java.util.Locale

/** Aviso de versao nova para os testadores. Some sozinho quando nao ha nada. */
@Composable
fun DialogoAtualizacao(atualizador: Atualizador) {
    val estado by atualizador.estado.collectAsStateWithLifecycle()
    val emTreino by atualizador.emTreino.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()

    // Volta da tela "Instalar apps desconhecidos": se liberou, segue a instalacao.
    // (Em alguns aparelhos o Android reinicia o app ao mudar essa opcao; ai o aviso aparece de novo
    // na abertura e basta tocar em Atualizar.)
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val atual = atualizador.estado.value
        if (atual is Estado.PrecisaPermissao && atualizador.podeInstalar()) {
            escopo.launch { atualizador.baixarEInstalar(atual.versao) }
        }
    }

    val versao = when (val e = estado) {
        Estado.Nada -> return
        is Estado.Disponivel -> e.versao
        is Estado.Baixando -> e.versao
        is Estado.PrecisaPermissao -> e.versao
        is Estado.Instalando -> e.versao
        is Estado.Falhou -> e.versao
    }
    // Aviso novo espera o treino acabar e aparece sozinho depois.
    if (emTreino && estado is Estado.Disponivel) return
    val ocupado = estado is Estado.Baixando || estado is Estado.Instalando
    val podeAdiar = !versao.obrigatoria && !ocupado

    AlertDialog(
        onDismissRequest = { if (podeAdiar) atualizador.adiar() },
        properties = DialogProperties(dismissOnBackPress = podeAdiar, dismissOnClickOutside = podeAdiar),
        title = { Text(if (versao.obrigatoria) "Atualização necessária" else "Nova versão ${versao.nome}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val e = estado) {
                    is Estado.Baixando -> {
                        Text("Baixando ${megas(versao.tamanho)}…")
                        LinearProgressIndicator(progress = { e.progresso }, modifier = Modifier.fillMaxWidth())
                    }
                    is Estado.Instalando -> Text("Abrindo o instalador do Android…")
                    is Estado.PrecisaPermissao -> Text(
                        "Para atualizar por aqui, o Android pede que você permita que o LR-FIT instale apps. " +
                            "É só uma vez: ative a opção na próxima tela e volte."
                    )
                    is Estado.Falhou -> Text(e.mensagem)
                    else -> {
                        if (versao.obrigatoria) Text("Esta versão do app parou de funcionar com o servidor.")
                        versao.notas?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        Text("Tamanho: ${megas(versao.tamanho)}")
                    }
                }
            }
        },
        confirmButton = {
            when (estado) {
                is Estado.PrecisaPermissao -> TextButton(onClick = { permissao.launch(atualizador.intentPermissao()) }) {
                    Text("Permitir")
                }
                is Estado.Disponivel, is Estado.Falhou -> TextButton(onClick = { escopo.launch { atualizador.baixarEInstalar(versao) } }) {
                    Text(if (estado is Estado.Falhou) "Tentar de novo" else "Atualizar")
                }
                else -> {}
            }
        },
        dismissButton = if (podeAdiar) {
            { TextButton(onClick = { atualizador.adiar() }) { Text("Depois") } }
        } else null,
    )
}

private fun megas(bytes: Long): String = String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB", bytes / 1_048_576.0)
