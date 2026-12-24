package app.lrfit.android.ui.perfil

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import app.lrfit.android.importacao.ImportadorAtividades
import kotlinx.coroutines.launch

/**
 * Perfil › Atividades de fora: pasta vigiada com arquivos .FIT (iGPSPORT, relogio GPS...) e
 * importacao de um arquivo avulso.
 */
@Composable
fun ItensAtividadesFit() {
    val contexto = LocalContext.current
    val importador = (contexto.applicationContext as LrFitApp).importadorAtividades
    val pasta by importador.pasta.collectAsStateWithLifecycle()
    val diario by importador.diario.collectAsStateWithLifecycle()
    val verificando by importador.verificando.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()

    val escolherPasta = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) escopo.launch {
            try {
                importador.escolherPasta(uri)
            } catch (e: SecurityException) {
                Toast.makeText(contexto, "Não foi possível usar essa pasta. Escolha outra.", Toast.LENGTH_LONG).show()
            }
        }
    }
    // O Android nao conhece o tipo do .FIT: o seletor mostra todos e o app confere o arquivo.
    val escolherArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) escopo.launch { importador.importarArquivo(uri) }
    }

    Column {
        ListItem(
            headlineContent = { Text("Pasta de atividades (.FIT)") },
            supportingContent = {
                Text(
                    pasta?.let { "Vigiando ${importador.nomePasta(it)}. Arquivos novos entram sozinhos ao abrir o app." }
                        ?: "Escolha a pasta onde ficam os arquivos .FIT do ciclocomputador ou do relógio (pedal, corrida...).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            modifier = Modifier.clickable { escolherPasta.launch(null) },
        )
        if (pasta != null) {
            ListItem(
                headlineContent = { Text("Verificar uma vez por dia") },
                supportingContent = {
                    Text(
                        if (diario) "Também procura com o app fechado e avisa por notificação"
                        else "Desligado: só procura ao abrir o app",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingContent = { Switch(checked = diario, onCheckedChange = null) },
                modifier = Modifier.clickable { importador.diario(!diario) },
            )
        }
        FlowRow(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (pasta != null) {
                OutlinedButton(
                    onClick = { escopo.launch { importador.verificarPasta(manual = true) } },
                    enabled = !verificando,
                ) { Text(if (verificando) "Verificando…" else "Verificar agora") }
                TextButton(onClick = importador::esquecerPasta) { Text("Parar de vigiar") }
            }
            TextButton(onClick = { escolherArquivo.launch(arrayOf("*/*")) }) { Text("Importar um arquivo") }
        }
        Text(
            "Só o resumo (tempo, distância e frequência cardíaca) vai para o LR-FIT. A rota fica no arquivo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/** Resultado da importacao (de qualquer tela); com atividade nova, recarrega o historico. */
@Composable
fun AvisoAtividades(importador: ImportadorAtividades, aoImportar: () -> Unit) {
    val aviso by importador.aviso.collectAsStateWithLifecycle()
    LaunchedEffect(aviso) { if (aviso?.importou == true) aoImportar() }
    val a = aviso ?: return
    AlertDialog(
        onDismissRequest = importador::consumirAviso,
        title = { Text(a.titulo) },
        text = { Text(a.texto) },
        confirmButton = { TextButton(onClick = importador::consumirAviso) { Text("OK") } },
    )
}
