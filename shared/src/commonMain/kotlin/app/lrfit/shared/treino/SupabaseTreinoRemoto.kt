package app.lrfit.shared.treino

import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.domain.Batimentos
import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.FichaResumo
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.domain.Modalidade
import app.lrfit.shared.domain.Musculo
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.domain.TipoDia
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.domain.VistaCorporal
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** [TreinoRemoto] no Supabase (Postgrest). O RLS garante que cada usuaria so ve o que e dela. */
class SupabaseTreinoRemoto(private val supabase: SupabaseClient) : TreinoRemoto {

    private val usuarioId: String
        get() = supabase.auth.currentUserOrNull()?.id ?: error("Sem usuário logado")

    override suspend fun catalogo(): Catalogo {
        val musculos = supabase.from("musculo").select().decodeList<MusculoDto>()
        val exercicios = supabase.from("exercicio").select().decodeList<ExercicioDto>()
        val tipos = supabase.from("tipo_dia").select().decodeList<TipoDiaDto>()
        val apelidos = supabase.from("apelido_exercicio").select(Columns.list("nome_chave", "exercicio_id")).decodeList<ApelidoDto>()
        return Catalogo(
            exercicios = exercicios.map { it.dominio() }.associateBy { it.id },
            musculos = musculos.map { it.dominio() }.associateBy { it.id },
            // Padrao do app primeiro, depois os da usuaria; cada grupo em ordem alfabetica.
            tiposDia = tipos.map { it.dominio() }.sortedWith(compareBy({ it.proprio }, { it.nome.lowercase() })),
            apelidos = apelidos.associate { it.nomeChave to it.exercicioId },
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
                    descricao = exercicio.descricao?.takeIf { it.isNotBlank() },
                    fotoPath = exercicio.fotoPath,
                    medida = exercicio.medidaEfetiva.name.lowercase(),
                    modalidade = modalidadeDe(exercicio),
                ),
            ) { select() }
            .decodeSingle<ExercicioDto>()
            .dominio()

    override suspend fun atualizarExercicio(exercicio: Exercicio) {
        supabase.from("exercicio").update(
            ExercicioAlteradoDto(
                nome = exercicio.nome,
                musculoPrincipalId = exercicio.musculoPrincipal,
                musculosSecundarios = exercicio.musculosSecundarios.filter { it != exercicio.musculoPrincipal }.distinct(),
                equipamento = exercicio.equipamento.name.lowercase(),
                incrementoKg = exercicio.incrementoKg,
                descricao = exercicio.descricao?.takeIf { it.isNotBlank() },
                fotoPath = exercicio.fotoPath,
                medida = exercicio.medidaEfetiva.name.lowercase(),
                modalidade = modalidadeDe(exercicio),
            ),
        ) { filter { eq("id", exercicio.id) } }
    }

    /** Musculo "cardio" e sempre cardio; o resto segue o que a usuaria escolheu. */
    private fun modalidadeDe(e: Exercicio): String =
        (if (e.musculoPrincipal == Cardio.MUSCULO) Modalidade.CARDIO else e.modalidade).name.lowercase()

    override suspend fun exercicioEmUso(id: String): Boolean {
        val emSerie = supabase.from("serie")
            .select(Columns.list("id")) {
                filter { or { eq("exercicio_id", id); eq("exercicio_previsto_id", id) } }
                limit(1)
            }
            .decodeList<IdDto>()
        if (emSerie.isNotEmpty()) return true
        return supabase.from("treino_exercicio")
            .select(Columns.list("exercicio_id")) {
                filter { eq("exercicio_id", id) }
                limit(1)
            }
            .decodeList<ExercicioIdDto>()
            .isNotEmpty()
    }

    override suspend fun arquivarExercicio(id: String) {
        supabase.from("exercicio").update(ArquivadoDto(true)) { filter { eq("id", id) } }
    }

    override suspend fun apagarExercicio(id: String) {
        supabase.from("exercicio").delete { filter { eq("id", id) } }
    }

    override suspend fun guardarPdfFicha(fichaId: String, pdf: ByteArray): String {
        // Pasta da usuaria (a politica do bucket so deixa ler e gravar a propria pasta).
        val caminho = "$usuarioId/$fichaId.pdf"
        supabase.storage.from(BUCKET_FICHAS).upload(caminho, pdf) {
            upsert = true
            contentType = ContentType.Application.Pdf
        }
        supabase.from("ficha").update({ set("arquivo_pdf_path", caminho) }) { filter { eq("id", fichaId) } }
        return caminho
    }

    override suspend fun baixarPdfFicha(caminho: String): ByteArray =
        supabase.storage.from(BUCKET_FICHAS).downloadAuthenticated(caminho)

    override suspend fun criarTipoDia(nome: String, musculos: List<String>): TipoDia =
        supabase.from("tipo_dia")
            .insert(NovoTipoDiaDto(usuarioId, nome.trim(), COR_TIPO_PROPRIO, musculos.distinct())) { select() }
            .decodeSingle<TipoDiaDto>()
            .dominio()

    override suspend fun excluirTipoDia(id: String) {
        // A RLS so deixa apagar os da propria usuaria; o filtro evita tocar nos padrao do app.
        supabase.from("tipo_dia").delete { filter { eq("id", id); eq("usuario_id", usuarioId) } }
    }

    override suspend fun fichaAtiva(): Ficha? =
        supabase.from("ficha")
            .select(Columns.raw("id,nome,criada_em,inicio,semanas,arquivo_pdf_path,treino(id,nome,tipo_dia_id,dias_semana,ordem,treino_exercicio(*))")) {
                filter { eq("ativa", true) }
                limit(1)
            }
            .decodeList<FichaDto>()
            .firstOrNull()
            ?.dominio()

    override suspend fun fichas(): List<FichaResumo> =
        supabase.from("ficha")
            .select(Columns.list("id", "nome", "criada_em", "inicio", "semanas", "ativa")) { order("criada_em", Order.ASCENDING) }
            .decodeList<FichaResumoDto>()
            .map { FichaResumo(it.id, it.nome, it.criadaEm, it.inicio, it.semanas, it.ativa) }

    override suspend fun salvarApelidos(apelidos: Map<String, String>) {
        if (apelidos.isEmpty()) return
        supabase.from("apelido_exercicio").upsert(
            apelidos.map { (chave, id) -> ApelidoDto(chave.take(200), id) },
        ) { onConflict = "usuario_id,nome_chave" }
    }

    override suspend fun salvarFicha(ficha: Ficha): Ficha {
        val fichaId = if (ficha.id == null) {
            // So uma ficha ativa por usuaria (indice unico): arquiva a atual antes de criar a nova.
            supabase.from("ficha").update({ set("ativa", false) }) {
                filter { eq("ativa", true) }
            }
            supabase.from("ficha")
                .insert(NovaFichaDto(usuarioId, ficha.nome.trim(), origem = ficha.origem, ativa = true, inicio = ficha.inicio, semanas = ficha.semanas)) { select(Columns.list("id")) }
                .decodeSingle<IdDto>().id
        } else {
            supabase.from("ficha").update({
                set("nome", ficha.nome.trim())
                set("inicio", ficha.inicio)
                set("semanas", ficha.semanas)
            }) { filter { eq("id", ficha.id) } }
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
                    nomeExibicao = item.nomeExibicao?.trim()?.take(80)?.ifEmpty { null },
                )
            }
        }
        if (itens.isNotEmpty()) supabase.from("treino_exercicio").insert(itens)

        return fichaAtiva() ?: error("Ficha salva não encontrada")
    }

    override suspend fun historico(): List<Sessao> {
        // Parte das sessoes (e nao das series) para incluir treinos registrados so com o tempo (RF06).
        val sessoes = supabase.from("sessao")
            .select(Columns.raw("id,treino_id,tipo_dia_id,inicio,fim,fc_media,fc_max,fonte_fc,serie($COLUNAS_SERIE)")) {
                order("inicio", Order.DESCENDING)
                limit(LIMITE_HISTORICO)
            }
            .decodeList<SessaoDto>()
        // Sessao em andamento (sem fim) nao entra no historico.
        return sessoes
            .filter { it.fim != null }
            .map { it.dominio(it.serie.map { s -> s.dominio() }) }
    }

    override suspend fun enviarSessao(id: String, treinoId: String?, tipoDiaId: String?, inicioMillis: Long, fimMillis: Long?) {
        supabase.from("sessao").upsert(
            NovaSessaoDto(id, usuarioId, treinoId, tipoDiaId, instante(inicioMillis), fimMillis?.let(::instante)),
        )
    }

    override suspend fun ajustarHorarioSessao(id: String, inicioMillis: Long, fimMillis: Long) {
        supabase.postgrest.rpc(
            "ajustar_horario_sessao",
            buildJsonObject {
                put("p_sessao", id)
                put("p_inicio", instante(inicioMillis))
                put("p_fim", instante(fimMillis))
            },
        )
    }

    override suspend fun enviarFcSessao(id: String, fonte: String, media: Int, maxima: Int) {
        supabase.from("sessao").update(FcSessaoDto(fonte, media, maxima)) { filter { eq("id", id) } }
    }

    override suspend fun enviarAmostrasFc(sessaoId: String, amostras: List<AmostraFc>) {
        if (amostras.isEmpty()) return
        supabase.from("amostra_fc").upsert(amostras.map { AmostraFcDto(sessaoId, instante(it.momentoMillis), it.bpm) }) {
            onConflict = "sessao_id,momento"
            ignoreDuplicates = true
        }
    }

    override suspend fun apagarSessao(id: String) {
        // As series vao junto (on delete cascade).
        supabase.from("sessao").delete { filter { eq("id", id) } }
    }

    override suspend fun enviarSerie(sessaoId: String, serie: Serie) {
        supabase.from("serie").upsert(
            NovaSerieDto(
                id = requireNotNull(serie.id) { "Série sem id" },
                sessaoId = sessaoId,
                exercicioId = serie.exercicioId,
                exercicioPrevistoId = serie.exercicioPrevistoId,
                numero = serie.numero,
                pesoKg = serie.pesoKg,
                reps = serie.reps,
                feitaEm = instante(serie.feitaEmMillis),
                recorde = serie.recorde,
                duracaoS = serie.duracaoS,
                distanciaKm = serie.distanciaKm,
            ),
        )
    }

    override suspend fun apagarSerie(id: String) {
        supabase.from("serie").delete { filter { eq("id", id) } }
    }

    override suspend fun descansoPadraoS(): Int =
        supabase.from("usuario")
            .select(Columns.list("descanso_padrao_s")) { filter { eq("id", usuarioId) } }
            .decodeList<UsuarioDescansoDto>()
            .firstOrNull()?.descansoPadraoS ?: DESCANSO_PADRAO_S

    companion object {
        const val DESCANSO_PADRAO_S = 60

        /** Sessoes mais recentes trazidas no historico (o Postgrest limita a 1000 linhas). */
        const val LIMITE_HISTORICO = 1000L

        private const val COLUNAS_SERIE =
            "id,sessao_id,exercicio_id,exercicio_previsto_id,numero,peso_kg,reps,feita_em,recorde,duracao_s,distancia_km"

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
    @SerialName("usuario_id") val usuarioId: String? = null,
    val arquivado: Boolean = false,
    val descricao: String? = null,
    @SerialName("foto_path") val fotoPath: String? = null,
    val sinonimos: List<String> = emptyList(),
    val medida: String = "carga_reps",
    val modalidade: String = "musculacao",
) {
    fun dominio() = Exercicio(
        id = id,
        nome = nome,
        musculoPrincipal = musculoPrincipalId,
        musculosSecundarios = musculosSecundarios,
        equipamento = Equipamento.entries.firstOrNull { it.name.equals(equipamento, ignoreCase = true) } ?: Equipamento.OUTRO,
        padraoMovimento = padraoMovimento,
        incrementoKg = incrementoKg,
        proprio = usuarioId != null,
        arquivado = arquivado,
        descricao = descricao,
        fotoPath = fotoPath,
        sinonimos = sinonimos,
        medida = TipoMedida.entries.firstOrNull { it.name.equals(medida, ignoreCase = true) } ?: TipoMedida.CARGA_REPS,
        modalidade = Modalidade.entries.firstOrNull { it.name.equals(modalidade, ignoreCase = true) } ?: Modalidade.MUSCULACAO,
    )
}

@Serializable
internal data class ExercicioAlteradoDto(
    val nome: String,
    @SerialName("musculo_principal_id") val musculoPrincipalId: String,
    @SerialName("musculos_secundarios") val musculosSecundarios: List<String>,
    val equipamento: String,
    @SerialName("incremento_kg") val incrementoKg: Double,
    val descricao: String?,
    @SerialName("foto_path") val fotoPath: String?,
    val medida: String,
    val modalidade: String,
)

@Serializable
internal data class ArquivadoDto(val arquivado: Boolean)

@Serializable
internal data class ExercicioIdDto(@SerialName("exercicio_id") val exercicioId: String)

@Serializable
internal data class NovoTipoDiaDto(
    @SerialName("usuario_id") val usuarioId: String,
    val nome: String,
    val cor: String,
    val musculos: List<String>,
)

/** RF01 — PDFs originais das fichas importadas (privado, pasta de cada usuaria). */
internal const val BUCKET_FICHAS = "fichas-pdf"

/** Cor dos tipos de dia criados pela usuaria (os padrao tem cor propria). */
internal const val COR_TIPO_PROPRIO = "#7E57C2"

@Serializable
internal data class NovoExercicioDto(
    @SerialName("usuario_id") val usuarioId: String,
    val nome: String,
    @SerialName("musculo_principal_id") val musculoPrincipalId: String,
    @SerialName("musculos_secundarios") val musculosSecundarios: List<String>,
    val equipamento: String,
    @SerialName("incremento_kg") val incrementoKg: Double,
    val descricao: String?,
    @SerialName("foto_path") val fotoPath: String?,
    val medida: String,
    val modalidade: String,
)

@Serializable
internal data class FichaDto(
    val id: String,
    val nome: String,
    val treino: List<TreinoDto> = emptyList(),
    @SerialName("criada_em") val criadaEm: String? = null,
    val inicio: String? = null,
    val semanas: Int? = null,
    @SerialName("arquivo_pdf_path") val arquivoPdf: String? = null,
) {
    fun dominio() = Ficha(
        id = id,
        nome = nome,
        treinos = treino.sortedBy { it.ordem }.map { it.dominio() },
        inicio = inicio,
        semanas = semanas,
        criadaEm = criadaEm,
        arquivoPdf = arquivoPdf,
    )
}

@Serializable
internal data class FichaResumoDto(
    val id: String,
    val nome: String,
    @SerialName("criada_em") val criadaEm: String,
    val inicio: String? = null,
    val semanas: Int? = null,
    val ativa: Boolean = false,
)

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
    @SerialName("nome_exibicao") val nomeExibicao: String? = null,
) {
    fun dominio() = ItemTreino(exercicioId, series, repsAlvo, cargaAlvoKg, descansoS, observacao, nomeExibicao)
}

@Serializable
internal data class ApelidoDto(
    @SerialName("nome_chave") val nomeChave: String,
    @SerialName("exercicio_id") val exercicioId: String,
)

@Serializable
internal data class NovaFichaDto(
    @SerialName("usuario_id") val usuarioId: String,
    val nome: String,
    val origem: String,
    val ativa: Boolean,
    val inicio: String? = null,
    val semanas: Int? = null,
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
    @SerialName("nome_exibicao") val nomeExibicao: String?,
)

@Serializable
internal data class SessaoDto(
    val id: String,
    @SerialName("treino_id") val treinoId: String? = null,
    @SerialName("tipo_dia_id") val tipoDiaId: String? = null,
    val inicio: String,
    val fim: String? = null,
    /** Series embutidas (so na consulta do historico). */
    val serie: List<SerieDto> = emptyList(),
    @SerialName("fc_media") val fcMedia: Int? = null,
    @SerialName("fc_max") val fcMax: Int? = null,
    @SerialName("fonte_fc") val fonteFc: String? = null,
) {
    fun dominio(series: List<Serie>) = Sessao(
        id = id,
        inicioMillis = SupabaseTreinoRemoto.millis(inicio),
        fimMillis = fim?.let(SupabaseTreinoRemoto::millis),
        treinoId = treinoId,
        tipoDia = tipoDiaId,
        series = series.sortedBy { it.feitaEmMillis },
        fcMedia = fcMedia,
        fcMax = fcMax,
        fonteFc = fonteFc,
    )
}

@Serializable
internal data class FcSessaoDto(
    @SerialName("fonte_fc") val fonteFc: String,
    @SerialName("fc_media") val fcMedia: Int,
    @SerialName("fc_max") val fcMax: Int,
)

@Serializable
internal data class AmostraFcDto(
    @SerialName("sessao_id") val sessaoId: String,
    val momento: String,
    val bpm: Int,
)

@Serializable
internal data class NovaSessaoDto(
    val id: String,
    @SerialName("usuario_id") val usuarioId: String,
    @SerialName("treino_id") val treinoId: String?,
    @SerialName("tipo_dia_id") val tipoDiaId: String?,
    val inicio: String,
    val fim: String?,
)

@Serializable
internal data class TipoDiaDto(
    val id: String,
    val nome: String,
    val cor: String = "#888888",
    val musculos: List<String> = emptyList(),
    @SerialName("usuario_id") val usuarioId: String? = null,
    val modalidade: String = "musculacao",
) {
    fun dominio() = TipoDia(id, nome, cor, musculos, proprio = usuarioId != null, funcional = modalidade == "funcional")
}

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
    @SerialName("duracao_s") val duracaoS: Int? = null,
    @SerialName("distancia_km") val distanciaKm: Double? = null,
    val sessao: SessaoDto? = null,
) {
    fun dominio() = Serie(
        exercicioId = exercicioId,
        numero = numero,
        pesoKg = pesoKg,
        reps = reps,
        feitaEmMillis = SupabaseTreinoRemoto.millis(feitaEm),
        exercicioPrevistoId = exercicioPrevistoId,
        id = id,
        recorde = recorde,
        duracaoS = duracaoS,
        distanciaKm = distanciaKm,
    )
}

@Serializable
internal data class NovaSerieDto(
    val id: String,
    @SerialName("sessao_id") val sessaoId: String,
    @SerialName("exercicio_id") val exercicioId: String,
    @SerialName("exercicio_previsto_id") val exercicioPrevistoId: String?,
    val numero: Int,
    @SerialName("peso_kg") val pesoKg: Double,
    val reps: Int,
    @SerialName("feita_em") val feitaEm: String,
    val recorde: Boolean,
    @SerialName("duracao_s") val duracaoS: Int? = null,
    @SerialName("distancia_km") val distanciaKm: Double? = null,
)

@Serializable
internal data class UsuarioDescansoDto(@SerialName("descanso_padrao_s") val descansoPadraoS: Int)
