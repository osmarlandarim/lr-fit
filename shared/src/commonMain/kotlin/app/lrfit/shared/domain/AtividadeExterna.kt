package app.lrfit.shared.domain

import kotlin.math.round
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Atividade feita fora do app (pedal, corrida, caminhada...) e importada de um arquivo .FIT.
 * Vira um treino finalizado com uma serie de cardio (tempo e distancia) e a frequencia cardiaca
 * do arquivo, e assim entra no historico, na evolucao, na meta e no relatorio como os outros.
 */
object AtividadeExterna {

    const val FONTE_FC = "arquivo_fit"
    const val DURACAO_MAXIMA_S = 24 * 3600
    const val DISTANCIA_MAXIMA_KM = 1000.0

    /** Nomes dos exercicios do catalogo usados para cada esporte do arquivo. */
    const val CICLISMO = "Ciclismo (rua)"
    const val CORRIDA = "Corrida (rua)"
    const val CAMINHADA = "Caminhada (rua)"
    const val TRILHA = "Trilha"
    const val NATACAO = "Natação"
    const val OUTRA = "Atividade ao ar livre"
    const val BICICLETA_ERGOMETRICA = "Bicicleta ergométrica"
    const val ESTEIRA_CORRIDA = "Esteira (corrida)"
    const val ESTEIRA_CAMINHADA = "Esteira (caminhada)"

    /** Exercicio do catalogo para o esporte e subesporte do FIT (lista do perfil FIT da Garmin). */
    fun nomeExercicio(esporte: Int, subEsporte: Int): String = when (esporte) {
        2 -> if (subEsporte in setOf(5, 6, 58)) BICICLETA_ERGOMETRICA else CICLISMO // spin, indoor, virtual
        1 -> if (subEsporte in setOf(1, 45, 58)) ESTEIRA_CORRIDA else CORRIDA // esteira, indoor, virtual
        11 -> if (subEsporte == 1) ESTEIRA_CAMINHADA else CAMINHADA
        17 -> TRILHA
        5 -> NATACAO
        else -> OUTRA
    }

    sealed interface Resultado {
        data class Pronta(val sessao: Sessao, val nome: String) : Resultado
        data class Recusada(val motivo: String) : Resultado
    }

    /**
     * Monta o treino. Os ids saem do usuario, do horario de inicio e do esporte: o mesmo arquivo
     * importado de novo (ou em outro aparelho) gera os mesmos ids e nao duplica.
     */
    fun sessao(resumo: ArquivoFit.Resumo, usuarioId: String, catalogo: Map<String, Exercicio>): Resultado {
        val nome = nomeExercicio(resumo.esporte, resumo.subEsporte)
        val exercicio = catalogo.values.firstOrNull { it.nome == nome && !it.proprio }
            ?: catalogo.values.firstOrNull { it.nome == OUTRA && !it.proprio }
            ?: return Resultado.Recusada("Atualize o app para importar atividades.")
        val duracao = resumo.duracaoTotalS
        if (duracao < 60) return Resultado.Recusada("A atividade tem menos de 1 minuto.")
        if (duracao > DURACAO_MAXIMA_S) return Resultado.Recusada("A atividade passa de 24 horas.")
        val km = resumo.distanciaM?.let { round(it / 10) / 100 }?.takeIf { it > 0 }
        if (km != null && km > DISTANCIA_MAXIMA_KM) return Resultado.Recusada("Confira a distância da atividade.")
        val movimento = resumo.tempoMovimentoS?.takeIf { it in 1..duracao } ?: duracao
        val fim = resumo.inicioMillis + duracao * 1000L
        val id = idDeterministico("fit:$usuarioId:${resumo.inicioMillis / 1000}:${resumo.esporte}")
        val fcValida = resumo.fcMedia != null && resumo.fcMax != null &&
            resumo.fcMedia in 30..250 && resumo.fcMax in 30..250
        val serie = Serie(
            exercicioId = exercicio.id,
            numero = 1,
            pesoKg = 0.0,
            reps = 0,
            feitaEmMillis = fim,
            id = idDeterministico("$id:serie:1"),
            duracaoS = movimento,
            distanciaKm = km,
        )
        return Resultado.Pronta(
            Sessao(
                id = id,
                inicioMillis = resumo.inicioMillis,
                fimMillis = fim,
                series = listOf(serie),
                fcMedia = resumo.fcMedia.takeIf { fcValida },
                fcMax = resumo.fcMax.takeIf { fcValida },
                fonteFc = FONTE_FC.takeIf { fcValida },
            ),
            exercicio.nome,
        )
    }

    /** Velocidade media em km/h (tempo em movimento), ou nulo sem distancia. */
    fun velocidadeKmH(distanciaKm: Double?, duracaoS: Int?): Double? {
        if (distanciaKm == null || duracaoS == null || duracaoS <= 0 || distanciaKm <= 0) return null
        return round(distanciaKm / (duracaoS / 3600.0) * 10) / 10
    }

    /** UUID fixo para o mesmo texto (dois hashes FNV-1a de 64 bits). */
    @OptIn(ExperimentalUuidApi::class)
    fun idDeterministico(chave: String): String {
        fun fnv(semente: Long): Long {
            var h = semente
            for (c in chave.encodeToByteArray()) {
                h = h xor (c.toLong() and 0xFF)
                h *= 0x100000001b3L
            }
            return h
        }
        var alto = fnv(-0x340d631b7bdddcdbL)
        var baixo = fnv(0x84222325cbf29ce4uL.toLong())
        // Versao 4 e variante RFC 4122, para ser um UUID valido em qualquer validador.
        alto = (alto and 0xF000L.inv()) or 0x4000L
        baixo = (baixo and (0x3FFFFFFFFFFFFFFFL)) or Long.MIN_VALUE
        return Uuid.fromLongs(alto, baixo).toString()
    }
}
