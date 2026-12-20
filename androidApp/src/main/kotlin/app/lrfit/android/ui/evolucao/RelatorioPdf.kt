package app.lrfit.android.ui.evolucao

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.perfil.formatarMedida
import app.lrfit.android.ui.perfil.formatarVariacao
import app.lrfit.shared.domain.AnguloFoto
import app.lrfit.shared.domain.CicloTreino
import app.lrfit.shared.domain.Evolucao
import app.lrfit.shared.domain.RelatorioEvolucao
import app.lrfit.shared.domain.TipoMedida
import java.io.File
import java.time.LocalDate
import kotlin.math.max

/**
 * RF15 — Desenha o [RelatorioEvolucao.Relatorio] em PDF (A4) e abre o "Compartilhar"
 * (ex.: WhatsApp para a treinadora). As fotos so entram se a usuaria escolher.
 */
object RelatorioPdf {

    /** RF15 — Relatorio de um ciclo de treino: o ciclo e o anterior a ele, para comparar por semana. */
    class Ciclo(val atual: CicloTreino.Resumo, val anterior: CicloTreino.Resumo?)

    /** Fotos do comeco e do fim do periodo, por angulo. */
    class Fotos(val antes: String, val depois: String, val porAngulo: Map<AnguloFoto, Pair<Bitmap?, Bitmap?>>)

    fun gerar(
        contexto: Context,
        r: RelatorioEvolucao.Relatorio,
        nome: String?,
        /** Peso no periodo (data ISO, kg), para o grafico. */
        pesos: List<Pair<String, Double>>,
        fotos: Fotos?,
        nomeExercicio: (String) -> String,
        ciclo: Ciclo? = null,
    ): File {
        val doc = PdfDocument()
        val e = Escritor(doc)
        e.cabecalho(nome, r)

        if (ciclo != null) {
            val c = ciclo.atual
            e.titulo("Ciclo de treino")
            val posicao = if (c.ciclo.fimDia == null) {
                val p = CicloTreino.posicao(c.ciclo, app.lrfit.android.ui.ciclo.CiclosApp.hoje())
                if (p.total != null) "semana ${p.semana} de ${p.total}" else "semana ${p.semana}"
            } else {
                val semanas = Math.round(c.dias / 7.0)
                if (semanas <= 1) "${c.dias} dias" else "$semanas semanas"
            }
            e.texto(c.ciclo.nome + " · " + posicao + " · " + Formatos.numero(Math.round(c.treinosPorSemana * 10) / 10.0) + " treinos por semana")
            ciclo.anterior?.let { a ->
                fun pct(atual: Double, antes: Double) = Evolucao.variacaoPct(atual, antes)?.let { v ->
                    val n = Math.round(v)
                    if (n > 0) " (+$n%)" else if (n < 0) " (−${-n}%)" else " (igual)"
                } ?: ""
                e.texto(
                    "Comparado ao ciclo anterior (" + a.ciclo.nome + "), por semana: treinos " +
                        Formatos.numero(Math.round(a.treinosPorSemana * 10) / 10.0) + " → " +
                        Formatos.numero(Math.round(c.treinosPorSemana * 10) / 10.0) + pct(c.treinosPorSemana, a.treinosPorSemana) +
                        " · volume " + Formatos.kg(Math.round(a.volumePorSemana).toDouble()) + " → " +
                        Formatos.kg(Math.round(c.volumePorSemana).toDouble()) + pct(c.volumePorSemana, a.volumePorSemana) +
                        " · recordes no ciclo " + a.recordes + " → " + c.recordes,
                    e.secundario,
                )
            }
            e.texto("Início e fim da tabela de exercícios e das medidas = começo e fim do ciclo.", e.secundario)
        }

        e.titulo("Resumo")
        e.indicadores(
            listOf(
                "Treinos" to r.resumo.treinos.toString(),
                "Por semana" to Formatos.numero(Math.round(r.porSemana * 10) / 10.0),
                "Tempo total" to Formatos.duracao(r.resumo.duracaoMillis),
                "Séries" to r.resumo.series.toString(),
                "Volume" to Formatos.kg(Math.round(r.resumo.volumeKg).toDouble()),
                "Recordes" to r.resumo.recordes.toString(),
            ) + listOfNotNull(r.resumo.cardioMillis.takeIf { it > 0 }?.let { "Cardio" to Formatos.duracao(it) }),
        )
        if (r.frequencia.isNotEmpty()) {
            e.texto("Treinos feitos: " + r.frequencia.joinToString(" · ") { (n, v) -> "$n: $v×" }, e.secundario)
        }

        if (r.datasMedidas != null) {
            val (a, b) = r.datasMedidas!!
            e.titulo("Peso e medidas")
            val doisLados = r.medidas.any { it.campo.ladoEsquerdo }
            if (pesos.size >= 2) e.graficoPeso(pesos)
            if (a == b) {
                e.tabela(
                    listOf("Medida", curta(a)),
                    r.medidas.map { l -> listOf(l.campo.rotulo(doisLados), (l.depois ?: l.antes)?.let { formatarMedida(l.campo, it) } ?: "—") },
                    listOf(2f, 1f),
                )
            } else {
                e.tabela(
                    listOf("Medida", curta(a), curta(b), "Diferença"),
                    r.medidas.map { l ->
                        listOf(
                            l.campo.rotulo(doisLados),
                            l.antes?.let { formatarMedida(l.campo, it) } ?: "—",
                            l.depois?.let { formatarMedida(l.campo, it) } ?: "—",
                            l.diferenca?.let { formatarVariacao(l.campo, it) } ?: "—",
                        )
                    },
                    listOf(1.6f, 1f, 1f, 1f),
                )
            }
        }

        if (r.exercicios.isNotEmpty()) {
            e.titulo("Exercícios")
            e.texto(
                "Carga: maior peso do primeiro e do último treino do período. Sem carga: melhor série. Cardio: minutos no período.",
                e.secundario,
            )
            e.tabela(
                listOf("Exercício", "Treinos", "Início", "Fim", "Diferença"),
                r.exercicios.map { x ->
                    if (x.medida == TipoMedida.TEMPO_DISTANCIA) {
                        listOf(x.nome, x.treinos.toString(), "", "${Math.round(x.melhor)} min", "")
                    } else {
                        listOf(
                            x.nome,
                            x.treinos.toString(),
                            x.inicio?.let { valor(x.medida, it) } ?: "—",
                            x.fim?.let { valor(x.medida, it) } ?: "—",
                            x.diferenca?.let { d -> if (x.treinos < 2) "" else sinal(d) + valor(x.medida, kotlin.math.abs(d)) } ?: "",
                        )
                    }
                },
                listOf(2.4f, 0.8f, 1f, 1f, 1f),
            )
        }

        if (r.recordes.isNotEmpty()) {
            e.titulo("Recordes no período")
            e.tabela(
                listOf("Data", "Exercício", "Série"),
                r.recordes.map { rec ->
                    listOf(Datas.formatar(rec.dataMillis, "dd/MM"), nomeExercicio(rec.serie.exercicioId), Formatos.serie(rec.serie))
                },
                listOf(0.7f, 2.4f, 1.2f),
            )
        }

        if (fotos != null && fotos.porAngulo.isNotEmpty()) {
            e.novaPagina()
            e.titulo("Fotos de progresso")
            e.texto("${curta(fotos.antes)} e ${curta(fotos.depois)}", e.secundario)
            fotos.porAngulo.forEach { (angulo, par) -> e.fotos(angulo.rotulo, curta(fotos.antes), curta(fotos.depois), par) }
        }

        if (r.resumo.treinos == 0 && r.medidas.isEmpty() && fotos == null) e.texto("Nenhum treino no período.", e.secundario)
        e.fechar()

        val pasta = File(contexto.cacheDir, "compartilhar").apply { mkdirs() }
        val arquivo = File(pasta, "lrfit-evolucao-${r.inicio}-a-${r.fim}.pdf")
        arquivo.outputStream().use { doc.writeTo(it) }
        doc.close()
        return arquivo
    }

    /**
     * O relatorio como imagem: uma PNG por pagina do PDF (2x, fundo branco), sem o espaco em
     * branco do fim da pagina, para mandar direto no WhatsApp.
     */
    fun imagens(contexto: Context, pdf: File): List<File> {
        val pasta = File(contexto.cacheDir, "compartilhar").apply { mkdirs() }
        val arquivos = mutableListOf<File>()
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { pagina ->
                        val escala = 2
                        val bmp = Bitmap.createBitmap(pagina.width * escala, pagina.height * escala, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        pagina.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val recorte = recortarFim(bmp, rodapePx = 45 * escala)
                        val arquivo = File(pasta, pdf.nameWithoutExtension + "-" + (i + 1) + ".png")
                        arquivo.outputStream().use { recorte.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        arquivos += arquivo
                    }
                }
            }
        }
        return arquivos
    }

    /** Corta o branco do fim da pagina (ignora o rodape), deixando uma margem. */
    private fun recortarFim(bmp: Bitmap, rodapePx: Int): Bitmap {
        val linha = IntArray(bmp.width)
        var ultima = 0
        for (y in (bmp.height - rodapePx - 1) downTo 0) {
            bmp.getPixels(linha, 0, bmp.width, 0, y, bmp.width, 1)
            if (linha.any { it != Color.WHITE }) { ultima = y; break }
        }
        val altura = (ultima + 60).coerceAtMost(bmp.height)
        return if (altura >= bmp.height) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, altura)
    }

    fun compartilharImagens(contexto: Context, arquivos: List<File>) {
        val uris = ArrayList(arquivos.map { FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", it) })
        val envio = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }.apply {
            type = "image/png"
            clipData = ClipData.newRawUri(arquivos[0].name, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        contexto.startActivity(Intent.createChooser(envio, "Enviar relatório").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun compartilhar(contexto: Context, arquivo: File) {
        val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", arquivo)
        val envio = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Relatório de evolução")
            clipData = ClipData.newRawUri(arquivo.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        contexto.startActivity(Intent.createChooser(envio, "Enviar relatório").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun curta(iso: String) = Datas.formatar(LocalDate.parse(iso), "dd/MM/yy")

    private fun valor(medida: TipoMedida, v: Double): String = when (medida) {
        TipoMedida.TEMPO -> "${Math.round(v)} s"
        TipoMedida.REPS -> "${Math.round(v)} reps"
        else -> Formatos.kg(v)
    }

    private fun sinal(d: Double) = if (d > 0) "+" else if (d < 0) "−" else ""

    private class Escritor(private val doc: PdfDocument) {
        private val largura = 595
        private val altura = 842
        private val margem = 40f
        private val util = largura - 2 * margem
        private var pagina: PdfDocument.Page? = null
        private var numero = 0
        private var y = margem
        private val canvas: Canvas get() = pagina!!.canvas

        private val corTexto = Color.rgb(0x1B, 0x1B, 0x1F)
        private val corSecundaria = Color.rgb(0x5F, 0x63, 0x68)
        private val corDestaque = Color.rgb(0x2F, 0x5E, 0xA8)
        private val corLinha = Color.rgb(0xDD, 0xDF, 0xE3)

        val normal = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = corTexto; textSize = 10f }
        val secundario = TextPaint(normal).apply { color = corSecundaria; textSize = 9f }
        private val negrito = TextPaint(normal).apply { typeface = Typeface.DEFAULT_BOLD }
        private val tituloPaint = TextPaint(normal).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 13f; color = corDestaque }
        private val grande = TextPaint(normal).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 15f }
        private val traco = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corLinha; strokeWidth = 0.75f }

        init { novaPagina() }

        fun novaPagina() {
            pagina?.let { rodape(); doc.finishPage(it) }
            numero++
            pagina = doc.startPage(PdfDocument.PageInfo.Builder(largura, altura, numero).create())
            y = margem
        }

        fun fechar() {
            pagina?.let { rodape(); doc.finishPage(it) }
            pagina = null
        }

        private fun rodape() {
            canvas.drawText("LR-FIT · página $numero", margem, altura - 20f, secundario)
        }

        private fun garantir(h: Float) {
            if (y + h > altura - margem - 16f) novaPagina()
        }

        private fun layout(t: String, paint: TextPaint, w: Float, alinhamento: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
            StaticLayout.Builder.obtain(t, 0, t.length, paint, w.toInt()).setAlignment(alinhamento).build()

        fun texto(t: String, paint: TextPaint = normal) {
            val l = layout(t, paint, util)
            garantir(l.height.toFloat())
            canvas.save(); canvas.translate(margem, y); l.draw(canvas); canvas.restore()
            y += l.height + 6f
        }

        fun cabecalho(nome: String?, r: RelatorioEvolucao.Relatorio) {
            canvas.drawText("Relatório de evolução", margem, y + 18f, TextPaint(grande).apply { textSize = 20f })
            y += 30f
            texto(
                listOfNotNull(nome, "${curta(r.inicio)} a ${curta(r.fim)}").joinToString(" · ") +
                    " · gerado em " + Datas.formatar(LocalDate.now(), "dd/MM/yyyy"),
                secundario,
            )
            y += 4f
        }

        fun titulo(t: String) {
            garantir(60f)
            y += 10f
            canvas.drawText(t, margem, y + 13f, tituloPaint)
            y += 18f
            canvas.drawLine(margem, y, margem + util, y, traco)
            y += 8f
        }

        /** Numeros grandes em grade (4 por linha). */
        fun indicadores(itens: List<Pair<String, String>>) {
            val colunas = 4
            val w = util / colunas
            itens.chunked(colunas).forEach { linha ->
                garantir(36f)
                linha.forEachIndexed { i, (rotulo, valor) ->
                    val x = margem + i * w
                    canvas.drawText(valor, x, y + 15f, grande)
                    canvas.drawText(rotulo, x, y + 28f, secundario)
                }
                y += 38f
            }
        }

        /** Tabela simples: primeira coluna a esquerda, as outras a direita. */
        fun tabela(cabecalho: List<String>, linhas: List<List<String>>, pesos: List<Float>) {
            val soma = pesos.sum()
            val larguras = pesos.map { it / soma * util }
            fun linha(celulas: List<String>, paint: TextPaint, fundo: Boolean) {
                val layouts = celulas.mapIndexed { i, c ->
                    layout(c, paint, larguras[i] - 6f, if (i == 0) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE)
                }
                val h = layouts.maxOf { it.height } + 8f
                garantir(h)
                if (fundo) canvas.drawRect(margem, y, margem + util, y + h, Paint().apply { color = Color.rgb(0xF1, 0xF3, 0xF6) })
                var x = margem
                layouts.forEachIndexed { i, l ->
                    canvas.save(); canvas.translate(x + 3f, y + 4f); l.draw(canvas); canvas.restore()
                    x += larguras[i]
                }
                y += h
                canvas.drawLine(margem, y, margem + util, y, traco)
            }
            linha(cabecalho, TextPaint(negrito).apply { textSize = 9f; color = corSecundaria }, fundo = true)
            linhas.forEach { linha(it, normal, fundo = false) }
            y += 8f
        }

        /** Linha do peso no periodo, com o primeiro e o ultimo valor marcados. */
        fun graficoPeso(pontos: List<Pair<String, Double>>) {
            val h = 110f
            garantir(h + 30f)
            canvas.drawText("Peso (kg)", margem, y + 9f, secundario)
            y += 14f
            val esquerda = margem + 34f
            val direita = margem + util - 30f
            val topo = y + 6f
            val base = y + h - 16f
            val dias = pontos.map { LocalDate.parse(it.first).toEpochDay() }
            val d0 = dias.first()
            val dSpan = max(1L, dias.last() - d0).toFloat()
            var min = pontos.minOf { it.second }
            var maxV = pontos.maxOf { it.second }
            if (maxV - min < 1.0) { min -= 0.5; maxV += 0.5 }
            fun px(i: Int) = esquerda + (dias[i] - d0) / dSpan * (direita - esquerda)
            fun py(v: Double) = base - ((v - min) / (maxV - min)).toFloat() * (base - topo)
            listOf(min, (min + maxV) / 2, maxV).forEach { v ->
                canvas.drawLine(esquerda, py(v), direita, py(v), traco)
                canvas.drawText(Formatos.numero(Math.round(v * 10) / 10.0), margem, py(v) + 3f, secundario)
            }
            val linha = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corDestaque; strokeWidth = 2f; style = Paint.Style.STROKE }
            val ponto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corDestaque }
            val anel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            for (i in 1 until pontos.size) canvas.drawLine(px(i - 1), py(pontos[i - 1].second), px(i), py(pontos[i].second), linha)
            pontos.indices.forEach { i ->
                canvas.drawCircle(px(i), py(pontos[i].second), 4f, anel)
                canvas.drawCircle(px(i), py(pontos[i].second), 3f, ponto)
            }
            val ultimo = pontos.last()
            canvas.drawText(Formatos.kg(ultimo.second), px(pontos.lastIndex) + 6f, py(ultimo.second) + 3f, negrito)
            canvas.drawText(curta(pontos.first().first), esquerda, base + 13f, secundario)
            val fim = curta(ultimo.first)
            canvas.drawText(fim, direita - secundario.measureText(fim), base + 13f, secundario)
            y += h + 6f
        }

        /** Duas fotos do mesmo angulo lado a lado. */
        fun fotos(rotulo: String, antes: String, depois: String, par: Pair<Bitmap?, Bitmap?>) {
            val w = (util - 16f) / 2
            val h = w * 4f / 3f * 0.75f
            garantir(h + 34f)
            canvas.drawText(rotulo, margem, y + 11f, negrito)
            y += 16f
            listOf(par.first to antes, par.second to depois).forEachIndexed { i, (bmp, data) ->
                val x = margem + i * (w + 16f)
                val caixa = RectF(x, y, x + w, y + h)
                canvas.drawRect(caixa, Paint().apply { color = Color.rgb(0xF1, 0xF3, 0xF6) })
                if (bmp != null) {
                    val escala = minOf(caixa.width() / bmp.width, caixa.height() / bmp.height)
                    val bw = bmp.width * escala
                    val bh = bmp.height * escala
                    val destino = RectF(caixa.centerX() - bw / 2, caixa.top, caixa.centerX() + bw / 2, caixa.top + bh)
                    canvas.drawBitmap(bmp, null, destino, Paint(Paint.FILTER_BITMAP_FLAG))
                } else {
                    canvas.drawText("Sem foto", caixa.centerX() - secundario.measureText("Sem foto") / 2, caixa.centerY(), secundario)
                }
                canvas.drawText(data, x, y + h + 12f, secundario)
            }
            y += h + 22f
        }
    }
}
