package app.lrfit.shared.domain

import kotlinx.serialization.Serializable

/**
 * Modelos de dominio do LR-FIT.
 * Espelham as tabelas descritas na spec (secao "Modelo de dados") e as
 * migracoes em supabase/migrations.
 *
 * Datas sao guardadas como epoch em milissegundos (UTC) para manter o
 * modulo sem dependencias extras.
 */

/** Musculo do catalogo. [id] e um slug estavel (ex.: "peitoral"), igual a regiao do mapa corporal. */
@Serializable
data class Musculo(
    val id: String,
    val nome: String,
    val vista: VistaCorporal,
)

@Serializable
enum class VistaCorporal { FRENTE, COSTAS }

@Serializable
enum class Equipamento { BARRA, HALTER, MAQUINA, CABO, PESO_CORPORAL, KETTLEBELL, OUTRO }

/** Como as series do exercicio sao anotadas. */
@Serializable
enum class TipoMedida {
    /** Carga e repeticoes (musculacao). */
    CARGA_REPS,
    /** So repeticoes (peso do corpo: burpee, flexao). */
    REPS,
    /** Tempo em segundos (prancha, corda naval). */
    TEMPO,
    /** Tempo em minutos e distancia opcional (cardio). */
    TEMPO_DISTANCIA,
}

@Serializable
enum class Modalidade { MUSCULACAO, CARDIO, FUNCIONAL }

@Serializable
data class Exercicio(
    val id: String,
    val nome: String,
    val musculoPrincipal: String,
    val musculosSecundarios: List<String> = emptyList(),
    val equipamento: Equipamento = Equipamento.OUTRO,
    val padraoMovimento: String? = null,
    /** Incremento padrao de peso nos botoes +/- (RF04). */
    val incrementoKg: Double = 2.5,
    /** Criado pela usuaria (os do catalogo do app nao podem ser editados). */
    val proprio: Boolean = false,
    /** "Excluido" depois de usado: fora das listas de escolha, mas ainda no historico. */
    val arquivado: Boolean = false,
    /** RF16 — Como fazer: posicao, movimento e erro mais comum. */
    val descricao: String? = null,
    /** RF16 — Foto do aparelho no Storage (so exercicios da usuaria). */
    val fotoPath: String? = null,
    /** Outros nomes do exercicio (busca e importacao do PDF). */
    val sinonimos: List<String> = emptyList(),
    val medida: TipoMedida = TipoMedida.CARGA_REPS,
    val modalidade: Modalidade = Modalidade.MUSCULACAO,
) {
    /** Medido por tempo (e distancia), nao por carga x repeticoes. */
    val cardio: Boolean get() = musculoPrincipal == Cardio.MUSCULO || modalidade == Modalidade.CARDIO

    val funcional: Boolean get() = modalidade == Modalidade.FUNCIONAL

    /** Como anotar as series: cardio sempre por tempo e distancia. */
    val medidaEfetiva: TipoMedida get() = if (cardio) TipoMedida.TEMPO_DISTANCIA else medida
}

/** Uma serie registrada (RF04/RF05). */
@Serializable
data class Serie(
    val exercicioId: String,
    val numero: Int,
    val pesoKg: Double,
    val reps: Int,
    val feitaEmMillis: Long,
    /** Exercicio que estava na ficha, quando houve troca (RF03). Nulo = sem troca. */
    val exercicioPrevistoId: String? = null,
    /** Id no banco (nulo enquanto nao foi salva). */
    val id: String? = null,
    /** A serie bateu algum recorde pessoal quando foi feita (RF04). */
    val recorde: Boolean = false,
    /** Cardio: tempo em segundos (carga e repeticoes ficam zeradas). */
    val duracaoS: Int? = null,
    /** Cardio: distancia em km, quando informada. */
    val distanciaKm: Double? = null,
) {
    val volumeKg: Double get() = pesoKg * reps
}

@Serializable
enum class OrigemInicio { MANUAL, LEMBRETE, CHEGADA }

/** Uma sessao de treino executada. */
@Serializable
data class Sessao(
    val id: String,
    val inicioMillis: Long,
    val fimMillis: Long? = null,
    val treinoId: String? = null,
    /** RF02 — Id do tipo de dia, quando o treino foi montado pela sugestao. */
    val tipoDia: String? = null,
    /** RF02 — Exercicios planejados do treino sugerido (so no aparelho, para retomar). */
    val plano: List<ItemTreino>? = null,
    val academiaId: String? = null,
    val origemInicio: OrigemInicio = OrigemInicio.MANUAL,
    val series: List<Serie> = emptyList(),
    /** RF13 — Frequencia cardiaca media e maxima do treino (relogio ou cinta). */
    val fcMedia: Int? = null,
    val fcMax: Int? = null,
    /** De onde vieram os batimentos (ex.: "galaxy_watch"). */
    val fonteFc: String? = null,
) {
    val volumeTotalKg: Double get() = series.sumOf { it.volumeKg }
}
