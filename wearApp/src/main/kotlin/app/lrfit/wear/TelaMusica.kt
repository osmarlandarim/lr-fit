package app.lrfit.wear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.MusicaRelogio

/**
 * RF17 — Musica que toca no celular, controlada do pulso sem sair do treino: nome, artista e
 * voltar, tocar/pausar e avancar. O celular faz o controle (o mesmo do mini player).
 */
@Composable
fun TelaMusica(musica: MusicaRelogio?, aoComando: (ComandoRelogio) -> Unit) {
    ScreenScaffold {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Música", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val titulo = musica?.titulo
            if (titulo == null) {
                Text(
                    musica?.aviso ?: "Atualize o LR-FIT do celular para controlar a música daqui.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
                return@Column
            }
            Text(
                titulo,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            musica.artista?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = { aoComando(ComandoRelogio.MusicaAnterior) }, modifier = Modifier.size(44.dp)) {
                    Icon(painterResource(R.drawable.ic_faixa_anterior), contentDescription = "Música anterior")
                }
                FilledIconButton(onClick = { aoComando(ComandoRelogio.MusicaTocarPausar) }, modifier = Modifier.size(56.dp)) {
                    Icon(
                        painterResource(if (musica.tocando) R.drawable.ic_pausar else R.drawable.ic_tocar),
                        contentDescription = if (musica.tocando) "Pausar" else "Tocar",
                    )
                }
                FilledTonalIconButton(onClick = { aoComando(ComandoRelogio.MusicaProxima) }, modifier = Modifier.size(44.dp)) {
                    Icon(painterResource(R.drawable.ic_faixa_proxima), contentDescription = "Próxima música")
                }
            }
        }
    }
}
