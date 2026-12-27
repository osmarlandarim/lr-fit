package app.lrfit.android.ui.mapa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * RF14 — Figura do corpo (frente e costas) desenhada pelo app, sem imagem de terceiros.
 * Cada musculo e uma regiao (poligono suavizado); o app pinta pelo nivel de 0 a 4.
 *
 * Coordenadas: cada vista ocupa 200 x 440; a de costas comeca em x = [DESLOCAMENTO_COSTAS].
 * As formas sao descritas pelo lado esquerdo da figura e espelhadas em x = 100.
 */
private const val LARGURA_VISTA = 200f
private const val ALTURA = 440f
private const val DESLOCAMENTO_COSTAS = 220f
private const val LARGURA_TOTAL = DESLOCAMENTO_COSTAS + LARGURA_VISTA

private class Regiao(val musculoId: String?, val pontos: List<Offset>)

private fun p(vararg xy: Int): List<Offset> = xy.toList().chunked(2).map { (x, y) -> Offset(x.toFloat(), y.toFloat()) }

private fun List<Offset>.espelho() = map { Offset(LARGURA_VISTA - it.x, it.y) }

private fun List<Offset>.deslocar(dx: Float) = if (dx == 0f) this else map { Offset(it.x + dx, it.y) }

/** Forma simetrica desenhada so pela metade esquerda (do topo ao centro de baixo). */
private fun List<Offset>.inteira() = this + espelho().reversed()

private fun elipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 16) = List(n) { i ->
    val a = 2 * Math.PI * i / n
    Offset(cx + rx * kotlin.math.cos(a).toFloat(), cy + ry * kotlin.math.sin(a).toFloat())
}

/** Silhueta neutra (cabeca, tronco, membros), desenhada por baixo dos musculos. */
private fun silhueta(dx: Float): List<Regiao> {
    val tronco = p(91, 44, 91, 56, 72, 62, 60, 70, 54, 84, 56, 100, 66, 106, 70, 124, 70, 176, 72, 206, 66, 226, 62, 250, 64, 262, 99, 262).inteira()
    val braco = p(58, 74, 70, 70, 76, 96, 72, 120, 70, 150, 66, 160, 64, 182, 58, 210, 54, 214, 42, 212, 40, 204, 44, 180, 48, 154, 48, 128, 52, 104, 54, 86)
    val perna = p(64, 240, 92, 246, 99, 256, 97, 300, 92, 330, 90, 348, 88, 360, 90, 386, 84, 414, 86, 424, 70, 424, 72, 412, 66, 388, 64, 362, 68, 344, 66, 326, 62, 292, 62, 262)
    val mao = elipse(47f, 224f, 8f, 12f)
    val pe = elipse(78f, 428f, 12f, 7f)
    val formas = listOf(elipse(100f, 25f, 18f, 23f), tronco) +
        listOf(braco, perna, mao, pe).flatMap { listOf(it, it.espelho()) }
    return formas.map { Regiao(null, it.deslocar(dx)) }
}

private fun par(id: String, metade: List<Offset>, dx: Float) =
    listOf(Regiao(id, metade.deslocar(dx)), Regiao(id, metade.espelho().deslocar(dx)))

private val REGIOES: List<Regiao> = buildList {
    // Frente
    addAll(silhueta(0f))
    addAll(par("trapezio", p(88, 54, 90, 62, 74, 68, 70, 67, 80, 60), 0f))
    addAll(par("deltoides", p(62, 72, 72, 67, 80, 70, 82, 78, 76, 92, 68, 102, 58, 98, 56, 86), 0f))
    addAll(par("peitoral", p(84, 72, 99, 74, 99, 120, 88, 124, 76, 120, 72, 112, 77, 96, 82, 80), 0f))
    addAll(par("biceps", p(58, 102, 68, 104, 72, 116, 70, 140, 64, 154, 56, 154, 50, 140, 51, 118), 0f))
    addAll(par("antebracos", p(50, 160, 64, 160, 64, 178, 58, 206, 46, 208, 42, 200, 44, 180), 0f))
    add(Regiao("abdomen", p(89, 126, 111, 126, 113, 160, 112, 200, 106, 214, 100, 218, 94, 214, 88, 200, 87, 160)))
    addAll(par("obliquos", p(73, 124, 85, 128, 84, 162, 86, 204, 76, 202, 72, 180, 71, 150), 0f))
    addAll(par("quadriceps", p(66, 248, 84, 250, 90, 262, 91, 292, 88, 324, 80, 334, 70, 328, 65, 300, 64, 272), 0f))
    addAll(par("adutores", p(89, 250, 99, 258, 98, 276, 94, 298, 93, 272), 0f))
    addAll(par("panturrilhas", p(68, 356, 78, 352, 86, 358, 86, 384, 80, 408, 74, 408, 68, 388, 66, 370), 0f))
    // Costas
    val c = DESLOCAMENTO_COSTAS
    addAll(silhueta(c))
    add(Regiao("trapezio", p(100, 48, 110, 54, 128, 66, 124, 72, 110, 80, 104, 110, 100, 116, 96, 110, 90, 80, 76, 72, 72, 66, 90, 54).deslocar(c)))
    addAll(par("deltoides", p(62, 72, 74, 68, 80, 74, 78, 90, 68, 102, 58, 98, 56, 86), c))
    addAll(par("dorsais", p(84, 80, 92, 86, 98, 120, 99, 146, 94, 164, 82, 168, 74, 156, 70, 130, 70, 108, 78, 96), c))
    addAll(par("triceps", p(56, 102, 68, 104, 72, 118, 68, 146, 60, 156, 52, 150, 50, 130, 52, 112), c))
    addAll(par("antebracos", p(50, 160, 64, 160, 64, 178, 58, 206, 46, 208, 42, 200, 44, 180), c))
    add(Regiao("lombar", p(88, 172, 100, 164, 112, 172, 114, 200, 100, 208, 86, 200).deslocar(c)))
    addAll(par("gluteos", p(70, 214, 86, 208, 99, 214, 99, 248, 88, 256, 74, 252, 66, 238, 66, 224), c))
    addAll(par("posteriores", p(66, 262, 82, 262, 96, 260, 95, 294, 90, 326, 80, 334, 70, 328, 65, 298), c))
    addAll(par("panturrilhas", p(66, 352, 80, 346, 90, 356, 90, 382, 84, 406, 74, 408, 68, 390, 64, 368), c))
}

/** Musculos que a figura sabe desenhar (os 15 do catalogo). */
val MUSCULOS_DA_FIGURA: List<String> = REGIOES.mapNotNull { it.musculoId }.distinct()

/** Contorno suavizado: curvas pelos pontos medios das arestas. */
private fun caminho(pontos: List<Offset>): Path = Path().apply {
    val n = pontos.size
    fun meio(i: Int) = (pontos[i % n] + pontos[(i + 1) % n]) / 2f
    moveTo(meio(0).x, meio(0).y)
    for (i in 1..n) {
        val ctrl = pontos[i % n]
        val fim = meio(i)
        quadraticTo(ctrl.x, ctrl.y, fim.x, fim.y)
    }
    close()
}

private val CAMINHOS = REGIOES.map { caminho(it.pontos) }

private fun dentro(ponto: Offset, poligono: List<Offset>): Boolean {
    var dentro = false
    var j = poligono.lastIndex
    for (i in poligono.indices) {
        val a = poligono[i]
        val b = poligono[j]
        if ((a.y > ponto.y) != (b.y > ponto.y) && ponto.x < (b.x - a.x) * (ponto.y - a.y) / (b.y - a.y) + a.x) dentro = !dentro
        j = i
    }
    return dentro
}

/** Cores do mapa: neutro + 4 niveis da rampa da cor de destaque, do claro (menos series) ao escuro (mais), nos dois temas. */
class CoresMapa(val silhueta: Color, val neutro: Color, val niveis: List<Color>, val separador: Color, val destaque: Color) {
    fun de(nivel: Int): Color = if (nivel <= 0) neutro else niveis[(nivel - 1).coerceIn(0, niveis.lastIndex)]
}

@Composable
fun coresMapa(): CoresMapa {
    val esquema = MaterialTheme.colorScheme
    val escuro = esquema.surface.luminance() < 0.5f
    return if (escuro) {
        CoresMapa(
            silhueta = Color(0xFF242527),
            // Cinza bem escuro: o tom mais forte (mais series) nao se confunde com "sem series".
            neutro = Color(0xFF3A3B3E),
            // Mesma leitura do tema claro: mais trabalhado = tom mais escuro e mais saturado.
            niveis = app.lrfit.android.ui.LocalTons.current.mapa,
            separador = esquema.surface,
            destaque = esquema.onSurface,
        )
    } else {
        coresClaras(fundo = esquema.surface, destaque = esquema.onSurface, niveis = app.lrfit.android.ui.LocalTons.current.mapa)
    }
}

/** Cores do tema claro; tambem usadas na imagem compartilhada (fundo branco). */
fun coresClaras(
    fundo: Color = Color.White,
    destaque: Color = Color.Black,
    niveis: List<Color> = app.lrfit.android.ui.Destaque.PADRAO.tons(false).mapa,
) = CoresMapa(
    silhueta = Color(0xFFEDEDED),
    neutro = Color(0xFFCFCFCF),
    niveis = niveis,
    separador = fundo,
    destaque = destaque,
)

/**
 * Figura com as duas vistas lado a lado. [niveis]: musculo -> 0..4. Tocar numa regiao chama
 * [aoTocar] com o musculo (ou null fora dos musculos).
 */
@Composable
fun FiguraCorpo(
    niveis: Map<String, Int>,
    selecionado: String?,
    aoTocar: (String?) -> Unit,
    descricao: String,
    modifier: Modifier = Modifier,
) {
    val cores = coresMapa()
    val tocar by rememberUpdatedState(aoTocar)
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(LARGURA_TOTAL / ALTURA)
            .semantics { contentDescription = descricao }
            .pointerInput(Unit) {
                detectTapGestures { toque ->
                    val escala = size.width / LARGURA_TOTAL
                    val ponto = toque / escala
                    val regiao = REGIOES.lastOrNull { it.musculoId != null && dentro(ponto, it.pontos) }
                    tocar(regiao?.musculoId)
                }
            },
    ) {
        val escala = size.width / LARGURA_TOTAL
        scale(escala, escala, pivot = Offset.Zero) {
            desenharFigura(niveis, selecionado, cores, separadorPx = 1.6f)
        }
    }
}

/** Proporcao largura / altura da figura (as duas vistas). */
const val PROPORCAO_FIGURA = LARGURA_TOTAL / ALTURA

/** Centro horizontal de cada vista (frente, costas), em fracao da largura da figura. */
val CENTROS_VISTAS = listOf(100f / LARGURA_TOTAL, (DESLOCAMENTO_COSTAS + 100f) / LARGURA_TOTAL)

/** Desenha a figura com largura [largura] a partir de (0, 0) do DrawScope atual. */
fun DrawScope.desenharFigura(largura: Float, niveis: Map<String, Int>, cores: CoresMapa) {
    val escala = largura / LARGURA_TOTAL
    scale(escala, escala, pivot = Offset.Zero) { desenharFigura(niveis, null, cores, separadorPx = 1.6f) }
}

private fun DrawScope.desenharFigura(niveis: Map<String, Int>, selecionado: String?, cores: CoresMapa, separadorPx: Float) {
    REGIOES.forEachIndexed { i, regiao ->
        val cor = regiao.musculoId?.let { cores.de(niveis[it] ?: 0) } ?: cores.silhueta
        drawPath(CAMINHOS[i], cor)
        if (regiao.musculoId != null) drawPath(CAMINHOS[i], cores.separador, style = Stroke(width = separadorPx))
    }
    if (selecionado != null) {
        REGIOES.forEachIndexed { i, regiao ->
            if (regiao.musculoId == selecionado) drawPath(CAMINHOS[i], cores.destaque, style = Stroke(width = 2.6f))
        }
    }
}
