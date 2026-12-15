package app.lrfit.shared.domain

/**
 * Modelos de dominio do LR-FIT.
 * Espelham as tabelas descritas na spec (secao "Modelo de dados") e as
 * migracoes em supabase/migrations.
 *
 * Datas sao guardadas como epoch em milissegundos (UTC) para manter o
 * modulo sem dependencias extras.
 */

/** Musculo do catalogo. [id] e um slug estavel (ex.: "peitoral"), igual a regiao do mapa corporal. */
data class Musculo(
    val id: String,
    val nome: String,
    val vista: VistaCorporal,
)

enum class VistaCorporal { FRENTE, COSTAS }

enum class Equipamento { BARRA, HALTER, MAQUINA, CABO, PESO_CORPORAL, KETTLEBELL, OUTRO }

data class Exercicio(
    val id: String,
    val nome: String,
    val musculoPrincipal: String,
    val musculosSecundarios: List<String> = emptyList(),
    val equipamento: Equipamento = Equipamento.OUTRO,
    val padraoMovimento: String? = null,
    /** Incremento padrao de peso nos botoes +/- (RF04). */
    val incrementoKg: Double = 2.5,
)

/** Uma serie registrada (RF04/RF05). */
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
) {
    val volumeKg: Double get() = pesoKg * reps
}

enum class OrigemInicio { MANUAL, LEMBRETE, CHEGADA }

/** Uma sessao de treino executada. */
data class Sessao(
    val id: String,
    val inicioMillis: Long,
    val fimMillis: Long? = null,
    val treinoId: String? = null,
    val tipoDia: String? = null,
    val academiaId: String? = null,
    val origemInicio: OrigemInicio = OrigemInicio.MANUAL,
    val series: List<Serie> = emptyList(),
) {
    val volumeTotalKg: Double get() = series.sumOf { it.volumeKg }
}
