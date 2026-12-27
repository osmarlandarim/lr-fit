package app.lrfit.android.ui.mapa

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.shared.domain.Execucao
import app.lrfit.shared.treino.Catalogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * RF14 — Imagem do resumo do treino (numeros + figura do corpo + legenda) para compartilhar,
 * ex.: WhatsApp para a treinadora. Gerada no aparelho, em fundo branco, 1080 x 1350.
 */
object ImagemResumo {
    const val LARGURA = 1080
    const val ALTURA = 1350
    private const val MARGEM = 64f

    private val TEXTO = Color(0xFF1B1B1F)
    private val TEXTO_SECUNDARIO = Color(0xFF5F6368)
    private val CAIXA = Color(0xFFF1F3F6)
    private val MARCA = app.lrfit.android.ui.Destaque.PADRAO.tons(false).primaria

    fun gerar(titulo: String, subtitulo: String, resumo: Execucao.Resumo, catalogo: Catalogo, medidor: TextMeasurer): ImageBitmap {
        val imagem = ImageBitmap(LARGURA, ALTURA)
        val tamanho = Size(LARGURA.toFloat(), ALTURA.toFloat())
        // Densidade 1: 1 sp = 1 px, entao o tamanho do texto nao depende do celular.
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(imagem), tamanho) {
            drawRect(Color.White)
            val texto = Escritor(this, medidor)
            val util = LARGURA - 2 * MARGEM
            var y = MARGEM

            texto.escrever("LR-FIT", MARGEM, y, 30f, MARCA, negrito = true)
            y += 56f
            y += texto.escrever(titulo, MARGEM, y, 60f, TEXTO, negrito = true, largura = util).size.height + 8f
            y += texto.escrever(subtitulo, MARGEM, y, 34f, TEXTO_SECUNDARIO, largura = util).size.height + 40f

            // Numeros do treino
            val numeros = listOf(
                "Duração" to Formatos.duracao(resumo.duracaoMillis),
                "Volume" to Formatos.kg(resumo.volumeKg),
                "Séries" to resumo.series.toString(),
                "Recordes" to resumo.recordes.toString(),
            )
            val espaco = 20f
            val larguraCaixa = (util - espaco * (numeros.size - 1)) / numeros.size
            val alturaCaixa = 140f
            numeros.forEachIndexed { i, (rotulo, valor) ->
                val x = MARGEM + i * (larguraCaixa + espaco)
                drawRoundRect(CAIXA, Offset(x, y), Size(larguraCaixa, alturaCaixa), CornerRadius(24f))
                texto.escrever(rotulo, x + 22f, y + 20f, 26f, TEXTO_SECUNDARIO, largura = larguraCaixa - 44f)
                // Diminui a fonte ate o valor caber (ex.: "1 h 05 min").
                val cabe = larguraCaixa - 44f
                val tam = listOf(42f, 36f, 32f, 28f).firstOrNull { texto.medir(valor, it, negrito = true).size.width <= cabe } ?: 28f
                texto.escrever(valor, x + 22f, y + 60f + (42f - tam) / 2, tam, TEXTO, negrito = true, largura = cabe)
            }
            y += alturaCaixa + 40f

            // Figura do corpo
            val alturaFigura = 620f
            val larguraFigura = alturaFigura * PROPORCAO_FIGURA
            val esquerda = (LARGURA - larguraFigura) / 2
            val niveis = resumo.musculos.associate { it.musculoId to it.nivel }
            val cores = coresClaras()
            translate(esquerda, y) { desenharFigura(larguraFigura, niveis, cores) }
            y += alturaFigura + 8f
            CENTROS_VISTAS.zip(listOf("Frente", "Costas")).forEach { (centro, nome) ->
                texto.centralizar(nome, esquerda + centro * larguraFigura, y, 28f, TEXTO_SECUNDARIO)
            }
            y += 56f

            // Legenda
            y += legenda(texto, cores, y) + 28f

            // Musculos mais trabalhados
            val principais = resumo.musculos.take(5).joinToString(", ") { catalogo.nomeMusculo(it.musculoId) }
            if (principais.isNotEmpty()) {
                texto.escrever("Mais trabalhados: $principais", MARGEM, y, 32f, TEXTO, largura = util, linhas = 2)
            }
        }
        return imagem
    }

    /** Legenda centralizada: sem series, menos [4 cores] mais. Devolve a altura. */
    private fun DrawScope.legenda(texto: Escritor, cores: CoresMapa, y: Float): Float {
        val amostra = 30f
        val tam = 28f
        val semSeries = texto.medir("sem séries", tam)
        val menos = texto.medir("menos", tam)
        val mais = texto.medir("mais", tam)
        val largura = amostra + 12 + semSeries.size.width + 48 + menos.size.width + 12 +
            4 * amostra + 3 * 8 + 12 + mais.size.width
        var x = (LARGURA - largura) / 2
        val meio = y + amostra / 2
        fun caixa(cor: Color) {
            drawRoundRect(cor, Offset(x, y), Size(amostra, amostra), CornerRadius(6f))
            x += amostra
        }
        fun rotulo(r: TextLayoutResult) {
            drawText(r, topLeft = Offset(x, meio - r.size.height / 2))
            x += r.size.width
        }
        caixa(cores.neutro); x += 12; rotulo(semSeries); x += 48
        rotulo(menos); x += 12
        cores.niveis.forEachIndexed { i, c -> caixa(c); if (i < cores.niveis.lastIndex) x += 8 }
        x += 12; rotulo(mais)
        return amostra
    }

    private class Escritor(private val escopo: DrawScope, private val medidor: TextMeasurer) {
        private fun estilo(tam: Float, cor: Color, negrito: Boolean) =
            TextStyle(fontSize = tam.sp, color = cor, fontWeight = if (negrito) FontWeight.Bold else FontWeight.Normal)

        fun medir(t: String, tam: Float, cor: Color = TEXTO_SECUNDARIO, negrito: Boolean = false, largura: Float? = null, linhas: Int = 1) =
            medidor.measure(
                t,
                estilo(tam, cor, negrito),
                overflow = TextOverflow.Ellipsis,
                maxLines = linhas,
                constraints = largura?.let { Constraints(maxWidth = it.toInt()) } ?: Constraints(),
                density = escopo,
            )

        fun escrever(t: String, x: Float, y: Float, tam: Float, cor: Color, negrito: Boolean = false, largura: Float? = null, linhas: Int = 1): TextLayoutResult {
            val r = medir(t, tam, cor, negrito, largura, linhas)
            escopo.drawText(r, topLeft = Offset(x, y))
            return r
        }

        fun centralizar(t: String, centroX: Float, y: Float, tam: Float, cor: Color) {
            val r = medir(t, tam, cor)
            escopo.drawText(r, topLeft = Offset(centroX - r.size.width / 2, y))
        }
    }
}

/** Grava a imagem no cache do app e abre o menu Compartilhar do Android. */
private suspend fun compartilhar(context: Context, imagem: ImageBitmap, texto: String) {
    val arquivo = withContext(Dispatchers.IO) {
        val pasta = File(context.cacheDir, "compartilhar").apply { mkdirs() }
        pasta.listFiles()?.forEach { it.delete() }
        File(pasta, "treino-${System.currentTimeMillis()}.png").also { f ->
            f.outputStream().use { imagem.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fotos", arquivo)
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, texto)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(envio, "Compartilhar treino"))
    } catch (_: ActivityNotFoundException) {
    }
}

/** Botao da barra superior que gera a imagem do resumo e compartilha. */
@Composable
fun BotaoCompartilharResumo(titulo: String, subtitulo: String, resumo: Execucao.Resumo, catalogo: Catalogo) {
    val context = LocalContext.current
    val medidor = rememberTextMeasurer()
    val escopo = rememberCoroutineScope()
    IconButton(onClick = {
        val imagem = ImagemResumo.gerar(titulo, subtitulo, resumo, catalogo, medidor)
        val texto = "$titulo — $subtitulo: ${Formatos.duracao(resumo.duracaoMillis)}, " +
            "${resumo.series} séries, ${Formatos.kg(resumo.volumeKg)}."
        escopo.launch { compartilhar(context, imagem, texto) }
    }) {
        Icon(painterResource(R.drawable.ic_compartilhar), contentDescription = "Compartilhar resumo como imagem")
    }
}
