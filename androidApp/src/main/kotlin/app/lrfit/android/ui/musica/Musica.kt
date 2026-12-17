package app.lrfit.android.ui.musica

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import app.lrfit.android.R
import app.lrfit.android.musica.ControleMusica
import app.lrfit.android.musica.MusicaTocando

@Composable
private fun controleMusica(): ControleMusica = (LocalContext.current.applicationContext as LrFitApp).musica

/** Acesso as notificacoes, conferido de novo cada vez que a tela volta (a usuaria pode ter ido liberar). */
@Composable
private fun acessoLiberado(controle: ControleMusica): Boolean {
    var acesso by remember { mutableStateOf(controle.temAcesso()) }
    LifecycleResumeEffect(controle) {
        acesso = controle.temAcesso()
        onPauseOrDispose { }
    }
    return acesso
}

/** RF17 — Atalho na barra do treino: abre o app de musica (o que esta tocando ou o ultimo usado). */
@Composable
fun BotaoAppMusica() {
    val controle = controleMusica()
    val contexto = LocalContext.current
    IconButton(onClick = {
        if (!controle.abrirApp(contexto)) {
            Toast.makeText(contexto, "Nenhum app de música encontrado. Abra-o pelo celular.", Toast.LENGTH_LONG).show()
        }
    }) {
        Icon(painterResource(R.drawable.ic_musica), contentDescription = "Abrir o app de música")
    }
}

/**
 * RF17 — Mini player no rodape da tela do treino (so se ligado no Perfil). [rodape] = e a ultima
 * coisa da tela (sem a barra do descanso embaixo), entao fica acima da navegacao do Android.
 */
@Composable
fun MiniPlayer(rodape: Boolean) {
    val controle = controleMusica()
    val ligado by controle.ligado.collectAsStateWithLifecycle()
    if (!ligado) return
    val acesso = acessoLiberado(controle)
    val musica by controle.musica.collectAsStateWithLifecycle()
    var explicar by remember { mutableStateOf(false) }
    val contexto = LocalContext.current

    // So acompanha o player com a tela do treino aberta.
    LifecycleResumeEffect(acesso) {
        controle.observar()
        onPauseOrDispose { controle.parar() }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        val base = Modifier.fillMaxWidth().then(if (rodape) Modifier.navigationBarsPadding() else Modifier)
        val m = musica
        when {
            !acesso -> LinhaAviso("Libere o acesso para controlar a música daqui.", "Liberar", base) { explicar = true }
            m == null -> LinhaAviso("Nenhuma música tocando.", "Abrir app", base) {
                if (!controle.abrirApp(contexto)) {
                    Toast.makeText(contexto, "Nenhum app de música encontrado. Abra-o pelo celular.", Toast.LENGTH_LONG).show()
                }
            }
            else -> Player(m, controle, base)
        }
    }
    if (explicar) {
        DialogoAcesso(
            aoLiberar = {
                explicar = false
                abrirLiberacao(contexto, controle)
            },
            aoCancelar = { explicar = false },
        )
    }
}

@Composable
private fun Player(m: MusicaTocando, controle: ControleMusica, modifier: Modifier) {
    val contexto = LocalContext.current
    Row(modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // Tocar na capa ou no nome abre o player.
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { controle.abrirApp(contexto) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                val capa = m.capa
                if (capa != null) {
                    Image(capa.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp))
                } else {
                    Icon(painterResource(R.drawable.ic_musica), contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(m.titulo, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                m.artista?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        IconButton(onClick = controle::anterior) { Icon(painterResource(R.drawable.ic_faixa_anterior), contentDescription = "Música anterior") }
        IconButton(onClick = controle::tocarOuPausar) {
            Icon(
                painterResource(if (m.tocando) R.drawable.ic_pausar else R.drawable.ic_tocar),
                contentDescription = if (m.tocando) "Pausar" else "Tocar",
            )
        }
        IconButton(onClick = controle::proxima) { Icon(painterResource(R.drawable.ic_faixa_proxima), contentDescription = "Próxima música") }
    }
}

@Composable
private fun LinhaAviso(texto: String, acao: String, modifier: Modifier, aoTocar: () -> Unit) {
    Row(modifier.padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_musica), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(
            texto,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        TextButton(onClick = aoTocar) { Text(acao) }
    }
}

/** RF17 — Opcao do Perfil: liga o mini player e, se faltar, leva a liberar o acesso. */
@Composable
fun OpcaoMiniPlayer() {
    val controle = controleMusica()
    val ligado by controle.ligado.collectAsStateWithLifecycle()
    val acesso = acessoLiberado(controle)
    var explicar by remember { mutableStateOf(false) }
    val contexto = LocalContext.current
    val alternar = { novo: Boolean ->
        controle.ligar(novo)
        if (novo && !controle.temAcesso()) explicar = true
    }
    ListItem(
        headlineContent = { Text("Controle de música no treino") },
        supportingContent = {
            Text(
                when {
                    !ligado -> "Tocar, pausar e pular a música sem sair da tela do treino"
                    !acesso -> "Falta liberar o acesso às notificações. Toque para liberar."
                    else -> "Ligado: aparece no rodapé da tela do treino"
                },
                color = if (ligado && !acesso) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Switch(checked = ligado, onCheckedChange = alternar) },
        modifier = Modifier.clickable { if (ligado && !acesso) explicar = true else alternar(!ligado) },
    )
    if (explicar) {
        DialogoAcesso(
            aoLiberar = {
                explicar = false
                abrirLiberacao(contexto, controle)
            },
            aoCancelar = { explicar = false },
        )
    }
}

/** Explica antes, porque o Android mostra um aviso forte ao liberar o acesso as notificacoes. */
@Composable
private fun DialogoAcesso(aoLiberar: () -> Unit, aoCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoCancelar,
        icon = { Icon(painterResource(R.drawable.ic_musica), contentDescription = null) },
        title = { Text("Controlar a música") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Para mostrar a música que está tocando no Spotify, YouTube Music ou outro app, e tocar, " +
                        "pausar e pular sem sair do treino, o Android exige que o LR-FIT tenha acesso às notificações.",
                )
                Text(
                    "O LR-FIT usa esse acesso só para o player de música: não lê, não guarda e não envia " +
                        "suas notificações. O Android vai mostrar um aviso; na tela seguinte, ative o LR-FIT.",
                )
                Text(
                    "Se a opção estiver bloqueada, abra Configurações › Aplicativos › LR-FIT, toque nos três pontos " +
                        "e em \"Permitir configurações restritas\", e tente de novo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = aoLiberar) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = aoCancelar) { Text("Agora não") } },
    )
}

private fun abrirLiberacao(contexto: android.content.Context, controle: ControleMusica) {
    try {
        contexto.startActivity(controle.intentLiberarAcesso())
    } catch (_: android.content.ActivityNotFoundException) {
        contexto.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}
