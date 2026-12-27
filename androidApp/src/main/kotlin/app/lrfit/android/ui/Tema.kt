package app.lrfit.android.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import app.lrfit.android.ui.perfil.ModoTema

/**
 * Tons de uma cor de destaque, nos dois temas. No escuro, a cor viva sobre grafite; no claro,
 * uma versao mais fechada (a viva nao se le sobre fundo claro). [serie] e [mapa] sao a cor dos
 * graficos e a rampa do mapa do corpo (do menos ao mais trabalhado).
 */
class Tons(
    val primaria: Color,
    val sobrePrimaria: Color,
    val container: Color,
    val sobreContainer: Color,
    val indicador: Color,
    val sobreIndicador: Color,
    val serie: Color,
    val mapa: List<Color>,
)

/** Cor de destaque do app (Perfil > Aparencia). O fundo e os cartoes sao os mesmos em todas. */
enum class Destaque(val rotulo: String, val escuro: Tons?, val claro: Tons?) {
    VERDE(
        "Verde",
        escuro = Tons(
            Color(0xFFBEFF2E), Color(0xFF0E1A00), Color(0xFF2F4708), Color(0xFFDDFF9C), Color(0xFF2E3B14), Color(0xFFD9FF8A),
            Color(0xFFB8F21E), listOf(Color(0xFFE6FFAD), Color(0xFFC6F552), Color(0xFF93D40F), Color(0xFF5E9A00)),
        ),
        claro = Tons(
            Color(0xFF3B7A0C), Color.White, Color(0xFFC4EF95), Color(0xFF0D2000), Color(0xFFD9E7C8), Color(0xFF141E0C),
            Color(0xFF3F8A10), listOf(Color(0xFFB2E07F), Color(0xFF7CC13F), Color(0xFF4E9420), Color(0xFF2A5E0C)),
        ),
    ),
    AZUL(
        "Azul",
        escuro = Tons(
            Color(0xFF5AB0FF), Color(0xFF001A33), Color(0xFF0B3A66), Color(0xFFCFE6FF), Color(0xFF12304F), Color(0xFFBFE0FF),
            Color(0xFF338CED), listOf(Color(0xFFA9D0F8), Color(0xFF5FA6F0), Color(0xFF2B7FE0), Color(0xFF1453B0)),
        ),
        claro = Tons(
            Color(0xFF1565C0), Color.White, Color(0xFFD3E4FF), Color(0xFF001C3A), Color(0xFFDCE6F5), Color(0xFF0E1D33),
            Color(0xFF257DE0), listOf(Color(0xFF84B9F3), Color(0xFF338CED), Color(0xFF1B64BE), Color(0xFF0E3D7E)),
        ),
    ),
    LARANJA(
        "Laranja",
        escuro = Tons(
            Color(0xFFFF9500), Color(0xFF241000), Color(0xFF5E3000), Color(0xFFFFD9A8), Color(0xFF4D2D05), Color(0xFFFFC680),
            Color(0xFFFF9500), listOf(Color(0xFFFFE2B8), Color(0xFFFFBE5C), Color(0xFFFF9500), Color(0xFFC46A00)),
        ),
        claro = Tons(
            Color(0xFFC25400), Color.White, Color(0xFFFFDDB8), Color(0xFF331500), Color(0xFFF7E3D0), Color(0xFF2E1605),
            Color(0xFFE67300), listOf(Color(0xFFFFCB8F), Color(0xFFFFA23D), Color(0xFFE67300), Color(0xFF9A4600)),
        ),
    ),
    ROSA(
        "Rosa",
        escuro = Tons(
            Color(0xFFFF6EB4), Color(0xFF3A0021), Color(0xFF6B1544), Color(0xFFFFD8E8), Color(0xFF4C1F35), Color(0xFFFFC9E0),
            Color(0xFFF062A8), listOf(Color(0xFFFFD6E8), Color(0xFFFF9CC8), Color(0xFFEE5FA3), Color(0xFFB02B6C)),
        ),
        claro = Tons(
            Color(0xFFB8306F), Color.White, Color(0xFFFFD9E6), Color(0xFF3D0021), Color(0xFFF6E0E8), Color(0xFF33121F),
            Color(0xFFC93B7D), listOf(Color(0xFFF9B9D3), Color(0xFFEE7FAF), Color(0xFFCE4386), Color(0xFF8A1E52)),
        ),
    ),
    ROXO(
        "Roxo",
        escuro = Tons(
            Color(0xFFB08CFF), Color(0xFF21005A), Color(0xFF46289A), Color(0xFFE9DDFF), Color(0xFF33224F), Color(0xFFE1D4FF),
            Color(0xFF9F7DFA), listOf(Color(0xFFE4DAFF), Color(0xFFC2AEFF), Color(0xFF9A7BF5), Color(0xFF6A47D1)),
        ),
        claro = Tons(
            Color(0xFF6A3FD4), Color.White, Color(0xFFE7DEFF), Color(0xFF21005E), Color(0xFFE8E2F2), Color(0xFF221536),
            Color(0xFF6A4CE2), listOf(Color(0xFFCDBEFA), Color(0xFFA68CF2), Color(0xFF7B5BE0), Color(0xFF4F2FAE)),
        ),
    ),

    /** Cores do Android (Material You, a partir do papel de parede); graficos e mapa em azul. */
    SISTEMA("Cores do sistema", escuro = null, claro = null),
    ;

    /** Graficos e mapa: as cores do sistema usam os tons do azul. */
    fun tons(escuro: Boolean): Tons = (if (escuro) this.escuro else claro) ?: AZUL.tons(escuro)

    companion object {
        val PADRAO = VERDE
    }
}

/** Fundo grafite e cartoes cinza neutros (iguais para todas as cores de destaque). */
private fun esquemaEscuro(t: Tons) = darkColorScheme(
    primary = t.primaria,
    onPrimary = t.sobrePrimaria,
    primaryContainer = t.container,
    onPrimaryContainer = t.sobreContainer,
    inversePrimary = t.serie,
    secondary = Color(0xFFC4C6CB),
    onSecondary = Color(0xFF2C2E32),
    secondaryContainer = t.indicador,
    onSecondaryContainer = t.sobreIndicador,
    tertiary = Color(0xFF7FD8C4),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF0E4F44),
    onTertiaryContainer = Color(0xFFA6F4E0),
    background = Color(0xFF121314),
    onBackground = Color(0xFFECEDEE),
    surface = Color(0xFF121314),
    onSurface = Color(0xFFECEDEE),
    surfaceVariant = Color(0xFF2A2B2D),
    onSurfaceVariant = Color(0xFFA9ABAF),
    surfaceTint = t.primaria,
    inverseSurface = Color(0xFFECEDEE),
    inverseOnSurface = Color(0xFF1B1C1E),
    outline = Color(0xFF6E7175),
    outlineVariant = Color(0xFF2E3033),
    surfaceBright = Color(0xFF37393C),
    surfaceDim = Color(0xFF121314),
    surfaceContainerLowest = Color(0xFF0D0E0F),
    surfaceContainerLow = Color(0xFF161719),
    surfaceContainer = Color(0xFF1B1C1E),
    surfaceContainerHigh = Color(0xFF222325),
    surfaceContainerHighest = Color(0xFF2A2B2D),
)

private fun esquemaClaro(t: Tons) = lightColorScheme(
    primary = t.primaria,
    onPrimary = t.sobrePrimaria,
    primaryContainer = t.container,
    onPrimaryContainer = t.sobreContainer,
    inversePrimary = t.serie,
    secondary = Color(0xFF5A5D63),
    onSecondary = Color.White,
    secondaryContainer = t.indicador,
    onSecondaryContainer = t.sobreIndicador,
    tertiary = Color(0xFF386660),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFBBECE4),
    onTertiaryContainer = Color(0xFF00201C),
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF1A1B1D),
    surface = Color(0xFFF8F9FA),
    onSurface = Color(0xFF1A1B1D),
    surfaceVariant = Color(0xFFE1E3E6),
    onSurfaceVariant = Color(0xFF45474B),
    surfaceTint = t.primaria,
    inverseSurface = Color(0xFF2F3033),
    inverseOnSurface = Color(0xFFF1F1F3),
    outline = Color(0xFF75777C),
    outlineVariant = Color(0xFFC5C7CB),
    surfaceBright = Color(0xFFF8F9FA),
    surfaceDim = Color(0xFFD9DADD),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F3F5),
    surfaceContainer = Color(0xFFECEDF0),
    surfaceContainerHigh = Color(0xFFE6E8EA),
    surfaceContainerHighest = Color(0xFFE1E2E5),
)

/** Esquema de cores do app para a cor de destaque e o tema. */
fun esquemaDe(contexto: Context, destaque: Destaque, escuro: Boolean): ColorScheme = when {
    destaque != Destaque.SISTEMA -> if (escuro) esquemaEscuro(destaque.tons(true)) else esquemaClaro(destaque.tons(false))
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        if (escuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
    escuro -> darkColorScheme()
    else -> lightColorScheme()
}

/** Tons da cor de destaque em uso (graficos e mapa do corpo). */
val LocalTons = staticCompositionLocalOf { Destaque.PADRAO.tons(true) }

/** O tema escuro esta em uso (escolha do Perfil ou do celular). */
@Composable
fun temaEscuro(): Boolean {
    val aparencia = (LocalContext.current.applicationContext as? LrFitApp)?.aparencia
        ?: return isSystemInDarkTheme()
    val modo by aparencia.modo.collectAsStateWithLifecycle()
    return when (modo) {
        ModoTema.AUTOMATICO -> isSystemInDarkTheme()
        ModoTema.CLARO -> false
        ModoTema.ESCURO -> true
    }
}

@Composable
fun LrFitTheme(
    escuro: Boolean = temaEscuro(),
    content: @Composable () -> Unit,
) {
    val contexto = LocalContext.current
    val aparencia = (contexto.applicationContext as? LrFitApp)?.aparencia
    val destaque = aparencia?.destaque?.collectAsStateWithLifecycle()?.value ?: Destaque.PADRAO
    CompositionLocalProvider(LocalTons provides destaque.tons(escuro)) {
        MaterialTheme(colorScheme = esquemaDe(contexto, destaque, escuro), content = content)
    }
}
