package app.lrfit.shared.domain

/**
 * Leitor do arquivo .FIT (formato dos ciclocomputadores e relogios GPS: iGPSPORT, Garmin, Wahoo,
 * Coros, Polar, Suunto...). Le so o resumo de cada atividade (mensagem "session"): inicio, tempo,
 * distancia, subida, calorias e frequencia cardiaca. Os pontos de GPS sao ignorados: a rota nao
 * sai do aparelho. Arquivo sem resumo (gravacao interrompida): o resumo e montado pelos registros.
 */
object ArquivoFit {

    /** Resumo de uma atividade do arquivo. Tempos em segundos, distancia em metros. */
    data class Resumo(
        val inicioMillis: Long,
        val duracaoTotalS: Int,
        val tempoMovimentoS: Int?,
        val distanciaM: Double?,
        val esporte: Int,
        val subEsporte: Int,
        val fcMedia: Int?,
        val fcMax: Int?,
        val subidaM: Int?,
        val calorias: Int?,
    )

    class ArquivoInvalido(mensagem: String) : Exception(mensagem)

    /** Segundos entre 1970-01-01 e 1989-12-31 (inicio da contagem do FIT), em UTC. */
    private const val EPOCA_FIT_S = 631_065_600L

    private const val MSG_SESSAO = 18
    private const val MSG_REGISTRO = 20
    private const val MSG_ESPORTE = 12
    private const val CAMPO_HORARIO = 253

    /** Le o arquivo e devolve as atividades dele (quase sempre uma). */
    fun ler(bytes: ByteArray): List<Resumo> {
        val leitor = Leitor(bytes)
        if (bytes.size < 12 || !temAssinatura(bytes, 0)) throw ArquivoInvalido("Este arquivo não é um .FIT.")
        var inicio = 0
        // Um .FIT pode ter mais de um arquivo encadeado; cada um com cabecalho proprio.
        while (inicio + 12 <= bytes.size && temAssinatura(bytes, inicio)) {
            val tamanhoCabecalho = bytes[inicio].toInt() and 0xFF
            val tamanhoDados = u32le(bytes, inicio + 4)
            val fim = (inicio + tamanhoCabecalho + tamanhoDados).coerceAtMost(bytes.size.toLong()).toInt()
            leitor.lerMensagens(inicio + tamanhoCabecalho, fim)
            inicio = fim + 2 // CRC
        }
        val resumos = leitor.sessoes.mapNotNull(::resumoDaSessao)
        if (resumos.isNotEmpty()) return resumos
        return listOfNotNull(leitor.resumoDosRegistros())
            .ifEmpty { throw ArquivoInvalido("O arquivo não tem nenhuma atividade gravada.") }
    }

    private fun temAssinatura(b: ByteArray, i: Int): Boolean =
        i + 12 <= b.size && b[i + 8] == '.'.code.toByte() && b[i + 9] == 'F'.code.toByte() &&
            b[i + 10] == 'I'.code.toByte() && b[i + 11] == 'T'.code.toByte()

    private fun u32le(b: ByteArray, i: Int): Long =
        (b[i].toLong() and 0xFF) or ((b[i + 1].toLong() and 0xFF) shl 8) or
            ((b[i + 2].toLong() and 0xFF) shl 16) or ((b[i + 3].toLong() and 0xFF) shl 24)

    private fun millis(horarioFit: Long): Long = (horarioFit + EPOCA_FIT_S) * 1000

    private fun resumoDaSessao(c: Map<Int, Long>): Resumo? {
        val inicio = c[2] ?: c[CAMPO_HORARIO] ?: return null
        val total = c[7]?.let { (it / 1000).toInt() } ?: c[8]?.let { (it / 1000).toInt() } ?: return null
        return Resumo(
            inicioMillis = millis(inicio),
            duracaoTotalS = total,
            tempoMovimentoS = c[8]?.let { (it / 1000).toInt() },
            distanciaM = c[9]?.let { it / 100.0 },
            esporte = c[5]?.toInt() ?: 0,
            subEsporte = c[6]?.toInt() ?: 0,
            fcMedia = c[16]?.toInt(),
            fcMax = c[17]?.toInt(),
            subidaM = c[22]?.toInt(),
            calorias = c[11]?.toInt(),
        )
    }

    private class Definicao(val global: Int, val bigEndian: Boolean, val campos: List<Pair<Int, Int>>, val extra: Int, val tipos: List<Int>)

    private class Leitor(private val b: ByteArray) {
        val sessoes = mutableListOf<Map<Int, Long>>()
        private val definicoes = arrayOfNulls<Definicao>(16)
        private var ultimoHorario = 0L

        // Registros (para arquivo sem resumo).
        private var primeiroRegistro: Long? = null
        private var ultimoRegistro: Long? = null
        private var maiorDistancia: Long? = null
        private var somaFc = 0L
        private var amostrasFc = 0
        private var fcMax = 0
        private var esporte = 0
        private var subEsporte = 0

        fun lerMensagens(de: Int, ate: Int) {
            var i = de
            while (i < ate) {
                val h = b[i].toInt() and 0xFF
                i++
                if (h and 0x80 != 0) {
                    // Cabecalho com horario comprimido: so mensagem de dados.
                    val def = definicoes[(h shr 5) and 0x03] ?: throw ArquivoInvalido("Arquivo .FIT corrompido.")
                    val deslocamento = (h and 0x1F).toLong()
                    var horario = (ultimoHorario and 0x1F.toLong().inv()) + deslocamento
                    if (deslocamento < (ultimoHorario and 0x1F)) horario += 0x20
                    ultimoHorario = horario
                    i = lerDados(def, i, horario)
                } else if (h and 0x40 != 0) {
                    i = lerDefinicao(h, i)
                } else {
                    val def = definicoes[h and 0x0F] ?: throw ArquivoInvalido("Arquivo .FIT corrompido.")
                    i = lerDados(def, i, null)
                }
            }
        }

        private fun lerDefinicao(h: Int, inicio: Int): Int {
            var i = inicio
            if (i + 5 > b.size) throw ArquivoInvalido("Arquivo .FIT incompleto.")
            val bigEndian = b[i + 1].toInt() == 1
            val global = if (bigEndian) ((b[i + 2].toInt() and 0xFF) shl 8) or (b[i + 3].toInt() and 0xFF)
            else (b[i + 2].toInt() and 0xFF) or ((b[i + 3].toInt() and 0xFF) shl 8)
            val n = b[i + 4].toInt() and 0xFF
            i += 5
            val campos = ArrayList<Pair<Int, Int>>(n)
            val tipos = ArrayList<Int>(n)
            repeat(n) {
                if (i + 3 > b.size) throw ArquivoInvalido("Arquivo .FIT incompleto.")
                campos += (b[i].toInt() and 0xFF) to (b[i + 1].toInt() and 0xFF)
                tipos += b[i + 2].toInt() and 0xFF
                i += 3
            }
            var extra = 0
            if (h and 0x20 != 0) {
                // Campos de desenvolvedor: so pula.
                val nd = b[i].toInt() and 0xFF
                i++
                repeat(nd) {
                    extra += b[i + 1].toInt() and 0xFF
                    i += 3
                }
            }
            definicoes[h and 0x0F] = Definicao(global, bigEndian, campos, extra, tipos)
            return i
        }

        private fun lerDados(def: Definicao, inicio: Int, horarioComprimido: Long?): Int {
            var i = inicio
            val valores = HashMap<Int, Long>()
            def.campos.forEachIndexed { k, (num, tamanho) ->
                if (i + tamanho > b.size) throw ArquivoInvalido("Arquivo .FIT incompleto.")
                inteiro(i, tamanho, def.tipos[k], def.bigEndian)?.let { valores[num] = it }
                i += tamanho
            }
            i += def.extra
            valores[CAMPO_HORARIO]?.let { ultimoHorario = it }
            if (horarioComprimido != null && CAMPO_HORARIO !in valores) valores[CAMPO_HORARIO] = horarioComprimido
            when (def.global) {
                MSG_SESSAO -> sessoes += valores
                MSG_REGISTRO -> registro(valores)
                MSG_ESPORTE -> {
                    valores[0]?.let { esporte = it.toInt() }
                    valores[1]?.let { subEsporte = it.toInt() }
                }
            }
            return i
        }

        private fun registro(v: Map<Int, Long>) {
            v[CAMPO_HORARIO]?.let {
                if (primeiroRegistro == null) primeiroRegistro = it
                ultimoRegistro = it
            }
            v[5]?.let { d -> maiorDistancia = maxOf(maiorDistancia ?: 0L, d) }
            v[3]?.toInt()?.takeIf { it in 1..250 }?.let {
                somaFc += it
                amostrasFc++
                fcMax = maxOf(fcMax, it)
            }
        }

        fun resumoDosRegistros(): Resumo? {
            val de = primeiroRegistro ?: return null
            val ate = ultimoRegistro ?: return null
            if (ate <= de) return null
            return Resumo(
                inicioMillis = millis(de),
                duracaoTotalS = (ate - de).toInt(),
                tempoMovimentoS = null,
                distanciaM = maiorDistancia?.let { it / 100.0 },
                esporte = esporte,
                subEsporte = subEsporte,
                fcMedia = if (amostrasFc > 0) (somaFc / amostrasFc).toInt() else null,
                fcMax = fcMax.takeIf { it > 0 },
                subidaM = null,
                calorias = null,
            )
        }

        /**
         * Inteiro sem sinal (enum, uint8/16/32 e as versoes "z"); nulo se for o valor de "invalido"
         * ou de outro tipo (texto, numero com sinal, ponto flutuante, lista).
         */
        private fun inteiro(i: Int, tamanho: Int, tipo: Int, bigEndian: Boolean): Long? {
            val base = tipo and 0x1F
            val esperado = when (base) {
                0x00, 0x02, 0x0A, 0x0D -> 1
                0x04, 0x0B -> 2
                0x06, 0x0C -> 4
                else -> return null
            }
            if (tamanho != esperado) return null
            var v = 0L
            for (k in 0 until tamanho) {
                val byte = b[i + (if (bigEndian) k else tamanho - 1 - k)].toLong() and 0xFF
                v = (v shl 8) or byte
            }
            val zero = base == 0x0A || base == 0x0B || base == 0x0C
            val invalido = if (zero) 0L else (1L shl (8 * tamanho)) - 1
            return v.takeIf { it != invalido }
        }
    }
}
