package app.lrfit.shared.domain

/**
 * Cardio (pedal, corrida, esteira...) analisado a parte da musculacao: tempo, distancia e os
 * musculos que cada atividade usa. Nao entra no volume (kg) nem no mapa da academia.
 *
 * O mapa do cardio e uma estimativa pelo tempo: cada minuto conta 1 para os musculos
 * principais da atividade e 0,5 para os secundarios. A intensidade vai de 1 a [NIVEIS],
 * relativa ao musculo mais usado no periodo.
 */
object MapaCardio {

    const val PESO_PRINCIPAL = 1.0
    const val PESO_SECUNDARIO = 0.5
    const val NIVEIS = MapaMuscular.NIVEIS

    /** Musculos de cada atividade do catalogo: principais e secundarios. */
    data class Uso(val principais: List<String>, val secundarios: List<String> = emptyList())

    private val PEDAL = Uso(listOf("quadriceps"), listOf("gluteos", "posteriores", "panturrilhas"))
    private val CORRIDA = Uso(listOf("quadriceps", "panturrilhas"), listOf("gluteos", "posteriores"))
    private val CAMINHADA = Uso(listOf("panturrilhas"), listOf("quadriceps", "gluteos", "posteriores"))
    private val SUBIDA = Uso(listOf("quadriceps", "gluteos"), listOf("posteriores", "panturrilhas"))

    /** Pelo nome do exercicio do catalogo (os de cardio nao tem musculos cadastrados). */
    private val USOS: Map<String, Uso> = mapOf(
        AtividadeExterna.CICLISMO to PEDAL,
        AtividadeExterna.BICICLETA_ERGOMETRICA to PEDAL,
        AtividadeExterna.CORRIDA to CORRIDA,
        AtividadeExterna.ESTEIRA_CORRIDA to CORRIDA,
        AtividadeExterna.CAMINHADA to CAMINHADA,
        AtividadeExterna.ESTEIRA_CAMINHADA to CAMINHADA,
        AtividadeExterna.TRILHA to SUBIDA,
        "Escada (simulador)" to SUBIDA,
        "Elíptico" to Uso(listOf("quadriceps", "gluteos"), listOf("posteriores", "panturrilhas", "dorsais", "peitoral")),
        "Remo ergômetro" to Uso(listOf("dorsais", "quadriceps"), listOf("gluteos", "posteriores", "biceps", "lombar", "deltoides")),
        AtividadeExterna.NATACAO to Uso(listOf("dorsais", "deltoides"), listOf("peitoral", "triceps", "abdomen", "quadriceps")),
        "Pular corda" to Uso(listOf("panturrilhas"), listOf("quadriceps", "deltoides", "antebracos")),
    )

    /** Musculos usados pelo exercicio; nulo se nao for cardio ou se nao soubermos (ex.: "Atividade ao ar livre"). */
    fun uso(exercicio: Exercicio?): Uso? =
        exercicio?.takeIf { it.cardio && !it.proprio }?.let { USOS[it.nome] }

    /** Quanto uma atividade contribuiu para um musculo. */
    data class Participacao(val exercicioId: String, val minutos: Int, val principal: Boolean)

    data class Carga(
        val musculoId: String,
        /** Minutos ponderados: principais + metade dos secundarios. */
        val minutos: Double,
        /** 0 = nao usado; 1..[NIVEIS] = intensidade relativa. */
        val nivel: Int,
        /** Atividades que usaram o musculo: principais primeiro, depois por tempo. */
        val atividades: List<Participacao> = emptyList(),
    )

    /** Mapa do cardio das [series] (de uma sessao ou de um periodo), do musculo mais usado para o menos. */
    fun calcular(series: List<Serie>, catalogo: Map<String, Exercicio>): List<Carga> {
        val total = mutableMapOf<String, Double>()
        val porAtividade = mutableMapOf<String, MutableMap<String, Int>>() // musculo -> exercicio -> segundos
        val principalDe = mutableMapOf<Pair<String, String>, Boolean>()
        for (serie in series) {
            val segundos = serie.duracaoS?.takeIf { it > 0 } ?: continue
            val uso = uso(catalogo[serie.exercicioId]) ?: continue
            fun soma(musculo: String, principal: Boolean) {
                val peso = if (principal) PESO_PRINCIPAL else PESO_SECUNDARIO
                total[musculo] = (total[musculo] ?: 0.0) + segundos / 60.0 * peso
                val atividades = porAtividade.getOrPut(musculo) { mutableMapOf() }
                atividades[serie.exercicioId] = (atividades[serie.exercicioId] ?: 0) + segundos
                principalDe[musculo to serie.exercicioId] = principal
            }
            uso.principais.distinct().forEach { soma(it, true) }
            uso.secundarios.distinct().filter { it !in uso.principais }.forEach { soma(it, false) }
        }
        val maximo = total.values.maxOrNull() ?: return emptyList()
        return total.map { (musculo, minutos) ->
            Carga(
                musculoId = musculo,
                minutos = minutos,
                nivel = nivel(minutos, maximo),
                atividades = porAtividade[musculo].orEmpty()
                    .map { (id, s) -> Participacao(id, Cardio.minutos(s), principalDe.getValue(musculo to id)) }
                    .sortedWith(compareByDescending<Participacao> { it.principal }.thenByDescending { it.minutos }),
            )
        }.sortedWith(compareByDescending<Carga> { it.minutos }.thenBy { it.musculoId })
    }

    /** Mapa do cardio das sessoes que comecaram entre [inicioMillis] (inclusive) e [fimMillis] (exclusive). */
    fun periodo(sessoes: List<Sessao>, inicioMillis: Long, fimMillis: Long, catalogo: Map<String, Exercicio>): List<Carga> =
        calcular(sessoes.filter { it.inicioMillis in inicioMillis until fimMillis }.flatMap { it.series }, catalogo)

    /** Uma atividade de cardio no periodo (ex.: "Ciclismo (rua)": 3 vezes, 4 h, 92 km). */
    data class ResumoAtividade(
        val exercicioId: String,
        /** Treinos em que a atividade apareceu. */
        val vezes: Int,
        val segundos: Int,
        /** Nulo quando nenhuma serie tem distancia. */
        val km: Double?,
        /** Velocidade media so das series com distancia. */
        val velocidadeKmH: Double?,
        /** FC media dos treinos so de cardio com batimentos (nos treinos mistos a FC e da academia toda). */
        val fcMedia: Int?,
    )

    /** Atividades de cardio no periodo, da que teve mais tempo para a que teve menos. */
    fun porAtividade(sessoes: List<Sessao>, inicioMillis: Long, fimMillis: Long, catalogo: Map<String, Exercicio>): List<ResumoAtividade> {
        val doPeriodo = sessoes.filter { it.inicioMillis in inicioMillis until fimMillis }
        val pares = doPeriodo.flatMap { s ->
            s.series.filter { Cardio.eh(catalogo[it.exercicioId]) && (it.duracaoS ?: 0) > 0 }.map { s to it }
        }
        return pares.groupBy { it.second.exercicioId }.map { (id, lista) ->
            val series = lista.map { it.second }
            val comKm = series.filter { (it.distanciaKm ?: 0.0) > 0 }
            val km = comKm.sumOf { it.distanciaKm!! }.takeIf { comKm.isNotEmpty() }
            val segundosComKm = comKm.sumOf { it.duracaoS ?: 0 }
            val soCardio = lista.map { it.first }.distinctBy { it.id }
                .filter { s -> s.series.all { Cardio.eh(catalogo[it.exercicioId]) } && s.fcMedia != null }
            ResumoAtividade(
                exercicioId = id,
                vezes = lista.map { it.first.id }.distinct().size,
                segundos = series.sumOf { it.duracaoS ?: 0 },
                km = km?.let { kotlin.math.round(it * 100) / 100 },
                velocidadeKmH = km?.let { AtividadeExterna.velocidadeKmH(it, segundosComKm) },
                fcMedia = soCardio.takeIf { it.isNotEmpty() }?.let { l -> (l.sumOf { it.fcMedia!! }.toDouble() / l.size).let { kotlin.math.round(it).toInt() } },
            )
        }.sortedWith(compareByDescending<ResumoAtividade> { it.segundos }.thenBy { it.exercicioId })
    }

    data class Semana(val inicioSemanaMillis: Long, val segundos: Int, val km: Double, val atividades: Int)

    /**
     * Tempo de cardio por semana (inclui semanas sem cardio), como o volume da academia.
     * @param inicioDaSemana converte um instante no inicio (segunda 00:00, fuso local) da semana dele.
     */
    fun semanal(
        historico: List<Sessao>,
        agoraMillis: Long,
        semanas: Int,
        inicioDaSemana: (Long) -> Long,
        catalogo: Map<String, Exercicio>,
    ): List<Semana> {
        val semanaMs = 7 * 24 * 3600 * 1000L
        val atual = inicioDaSemana(agoraMillis)
        val inicios = (semanas - 1 downTo 0).map { inicioDaSemana(atual - it * semanaMs + semanaMs / 2) }
        val porSemana = historico.groupBy { inicioDaSemana(it.inicioMillis) }
        return inicios.map { inicio ->
            val sessoes = porSemana[inicio].orEmpty()
            val series = sessoes.flatMap { s -> s.series.filter { Cardio.eh(catalogo[it.exercicioId]) && (it.duracaoS ?: 0) > 0 } }
            Semana(
                inicioSemanaMillis = inicio,
                segundos = series.sumOf { it.duracaoS ?: 0 },
                km = kotlin.math.round(series.sumOf { it.distanciaKm ?: 0.0 } * 100) / 100,
                atividades = sessoes.count { s -> s.series.any { Cardio.eh(catalogo[it.exercicioId]) && (it.duracaoS ?: 0) > 0 } },
            )
        }
    }

    private fun nivel(qtd: Double, maximo: Double): Int {
        if (qtd <= 0.0 || maximo <= 0.0) return 0
        return kotlin.math.ceil(qtd / maximo * NIVEIS).toInt().coerceIn(1, NIVEIS)
    }
}
