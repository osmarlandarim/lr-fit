package app.lrfit.android.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Estrutura comum das telas de conta: titulo, subtitulo e formulario com rolagem. */
@Composable
internal fun LayoutAuth(
    titulo: String,
    subtitulo: String?,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    Scaffold { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("LR-FIT", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(titulo, style = MaterialTheme.typography.headlineMedium)
                if (subtitulo != null) {
                    Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                conteudo()
            }
        }
    }
}

@Composable
internal fun CampoTexto(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    erro: String?,
    tipoTeclado: KeyboardType,
    acaoTeclado: ImeAction,
    tipoConteudo: ContentType,
    habilitado: Boolean,
    aoConfirmar: () -> Unit = {},
) {
    OutlinedTextField(
        value = valor,
        onValueChange = aoMudar,
        label = { Text(rotulo) },
        isError = erro != null,
        supportingText = erro?.let { { Text(it) } },
        singleLine = true,
        enabled = habilitado,
        keyboardOptions = KeyboardOptions(keyboardType = tipoTeclado, imeAction = acaoTeclado),
        keyboardActions = KeyboardActions(onDone = { aoConfirmar() }),
        modifier = Modifier.fillMaxWidth().semantics { contentType = tipoConteudo },
    )
}

@Composable
internal fun CampoSenha(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    erro: String?,
    acaoTeclado: ImeAction,
    tipoConteudo: ContentType,
    habilitado: Boolean,
    ajuda: String? = null,
    aoConfirmar: () -> Unit = {},
) {
    var visivel by rememberSaveable { mutableStateOf(false) }
    // O campo seguro trabalha com TextFieldState; sincroniza nos dois sentidos com o ViewModel.
    val estado = rememberTextFieldState(valor)
    LaunchedEffect(valor) {
        if (estado.text.toString() != valor) estado.setTextAndPlaceCursorAtEnd(valor)
    }
    val valorAtual by rememberUpdatedState(valor)
    val aoMudarAtual by rememberUpdatedState(aoMudar)
    LaunchedEffect(estado) {
        snapshotFlow { estado.text.toString() }.collect { if (it != valorAtual) aoMudarAtual(it) }
    }
    OutlinedSecureTextField(
        state = estado,
        label = { Text(rotulo) },
        isError = erro != null,
        supportingText = (erro ?: ajuda)?.let { { Text(it) } },
        enabled = habilitado,
        textObfuscationMode = if (visivel) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            TextButton(onClick = { visivel = !visivel }) { Text(if (visivel) "Ocultar" else "Mostrar") }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = acaoTeclado),
        onKeyboardAction = { aoConfirmar() },
        modifier = Modifier.fillMaxWidth().semantics { contentType = tipoConteudo },
    )
}

@Composable
internal fun BotaoPrincipal(texto: String, carregando: Boolean, aoClicar: () -> Unit) {
    Button(
        onClick = aoClicar,
        enabled = !carregando,
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) {
        if (carregando) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Text(texto)
        }
    }
}

/** Caixa de mensagem: erro (vermelha) ou aviso de sucesso. */
@Composable
internal fun Mensagem(texto: String, erro: Boolean) {
    val cores = if (erro) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
    Card(colors = cores, modifier = Modifier.fillMaxWidth()) {
        Text(texto, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
