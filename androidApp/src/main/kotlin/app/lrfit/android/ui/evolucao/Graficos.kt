package app.lrfit.android.ui.evolucao

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Cor da serie (slot 1 da paleta validada) e da grade, conforme o tema. */
@Composable
internal fun corSerie(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF338CED) else Color(0xFF257DE0)

@Composable
private fun corGrade(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF303030) else Color(0xFFE7E7E7)

/** Limites "redondos" do eixo Y que contem [min, max], com 3 divisoes. */
private fun escala(min: Double, max: Double): Triple<Double, Double, Double> {
    if (min == max) {
        val folga = if (max == 0.0) 1.0 else abs(max) * 0.1
        return escala(min - folga, max + folga)
    }
    val bruto = (max - min) / 3
    val mag = 10.0.pow(floor(log10(bruto)))
    val passo = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= bruto }
    val ini = floor(min / passo) * passo
    val fim = ceil(max / passo) * passo
    return Triple(ini, fim, passo)
}

/**
 * RF07 — Grafico de linha de um exercicio. Toque seleciona o ponto mais proximo (mostrado
 * com uma linha vertical); quem chama mostra o valor e a data do ponto escolhido.
 */
@Composable
fun GraficoLinha(
    valores: List<Double>,
    rotulosX: Pair<String, String>,
    formatarY: (Double) -> String,
    selecionado: Int?,
    aoSelecionar: (Int) -> Unit,
    descricao: String,
    modifier: Modifier = Modifier,
) {
    val cor = corSerie()
    val grade = corGrade()
    val fundo = MaterialTheme.colorScheme.surface
    val textoCor = MaterialTheme.colorScheme.onSurfaceVariant
    val estilo = MaterialTheme.typography.labelSmall.merge(TextStyle(color = textoCor))
    val medidor = rememberTextMeasurer()
    val (yMin, yMax, passo) = escala(valores.min(), valores.max())

    Canvas(
        modifier
            .fillMaxWidth()
            .height(220.dp)
            .semantics { contentDescription = descricao }
            .pointerInput(valores) {
                detectTapGestures { toque ->
                    val esquerda = 48.dp.toPx()
                    val largura = size.width - esquerda - 12.dp.toPx()
                    if (valores.size == 1) {
                        aoSelecionar(0)
                    } else {
                        val i = ((toque.x - esquerda) / largura * (valores.size - 1)).let { Math.round(it) }
                        aoSelecionar(i.coerceIn(0, valores.size - 1))
                    }
                }
            },
    ) {
        val esquerda = 48.dp.toPx()
        val direita = size.width - 12.dp.toPx()
        val topo = 8.dp.toPx()
        val base = size.height - 24.dp.toPx()
        fun x(i: Int) = if (valores.size == 1) (esquerda + direita) / 2 else esquerda + (direita - esquerda) * i / (valores.size - 1)
        fun y(v: Double) = (base - (base - topo) * ((v - yMin) / (yMax - yMin))).toFloat()

        // Grade e rotulos do eixo Y
        var v = yMin
        while (v <= yMax + passo / 1000) {
            val yy = y(v)
            drawLine(grade, Offset(esquerda, yy), Offset(direita, yy), strokeWidth = 1.dp.toPx())
            val t = medidor.measure(formatarY(v), estilo)
            drawText(t, topLeft = Offset(esquerda - t.size.width - 6.dp.toPx(), yy - t.size.height / 2))
            v += passo
        }
        // Rotulos do eixo X: primeira e ultima data
        val ini = medidor.measure(rotulosX.first, estilo)
        drawText(ini, topLeft = Offset(esquerda, base + 6.dp.toPx()))
        if (valores.size > 1) {
            val fim = medidor.measure(rotulosX.second, estilo)
            drawText(fim, topLeft = Offset(direita - fim.size.width, base + 6.dp.toPx()))
        }

        selecionado?.takeIf { it in valores.indices }?.let { s ->
            drawLine(textoCor.copy(alpha = 0.6f), Offset(x(s), topo), Offset(x(s), base), strokeWidth = 1.dp.toPx())
        }
        if (valores.size > 1) {
            val linha = Path()
            valores.forEachIndexed { i, valor -> if (i == 0) linha.moveTo(x(i), y(valor)) else linha.lineTo(x(i), y(valor)) }
            drawPath(linha, cor, style = Stroke(width = 2.dp.toPx()))
        }
        // Marcadores so quando cabem (ate ~30 pontos); o selecionado sempre aparece
        val raio = 4.dp.toPx()
        valores.forEachIndexed { i, valor ->
            val escolhido = i == selecionado
            if (valores.size <= 30 || escolhido) {
                val r = if (escolhido) raio * 1.5f else raio
                drawCircle(fundo, r + 2.dp.toPx(), Offset(x(i), y(valor)))
                drawCircle(cor, r, Offset(x(i), y(valor)))
            }
        }
    }
}

/** RF15 — Barras de volume por semana; toque escolhe a semana. */
@Composable
fun BarrasSemanais(
    valores: List<Double>,
    rotulosX: Pair<String, String>,
    selecionado: Int?,
    aoSelecionar: (Int) -> Unit,
    descricao: String,
    modifier: Modifier = Modifier,
) {
    val cor = corSerie()
    val grade = corGrade()
    val textoCor = MaterialTheme.colorScheme.onSurfaceVariant
    val estilo = MaterialTheme.typography.labelSmall.merge(TextStyle(color = textoCor))
    val medidor = rememberTextMeasurer()
    val maximo = valores.maxOrNull()?.takeIf { it > 0 } ?: 1.0

    Canvas(
        modifier
            .fillMaxWidth()
            .height(140.dp)
            .semantics { contentDescription = descricao }
            .pointerInput(valores) {
                detectTapGestures { toque ->
                    val i = (toque.x / (size.width / valores.size)).toInt()
                    aoSelecionar(i.coerceIn(0, valores.size - 1))
                }
            },
    ) {
        val base = size.height - 20.dp.toPx()
        val faixa = size.width / valores.size
        val vao = 2.dp.toPx().coerceAtLeast(faixa * 0.2f)
        drawLine(grade, Offset(0f, base), Offset(size.width, base), strokeWidth = 1.dp.toPx())
        valores.forEachIndexed { i, v ->
            if (v <= 0) return@forEachIndexed
            val altura = ((base - 4.dp.toPx()) * (v / maximo)).toFloat()
            val alpha = if (selecionado == null || selecionado == i) 1f else 0.45f
            drawRoundRect(
                cor.copy(alpha = alpha),
                topLeft = Offset(i * faixa + vao / 2, base - altura),
                size = Size(faixa - vao, altura),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            // base reta: cobre os cantos de baixo
            drawRect(cor.copy(alpha = alpha), Offset(i * faixa + vao / 2, base - minOf(altura, 4.dp.toPx())), Size(faixa - vao, minOf(altura, 4.dp.toPx())))
        }
        val ini = medidor.measure(rotulosX.first, estilo)
        drawText(ini, topLeft = Offset(0f, base + 4.dp.toPx()))
        val fim = medidor.measure(rotulosX.second, estilo)
        drawText(fim, topLeft = Offset(size.width - fim.size.width, base + 4.dp.toPx()))
    }
}
