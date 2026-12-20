package app.lrfit.android.ui.sessao

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.lrfit.android.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Recorde batido agora, para a comemoracao. [id] distingue dois recordes seguidos. */
data class Celebracao(val id: String, val exercicio: String, val marca: String)

/**
 * Comemoracao de recorde pessoal ao vivo: o trofeu cresce com um pulo e balanca, o celular vibra
 * e, depois de uns segundos, tudo some sozinho. Tocar fecha antes. Nao bloqueia o resto da tela.
 */
@Composable
fun CelebracaoRecorde(c: Celebracao, aoFim: () -> Unit) {
    val escala = remember(c.id) { Animatable(0.3f) }
    val giro = remember(c.id) { Animatable(0f) }
    val alfa = remember(c.id) { Animatable(0f) }
    val vibracao = LocalHapticFeedback.current
    LaunchedEffect(c.id) {
        vibracao.performHapticFeedback(HapticFeedbackType.LongPress)
        launch { alfa.animateTo(1f, tween(150)) }
        launch { escala.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
        launch {
            repeat(2) {
                giro.animateTo(-14f, tween(110))
                giro.animateTo(14f, tween(160))
            }
            giro.animateTo(0f, tween(110))
        }
        delay(DURACAO_MS)
        alfa.animateTo(0f, tween(250))
        aoFim()
    }
    Popup(alignment = Alignment.Center, onDismissRequest = aoFim, properties = PopupProperties(focusable = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 12.dp,
            modifier = Modifier
                .graphicsLayer { scaleX = escala.value; scaleY = escala.value; alpha = alfa.value }
                .clickable(onClick = aoFim)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Column(Modifier.padding(horizontal = 32.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painterResource(R.drawable.ic_trofeu),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(72.dp).graphicsLayer { rotationZ = giro.value },
                )
                Text(
                    "Novo recorde pessoal!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(c.exercicio, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                Text(c.marca, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

private const val DURACAO_MS = 2_800L
