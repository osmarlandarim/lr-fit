package app.lrfit.shared.domain

import kotlin.math.abs

/**
 * RF01 — Fichas sem tabela, em que cada exercicio traz a prescricao "séries × reps":
 *
 * - lista: "Leg press 45°   3 × 8–12" na mesma linha, as vezes com o descanso ("90 s") e com o
 *   fim do nome na linha de baixo;
 * - cartao: o nome em uma ou mais linhas e, logo abaixo, alinhado com ele, "3 × 8–12 reps".
 *
 * O dia da semana ("Segunda-feira", "Quarta opcional"), "FICHA A" / "TREINO B" ou
 * "Treino A | Segunda-feira" comeca um
 * treino; a linha logo abaixo do dia vira o titulo ("Quadríceps · Costas" -> "Quadríceps e
 * costas"). Sem marca, cada pagina com exercicios e um treino. Os treinos levam as letras
 * A, B, C... na ordem; o dia vai para a agenda (o opcional nao). O mesmo treino repetido
 * no PDF (resumo da semana depois das paginas de cada dia) entra uma vez so.
 */
internal object LeitorListaPdf {

    private const val REPS = """(\d{1,3}(?:\s*[–—-]\s*\d{1,3})?(?:\s*(?:/|por)\s*(?:lado|perna|braço|braco))?)"""
    private const val SUFIXO = """(?:\s*(?:reps?|repetições|repeticoes)\.?)?"""

    /** Descanso opcional depois da prescricao: "90 s", "2 min". */
    private const val PAUSA = """(?:\s+(\d{1,3})\s*(s|seg|segundos|min|minutos)\.?)?"""

    /** Linha so com a prescricao (formato cartao). */
    private val soPrescricao = Regex("""^(\d{1,2})\s*[×xX]\s*$REPS$SUFIXO$PAUSA$""", RegexOption.IGNORE_CASE)

    /** Nome seguido da prescricao no fim da linha (formato lista). */
    private val comPrescricao = Regex("""^(.*\S)\s+(\d{1,2})\s*[×xX]\s*$REPS$SUFIXO$PAUSA$""", RegexOption.IGNORE_CASE)

    private const val DIA = """(segunda|terça|terca|quarta|quinta|sexta|sábado|sabado|domingo)(?:-feira)?(\s+opcional)?"""

    /** "Treino A | Segunda-feira", "Ficha B - Terça". */
    private val marcaComDia = Regex("""^(?:FICHA|TREINO)\s+([A-Za-z])\s*[|·•–—-]\s*$DIA$""", RegexOption.IGNORE_CASE)

    private val diaSemana = Regex(
        """^$DIA$""",
        RegexOption.IGNORE_CASE,
    )

    /** Folga na posicao horizontal entre o nome e a prescricao do cartao. */
    private const val FOLGA = 4f

    /** Folga menor para a continuacao do nome (a nota abaixo da tabela costuma comecar 5 pt antes). */
    private const val CONTINUACAO = 2f

    private class Bloco(val letra: String?, val dia: Int?, val marcado: Boolean) {
        var titulo: String? = null
        var esperandoTitulo = true
        val itens = mutableListOf<ItemImportado>()
    }

    fun ler(linhas: List<LinhaPdf>): List<TreinoImportado> {
        val blocos = mutableListOf<Bloco>()
        var atual = Bloco(null, null, false)
        var pagina = -1
        val pendentes = mutableListOf<LinhaPdf>()
        /** Linha do ultimo exercicio do formato lista: o nome pode continuar na linha de baixo. */
        var ultimaLista: LinhaPdf? = null

        fun novo(bloco: Bloco) {
            if (atual.itens.isNotEmpty()) blocos += atual
            atual = bloco
            pendentes.clear()
            ultimaLista = null
        }

        for (linha in linhas) {
            if (linha.palavras.isEmpty()) continue
            val texto = linha.texto.trim()

            if (linha.pagina != pagina) {
                pagina = linha.pagina
                // Sem dia/letra, cada pagina e um treino; com marca, o treino pode continuar na outra.
                if (!atual.marcado && atual.itens.isNotEmpty()) novo(Bloco(null, null, false))
                pendentes.clear()
                ultimaLista = null
            }

            val comDia = marcaComDia.find(texto)
            if (comDia != null) {
                val opcional = comDia.groupValues[3].isNotBlank()
                novo(Bloco(comDia.groupValues[1].uppercase(), numeroDia(comDia.groupValues[2]).takeIf { !opcional }, true))
                continue
            }
            val dia = diaSemana.find(texto)
            if (dia != null) {
                val opcional = dia.groupValues[2].isNotBlank()
                novo(Bloco(null, numeroDia(dia.groupValues[1]).takeIf { !opcional }, true))
                continue
            }
            val marca = LeitorFichaPdf.marcaTreino.find(texto)
            if (marca != null) {
                novo(Bloco(marca.groupValues[1].uppercase(), null, true))
                continue
            }

            val so = soPrescricao.find(texto)
            if (so != null) {
                val x = linha.palavras.first().x
                val nome = pendentes.takeLastWhile { abs(it.palavras.first().x - x) <= FOLGA }.takeLast(3)
                    .joinToString(" ") { it.texto.trim() }
                item(nome, so.groupValues[1], so.groupValues[2], so.groupValues[3], so.groupValues[4])?.let { atual.itens += it }
                atual.esperandoTitulo = false
                pendentes.clear()
                ultimaLista = null
                continue
            }
            val com = comPrescricao.find(texto)
            if (com != null) {
                val novoItem = item(com.groupValues[1], com.groupValues[2], com.groupValues[3], com.groupValues[4], com.groupValues[5])
                if (novoItem != null) atual.itens += novoItem
                atual.esperandoTitulo = false
                pendentes.clear()
                ultimaLista = linha.takeIf { novoItem != null }
                continue
            }

            // "Remada Sentada na" / "Máquina": o fim do nome na linha de baixo, alinhado com ele.
            val anterior = ultimaLista
            ultimaLista = null
            if (anterior != null && linha.palavras.size <= 4 &&
                abs(linha.palavras.first().x - anterior.palavras.first().x) <= CONTINUACAO
            ) {
                val ultimo = atual.itens.removeAt(atual.itens.lastIndex)
                atual.itens += ultimo.copy(nome = CadastroExercicio.normalizarNome(ultimo.nome + " " + texto).take(80))
                continue
            }

            if (atual.esperandoTitulo && atual.itens.isEmpty() && atual.marcado &&
                linha.palavras.size <= 10
            ) {
                atual.titulo = titulo(texto)
                atual.esperandoTitulo = false
                continue
            }
            pendentes += linha
        }
        novo(Bloco(null, null, false))

        val unicos = mutableListOf<Bloco>()
        for (b in blocos) if (unicos.none { repetido(it, b) }) unicos += b

        val treinos = mutableListOf<TreinoImportado>()
        for (b in unicos) {
            val usadas = treinos.map { it.nome }.toSet()
            val nome = b.letra?.takeIf { it !in usadas } ?: ('A'..'Z').map { it.toString() }.first { it !in usadas }
            treinos += TreinoImportado(nome, b.titulo, b.itens.toList(), setOfNotNull(b.dia))
        }
        return treinos
    }

    private fun item(nome: String, series: String, reps: String, pausa: String, unidade: String): ItemImportado? {
        val n = CadastroExercicio.normalizarNome(nome).takeIf { it.length in 2..80 } ?: return null
        val s = series.toIntOrNull()?.takeIf { it in 1..20 } ?: return null
        val r = LeitorFichaPdf.traco(reps).replace(Regex("""\s*-\s*"""), "-")
            .replace(Regex("""\s*(?:/|\bpor\b)\s*""", RegexOption.IGNORE_CASE), "/").trim()
        val descanso = pausa.toIntOrNull()?.let { if (unidade.lowercase().startsWith("m")) it * 60 else it }?.coerceIn(0, 900)
        return ItemImportado(n, s, r, descansoS = descanso, observacao = null)
    }

    /** "Ombros · Braços · Abdômen / 20–30 min" -> "Ombros, braços e abdômen"; "Costas | 45 min" -> "Costas". */
    private fun titulo(texto: String): String? {
        val base = texto.substringBefore(" / ").substringBefore(" | ").trim()
        val partes = base.split('·', '•').map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.size < 2) return base.takeIf { it.isNotEmpty() }
        val nomes = partes.mapIndexed { i, p -> if (i == 0) p else p.replaceFirstChar { it.lowercaseChar() } }
        return nomes.dropLast(1).joinToString(", ") + " e " + nomes.last()
    }

    private fun numeroDia(nome: String): Int = when (CadastroExercicio.chave(nome).take(3)) {
        "seg" -> 1
        "ter" -> 2
        "qua" -> 3
        "qui" -> 4
        "sex" -> 5
        "sab" -> 6
        else -> 7
    }

    /** Mesmas series e reps na mesma ordem e pelo menos metade dos nomes iguais. */
    private fun repetido(a: Bloco, b: Bloco): Boolean {
        if (a.itens.map { it.series to it.repsAlvo } != b.itens.map { it.series to it.repsAlvo }) return false
        val iguais = a.itens.zip(b.itens).count { (x, y) -> CadastroExercicio.chave(x.nome) == CadastroExercicio.chave(y.nome) }
        return iguais * 2 >= a.itens.size
    }
}
