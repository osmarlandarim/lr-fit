package app.lrfit.shared.domain

import kotlinx.serialization.Serializable

/** Uma ficha (ativa ou arquivada) com as datas do ciclo, para montar os ciclos de treino. */
@Serializable
data class FichaResumo(
    val id: String,
    val nome: String,
    /** Instante em que a ficha foi criada ("2026-12-18T21:30:00+00:00"). */
    val criadaEm: String,
    val inicio: String? = null,
    val semanas: Int? = null,
    val ativa: Boolean = false,
)

/**
 * Ciclo de treino: o bloco de semanas de uma ficha (o "Ciclo 04" da treinadora). Vai do inicio
 * da ficha ate a vespera do inicio da ficha seguinte; o da ficha ativa vai ate hoje.
 */
object CicloTreino {
    data class Ciclo(
        val fichaId: String,
        val nome: String,
        /** Epoch day do primeiro dia. */
        val inicioDia: Long,
        /** Epoch day do ultimo dia (inclusive); nulo = ciclo atual, ainda aberto. */
        val fimDia: Long?,
        val semanas: Int?,
    )

    enum class Situacao { SEM_DURACAO, EM_ANDAMENTO, ULTIMA_SEMANA, PASSOU }

    data class Posicao(
        /** Semana do ciclo em que [hoje] cai (1 = primeira). */
        val semana: Int,
        val total: Int?,
        val situacao: Situacao,
        /** Dias desde o fim previsto (so quando [Situacao.PASSOU]). */
        val diasAlem: Int = 0,
    )

    data class Resumo(
        val ciclo: Ciclo,
        val dias: Int,
        val treinos: Int,
        val volumeKg: Double,
        val recordes: Int,
    ) {
        val semanasDecorridas: Double get() = dias / 7.0
        /** Por semana, para comparar ciclos de duracoes diferentes (minimo de uma semana). */
        val treinosPorSemana: Double get() = treinos / semanasDecorridas.coerceAtLeast(1.0)
        val volumePorSemana: Double get() = volumeKg / semanasDecorridas.coerceAtLeast(1.0)
    }

    /**
     * Ciclos em ordem, do mais antigo ao atual. Uma ficha trocada no mesmo dia em que comecou
     * (reimportacao) nao vira ciclo.
     */
    fun ciclos(fichas: List<FichaResumo>, diaDaCriacao: (String) -> Long? = ::diaDe): List<Ciclo> {
        val ordenadas = fichas
            .mapNotNull { f -> (f.inicio?.let(::diaDe) ?: diaDaCriacao(f.criadaEm))?.let { f to it } }
            .sortedWith(compareBy<Pair<FichaResumo, Long>>({ it.second }, { it.first.ativa }, { it.first.criadaEm }))
        return ordenadas.mapIndexedNotNull { i, (f, inicio) ->
            val proximo = ordenadas.getOrNull(i + 1)?.second
            val fim = proximo?.let { it - 1 }
            if (fim != null && fim < inicio) return@mapIndexedNotNull null
            Ciclo(f.id, f.nome, inicio, if (f.ativa && proximo == null) null else fim, f.semanas)
        }
    }

    /** Em que semana do ciclo [hojeDia] esta, e se o ciclo esta acabando ou ja passou. */
    fun posicao(ciclo: Ciclo, hojeDia: Long): Posicao {
        val semana = ((hojeDia - ciclo.inicioDia).coerceAtLeast(0) / 7 + 1).toInt()
        val total = ciclo.semanas ?: return Posicao(semana, null, Situacao.SEM_DURACAO)
        val fimPrevisto = ciclo.inicioDia + total * 7L - 1
        return when {
            hojeDia > fimPrevisto -> Posicao(semana, total, Situacao.PASSOU, (hojeDia - fimPrevisto).toInt())
            semana == total -> Posicao(semana, total, Situacao.ULTIMA_SEMANA)
            else -> Posicao(semana, total, Situacao.EM_ANDAMENTO)
        }
    }

    /** Totais do ciclo; [diaDe] converte o inicio da sessao (millis) no epoch day local. */
    fun resumo(ciclo: Ciclo, historico: List<Sessao>, hojeDia: Long, diaDe: (Long) -> Long): Resumo {
        val fim = ciclo.fimDia ?: hojeDia
        val sessoes = historico.filter { diaDe(it.inicioMillis) in ciclo.inicioDia..fim }
        return Resumo(
            ciclo = ciclo,
            dias = (fim - ciclo.inicioDia + 1).toInt().coerceAtLeast(1),
            treinos = sessoes.size,
            volumeKg = sessoes.sumOf { it.volumeTotalKg },
            recordes = sessoes.sumOf { s -> s.series.count { it.recorde } },
        )
    }

    /** Resumos dos ultimos [limite] ciclos, do atual para o mais antigo. */
    fun comparacao(
        fichas: List<FichaResumo>,
        historico: List<Sessao>,
        hojeDia: Long,
        diaDe: (Long) -> Long,
        diaDaCriacao: (String) -> Long? = ::diaDe,
        limite: Int = 4,
    ): List<Resumo> = ciclos(fichas, diaDaCriacao).takeLast(limite).reversed().map { resumo(it, historico, hojeDia, diaDe) }

    /** "2026-12-18" -> epoch day (dias desde 1970-01-01); nulo se o texto nao for uma data. */
    fun diaDe(data: String): Long? {
        val partes = data.take(10).split("-")
        if (partes.size != 3) return null
        val (a, m, d) = partes.map { it.toIntOrNull() ?: return null }
        if (m !in 1..12 || d !in 1..31) return null
        // Algoritmo de dias civis (Howard Hinnant).
        val y = if (m <= 2) a - 1 else a
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = (m + 9) % 12
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468
    }
}
