package app.lrfit.shared.treino

import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.Musculo
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.domain.VistaCorporal
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** [TreinoRepositorio] direto no Supabase (Postgrest). O RLS garante que cada usuaria so ve o que e dela. */
class SupabaseTreinoRepositorio(private val supabase: SupabaseClient) : TreinoRepositorio {

    private val usuarioId: String
        get() = supabase.auth.currentUserOrNull()?.id ?: error("Sem usuário logado")

    override suspend fun catalogo(): Catalogo {
        val musculos = supabase.from("musculo").select().decodeList<MusculoDto>()
        val exercicios = supabase.from("exercicio").select().decodeList<ExercicioDto>()
        return Catalogo(
            exercicios = exercicios.map { it.dominio() }.associateBy { it.id },
            musculos = musculos.map { it.dominio() }.associateBy { it.id },
        )
    }

    override suspend fun criarExercicio(exercicio: Exercicio): Exercicio =
        supabase.from("exercicio")
            .insert(
                NovoExercicioDto(
                    usuarioId = usuarioId,
                    nome = exercicio.nome,
                    musculoPrincipalId = exercicio.musculoPrincipal,
                    musculosSecundarios = exercicio.musculosSecundarios.filter { it != exercicio.musculoPrincipal }.distinct(),
                    equipamento = exercicio.equipamento.name.lowercase(),
                    incrementoKg = exercicio.incrementoKg,
                ),
            ) { select() }
            .decodeSingle<ExercicioDto>()
            .dominio()

    override suspend fun fichaAtiva(): Ficha? =
        supabase.from("ficha")
            .select(Columns.raw("id,nome,treino(id,nome,tipo_dia_id,dias_semana,ordem,treino_exercicio(*))")) {
                filter { eq("ativa", true) }
                limit(1)
            }
            .decodeList<FichaDto>()
            .firstOrNull()
            ?.dominio()

    override suspend fun salvarFicha(ficha: Ficha): Ficha {
        val fichaId = if (ficha.id == null) {
            // So uma ficha ativa por usuaria (indice unico): arquiva a atual antes de criar a nova.
            supabase.from("ficha").update({ set("ativa", false) }) {
                filter { eq("ativa", true) }
            }
            supabase.from("ficha")
                .insert(NovaFichaDto(usuarioId, ficha.nome.trim(), origem = "manual", ativa = true)) { select(Columns.list("id")) }
                .decodeSingle<IdDto>().id
        } else {
            supabase.from("ficha").update({ set("nome", ficha.nome.trim()) }) { filter { eq("id", ficha.id) } }
            ficha.id
        }

        // Treinos: atualiza os que ja existem, cria os novos e apaga os removidos.
        val existentes = supabase.from("treino").select(Columns.list("id")) { filter { eq("ficha_id", fichaId) } }
            .decodeList<IdDto>().map { it.id }.toSet()
        val mantidos = ficha.treinos.mapNotNull { it.id }.toSet()
        val removidos = existentes - mantidos
        if (removidos.isNotEmpty()) {
            supabase.from("treino").delete { filter { isIn("id", removidos.toList()) } }
        }

        val treinoIds = ficha.treinos.mapIndexed { ordem, treino ->
            val dados = NovoTreinoDto(
                fichaId = fichaId,
                nome = treino.nome.trim(),
                tipoDiaId = treino.tipoDiaId,
                diasSemana = treino.diasSemana.sorted(),
                ordem = ordem,
            )
            if (treino.id != null && treino.id in existentes) {
                supabase.from("treino").update(dados) { filter { eq("id", treino.id) } }
                treino.id
            } else {
                supabase.from("treino").insert(dados) { select(Columns.list("id")) }.decodeSingle<IdDto>().id
            }
        }

        // Exercicios dos treinos: regrava a lista inteira (nada referencia treino_exercicio).
        if (treinoIds.isNotEmpty()) {
            supabase.from("treino_exercicio").delete { filter { isIn("treino_id", treinoIds) } }
        }
        val itens = ficha.treinos.zip(treinoIds).flatMap { (treino, treinoId) ->
            treino.itens.mapIndexed { ordem, item ->
                NovoTreinoExercicioDto(
                    treinoId = treinoId,
                    exercicioId = item.exercicioId,
                    ordem = ordem,
                    series = item.series,
                    repsAlvo = item.repsAlvo?.trim()?.ifEmpty { null },
                    cargaAlvoKg = item.cargaAlvoKg,
                    descansoS = item.descansoS,
                    observacao = item.observacao?.trim()?.ifEmpty { null },
                )
            }
        }
        if (itens.isNotEmpty()) supabase.from("treino_exercicio").insert(itens)

        return fichaAtiva() ?: error("Ficha salva não encontrada")
    }

    override suspend fun historico(): List<Sessao> {
        val series = supabase.from("serie")
            .select(Columns.raw("$COLUNAS_SERIE,sessao!inner(id,treino_id,inicio,fim)")) {
                order("feita_em", Order.DESCENDING)
                limit(LIMITE_HISTORICO)
            }
            .decodeList<SerieDto>()
        // Sessao em andamento (sem fim) nao entra no historico.
        return series
            .filter { it.sessao?.fim != null }
            .groupBy { it.sessaoId }
            .map { (_, doGrupo) -> doGrupo.first().sessao!!.dominio(doGrupo.map { it.dominio() }) }
            .sortedByDescending { it.inicioMillis }
    }

    override suspend fun sessaoAberta(): Sessao? {
        val sessao = supabase.from("sessao")
            .select(Columns.list("id", "treino_id", "inicio", "fim")) {
                filter { exact("fim", null) }
                order("inicio", Order.DESCENDING)
                limit(1)
            }
            .decodeList<SessaoDto>()
            .firstOrNull() ?: return null
        val series = supabase.from("serie")
            .select(Columns.raw(COLUNAS_SERIE)) { filter { eq("sessao_id", sessao.id) } }
            .decodeList<SerieDto>()
        return sessao.dominio(series.map { it.dominio() })
    }

    override suspend fun iniciarSessao(treinoId: String?, inicioMillis: Long): Sessao =
        supabase.from("sessao")
            .insert(NovaSessaoDto(usuarioId, treinoId, instante(inicioMillis))) {
                select(Columns.list("id", "treino_id", "inicio", "fim"))
            }
            .decodeSingle<SessaoDto>()
            .dominio(emptyList())

    override suspend fun registrarSerie(sessaoId: String, serie: Serie): String =
        supabase.from("serie")
            .insert(
                NovaSerieDto(
                    sessaoId = sessaoId,
                    exercicioId = serie.exercicioId,
                    exercicioPrevistoId = serie.exercicioPrevistoId,
                    numero = serie.numero,
                    pesoKg = serie.pesoKg,
                    reps = serie.reps,
                    feitaEm = instante(serie.feitaEmMillis),
                    recorde = serie.recorde,
                ),
            ) { select(Columns.list("id")) }
            .decodeSingle<IdDto>().id

    override suspend fun apagarSerie(serieId: String) {
        supabase.from("serie").delete { filter { eq("id", serieId) } }
    }

    override suspend fun finalizarSessao(sessaoId: String, fimMillis: Long) {
        supabase.from("sessao").update({ set("fim", instante(fimMillis)) }) { filter { eq("id", sessaoId) } }
    }

    override suspend fun descartarSessao(sessaoId: String) {
        supabase.from("sessao").delete { filter { eq("id", sessaoId) } }
    }

    override suspend fun descansoPadraoS(): Int =
        supabase.from("usuario")
            .select(Columns.list("descanso_padrao_s")) { filter { eq("id", usuarioId) } }
            .decodeList<UsuarioDescansoDto>()
            .firstOrNull()?.descansoPadraoS ?: DESCANSO_PADRAO_S

    companion object {
        const val DESCANSO_PADRAO_S = 60

        /** Limite padrao de linhas do Postgrest no Supabase. */
        const val LIMITE_HISTORICO = 1000L

        private const val COLUNAS_SERIE =
            "id,sessao_id,exercicio_id,exercicio_previsto_id,numero,peso_kg,reps,feita_em,recorde"

        private fun instante(millis: Long): String = Instant.fromEpochMilliseconds(millis).toString()
        internal fun millis(iso: String): Long = Instant.parse(iso).toEpochMilliseconds()
    }
}

// ---------------------------------------------------------------------------
// Linhas do banco (snake_case) e conversao para o dominio
// ---------------------------------------------------------------------------

@Serializable
internal data class IdDto(val id: String)

@Serializable
internal data class MusculoDto(val id: String, val nome: String, val vista: String) {
    fun dominio() = Musculo(id, nome, if (vista == "costas") VistaCorporal.COSTAS else VistaCorporal.FRENTE)
}

@Serializable
internal data class ExercicioDto(
    val id: String,
    val nome: String,
    @SerialName("musculo_principal_id") val musculoPrincipalId: String,
    @SerialName("musculos_secundarios") val musculosSecundarios: List<String> = emptyList(),
    val equipamento: String,
    @SerialName("padrao_movimento") val padraoMovimento: String? = null,
    @SerialName("incremento_kg") val incrementoKg: Double = 2.5,
) {
    fun dominio() = Exercicio(
        id = id,
        nome = nome,
        musculoPrincipal = musculoPrincipalId,
        musculosSecundarios = musculosSecundarios,
        equipamento = Equipamento.entries.firstOrNull { it.name.equals(equipamento, ignoreCase = true) } ?: Equipamento.OUTRO,
        padraoMovimento = padraoMovimento,
        incrementoKg = incrementoKg,
    )
}

@Serializable
internal data class NovoExercicioDto(
    @SerialName("usuario_id") val usuarioId: String,
    val nome: String,
    @SerialName("musculo_principal_id") val musculoPrincipalId: String,
    @SerialName("musculos_secundarios") val musculosSecundarios: List<String>,
    val equipamento: String,
    @SerialName("incremento_kg") val incrementoKg: Double,
)

@Serializable
internal data class FichaDto(val id: String, val nome: String, val treino: List<TreinoDto> = emptyList()) {
    fun dominio() = Ficha(id = id, nome = nome, treinos = treino.sortedBy { it.ordem }.map { it.dominio() })
}

@Serializable
internal data class TreinoDto(
    val id: String,
    val nome: String,
    @SerialName("tipo_dia_id") val tipoDiaId: String? = null,
    @SerialName("dias_semana") val diasSemana: List<Int> = emptyList(),
    val ordem: Int = 0,
    @SerialName("treino_exercicio") val itens: List<TreinoExercicioDto> = emptyList(),
) {
    fun dominio() = Treino(
        id = id,
        nome = nome,
        diasSemana = diasSemana.toSet(),
        itens = itens.sortedBy { it.ordem }.map { it.dominio() },
        tipoDiaId = tipoDiaId,
    )
}

@Serializable
internal data class TreinoExercicioDto(
    @SerialName("exercicio_id") val exercicioId: String,
    val ordem: Int,
    val series: Int,
    @SerialName("reps_alvo") val repsAlvo: String? = null,
    @SerialName("carga_alvo_kg") val cargaAlvoKg: Double? = null,
    @SerialName("descanso_s") val descansoS: Int? = null,
    val observacao: String? = null,
) {
    fun dominio() = ItemTreino(exercicioId, series, repsAlvo, cargaAlvoKg, descansoS, observacao)
}

@Serializable
internal data class NovaFichaDto(
    @SerialName("usuario_id") val usuarioId: String,
    val nome: String,
    val origem: String,
    val ativa: Boolean,
)

@Serializable
internal data class NovoTreinoDto(
    @SerialName("ficha_id") val fichaId: String,
    val nome: String,
    @SerialName("tipo_dia_id") val tipoDiaId: String?,
    @SerialName("dias_semana") val diasSemana: List<Int>,
    val ordem: Int,
)

@Serializable
internal data class NovoTreinoExercicioDto(
    @SerialName("treino_id") val treinoId: String,
    @SerialName("exercicio_id") val exercicioId: String,
    val ordem: Int,
    val series: Int,
    @SerialName("reps_alvo") val repsAlvo: String?,
    @SerialName("carga_alvo_kg") val cargaAlvoKg: Double?,
    @SerialName("descanso_s") val descansoS: Int?,
    val observacao: String?,
)

@Serializable
internal data class SessaoDto(
    val id: String,
    @SerialName("treino_id") val treinoId: String? = null,
    val inicio: String,
    val fim: String? = null,
) {
    fun dominio(series: List<Serie>) = Sessao(
        id = id,
        inicioMillis = SupabaseTreinoRepositorio.millis(inicio),
        fimMillis = fim?.let(SupabaseTreinoRepositorio::millis),
        treinoId = treinoId,
        series = series.sortedBy { it.feitaEmMillis },
    )
}

@Serializable
internal data class NovaSessaoDto(
    @SerialName("usuario_id") val usuarioId: String,
    @SerialName("treino_id") val treinoId: String?,
    val inicio: String,
)

@Serializable
internal data class SerieDto(
    val id: String,
    @SerialName("sessao_id") val sessaoId: String,
    @SerialName("exercicio_id") val exercicioId: String,
    @SerialName("exercicio_previsto_id") val exercicioPrevistoId: String? = null,
    val numero: Int,
    @SerialName("peso_kg") val pesoKg: Double,
    val reps: Int,
    @SerialName("feita_em") val feitaEm: String,
    val recorde: Boolean = false,
    val sessao: SessaoDto? = null,
) {
    fun dominio() = Serie(
        exercicioId = exercicioId,
        numero = numero,
        pesoKg = pesoKg,
        reps = reps,
        feitaEmMillis = SupabaseTreinoRepositorio.millis(feitaEm),
        exercicioPrevistoId = exercicioPrevistoId,
        id = id,
        recorde = recorde,
    )
}

@Serializable
internal data class NovaSerieDto(
    @SerialName("sessao_id") val sessaoId: String,
    @SerialName("exercicio_id") val exercicioId: String,
    @SerialName("exercicio_previsto_id") val exercicioPrevistoId: String?,
    val numero: Int,
    @SerialName("peso_kg") val pesoKg: Double,
    val reps: Int,
    @SerialName("feita_em") val feitaEm: String,
    val recorde: Boolean,
)

@Serializable
internal data class UsuarioDescansoDto(@SerialName("descanso_padrao_s") val descansoPadraoS: Int)
