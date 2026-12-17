package app.lrfit.shared.perfil

import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.domain.AnguloFoto
import app.lrfit.shared.domain.FotoProgresso
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.Objetivo
import app.lrfit.shared.domain.Perfil
import app.lrfit.shared.domain.Sexo
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** RF09 — Perfil e medidas no servidor. */
interface PerfilRemoto {
    suspend fun perfil(): Perfil
    suspend fun salvarPerfil(perfil: Perfil)
    suspend fun medidas(): List<Medida>
    suspend fun salvarMedida(medida: Medida)
    suspend fun apagarMedida(id: String)
    suspend fun fotos(): List<FotoProgresso>
    suspend fun salvarFoto(foto: FotoProgresso)
    suspend fun apagarFoto(id: String)
}

/**
 * RF09 — Perfil e medidas. Le do Supabase e guarda uma copia no aparelho para mostrar sem
 * internet; alteracoes precisam de internet (sao poucas e fora do treino).
 */
class PerfilRepositorio(
    private val remoto: PerfilRemoto,
    private val banco: BancoLrFit,
    private val usuarioId: () -> String?,
    private val agora: () -> Long,
) {
    data class Dados(
        val perfil: Perfil,
        val medidas: List<Medida>,
        /** RF15 — Fotos de progresso (so os dados; o arquivo fica no Storage e no aparelho). */
        val fotos: List<FotoProgresso> = emptyList(),
        /** Sem internet: dados da copia salva no aparelho. */
        val offline: Boolean = false,
        val copiaDeMillis: Long? = null,
    )

    @Serializable
    private data class Copia(val perfil: Perfil, val medidas: List<Medida>, val fotos: List<FotoProgresso> = emptyList())

    suspend fun carregar(): Dados = try {
        val dados = Dados(remoto.perfil(), remoto.medidas(), remoto.fotos())
        guardar(dados)
        dados
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        lerCopia() ?: throw e
    }

    /** Salva no servidor e devolve os dados atualizados. */
    suspend fun salvarPerfil(atual: Dados, perfil: Perfil): Dados {
        remoto.salvarPerfil(perfil)
        return atual.copy(perfil = perfil, offline = false).also { guardar(it) }
    }

    suspend fun salvarMedida(atual: Dados, medida: Medida): Dados {
        remoto.salvarMedida(medida)
        val medidas = atual.medidas.filter { it.id != medida.id } + medida
        return atual.copy(medidas = medidas.sortedByDescending { it.data }, offline = false).also { guardar(it) }
    }

    suspend fun apagarMedida(atual: Dados, id: String): Dados {
        remoto.apagarMedida(id)
        return atual.copy(medidas = atual.medidas.filter { it.id != id }, offline = false).also { guardar(it) }
    }

    /** Grava os dados da foto (o arquivo ja foi enviado ao Storage). Substitui a do mesmo dia e angulo. */
    suspend fun salvarFoto(atual: Dados, foto: FotoProgresso): Dados {
        remoto.salvarFoto(foto)
        val fotos = atual.fotos.filter { it.id != foto.id } + foto
        return atual.copy(fotos = fotos.sortedByDescending { it.data }, offline = false).also { guardar(it) }
    }

    suspend fun apagarFoto(atual: Dados, id: String): Dados {
        remoto.apagarFoto(id)
        return atual.copy(fotos = atual.fotos.filter { it.id != id }, offline = false).also { guardar(it) }
    }

    private suspend fun guardar(d: Dados) {
        val uid = usuarioId() ?: return
        val texto = json.encodeToString(Copia.serializer(), Copia(d.perfil, d.medidas, d.fotos))
        withContext(Dispatchers.IO) { banco.treinoQueries.salvarCache(uid, CHAVE, texto, agora()) }
    }

    private suspend fun lerCopia(): Dados? {
        val uid = usuarioId() ?: return null
        val linha = withContext(Dispatchers.IO) { banco.treinoQueries.lerCache(uid, CHAVE).executeAsOneOrNull() } ?: return null
        val copia = runCatching { json.decodeFromString(Copia.serializer(), linha.json) }.getOrNull() ?: return null
        return Dados(copia.perfil, copia.medidas, copia.fotos, offline = true, copiaDeMillis = linha.atualizado_em)
    }

    private companion object {
        const val CHAVE = "perfil_v1"
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** [PerfilRemoto] no Supabase (tabelas usuario e medida_corporal, com RLS). */
class SupabasePerfilRemoto(private val supabase: SupabaseClient) : PerfilRemoto {

    private val usuarioId: String
        get() = supabase.auth.currentUserOrNull()?.id ?: error("Sem usuário logado")

    override suspend fun perfil(): Perfil =
        supabase.from("usuario")
            .select(Columns.list(COLUNAS_PERFIL)) { filter { eq("id", usuarioId) } }
            .decodeList<PerfilDto>()
            .firstOrNull()?.dominio() ?: Perfil()

    override suspend fun salvarPerfil(perfil: Perfil) {
        supabase.from("usuario").update(PerfilDto.de(perfil)) { filter { eq("id", usuarioId) } }
    }

    override suspend fun medidas(): List<Medida> =
        supabase.from("medida_corporal")
            .select(Columns.list(COLUNAS_MEDIDA)) {
                order("data", Order.DESCENDING)
                order("criado_em", Order.DESCENDING)
            }
            .decodeList<MedidaDto>()
            .map { it.dominio() }

    override suspend fun salvarMedida(medida: Medida) {
        supabase.from("medida_corporal").upsert(MedidaDto.de(medida, usuarioId))
    }

    override suspend fun apagarMedida(id: String) {
        supabase.from("medida_corporal").delete { filter { eq("id", id) } }
    }

    override suspend fun fotos(): List<FotoProgresso> =
        supabase.from("foto_progresso")
            .select(Columns.list(COLUNAS_FOTO)) {
                order("data", Order.DESCENDING)
                order("criado_em", Order.DESCENDING)
            }
            .decodeList<FotoDto>()
            .mapNotNull { it.dominio() }

    override suspend fun salvarFoto(foto: FotoProgresso) {
        supabase.from("foto_progresso").upsert(FotoDto.de(foto, usuarioId))
    }

    override suspend fun apagarFoto(id: String) {
        supabase.from("foto_progresso").delete { filter { eq("id", id) } }
    }

    private companion object {
        val COLUNAS_PERFIL = listOf("nome", "nascimento", "sexo", "altura_cm", "objetivos", "descanso_padrao_s", "meta_treinos_semana")
        val COLUNAS_MEDIDA = listOf(
            "id", "usuario_id", "data", "peso_kg", "gordura_pct", "braco_cm", "peito_cm",
            "pescoco_cm", "ombros_cm", "antebraco_cm",
            "cintura_cm", "quadril_cm", "coxa_cm", "panturrilha_cm",
            "braco_esq_cm", "antebraco_esq_cm", "coxa_esq_cm", "panturrilha_esq_cm",
        )
        val COLUNAS_FOTO = listOf("id", "data", "angulo", "arquivo_path")
    }
}

/** Sem valores padrao: todos os campos vao no update, inclusive os que ficaram vazios (null). */
@Serializable
internal data class PerfilDto(
    val nome: String?,
    val nascimento: String?,
    val sexo: Sexo?,
    @SerialName("altura_cm") val alturaCm: Double?,
    val objetivos: List<Objetivo>,
    @SerialName("descanso_padrao_s") val descansoPadraoS: Int,
    @SerialName("meta_treinos_semana") val metaTreinosSemana: Int?,
) {
    fun dominio() = Perfil(nome, nascimento, sexo, alturaCm, objetivos, descansoPadraoS, metaTreinosSemana)

    companion object {
        fun de(p: Perfil) = PerfilDto(
            nome = p.nome?.trim()?.takeIf { it.isNotEmpty() },
            nascimento = p.nascimento,
            sexo = p.sexo,
            alturaCm = p.alturaCm,
            objetivos = p.objetivos.distinct(),
            descansoPadraoS = p.descansoPadraoS,
            metaTreinosSemana = p.metaTreinosSemana,
        )
    }
}

@Serializable
internal data class MedidaDto(
    val id: String,
    @SerialName("usuario_id") val usuarioId: String,
    val data: String,
    @SerialName("peso_kg") val pesoKg: Double?,
    @SerialName("gordura_pct") val gorduraPct: Double?,
    @SerialName("braco_cm") val bracoCm: Double?,
    @SerialName("peito_cm") val peitoCm: Double?,
    @SerialName("pescoco_cm") val pescocoCm: Double? = null,
    @SerialName("ombros_cm") val ombrosCm: Double? = null,
    @SerialName("antebraco_cm") val antebracoCm: Double? = null,
    @SerialName("cintura_cm") val cinturaCm: Double?,
    @SerialName("quadril_cm") val quadrilCm: Double?,
    @SerialName("coxa_cm") val coxaCm: Double?,
    @SerialName("panturrilha_cm") val panturrilhaCm: Double?,
    @SerialName("braco_esq_cm") val bracoEsqCm: Double? = null,
    @SerialName("antebraco_esq_cm") val antebracoEsqCm: Double? = null,
    @SerialName("coxa_esq_cm") val coxaEsqCm: Double? = null,
    @SerialName("panturrilha_esq_cm") val panturrilhaEsqCm: Double? = null,
) {
    fun dominio() = Medida(
        id, data, pesoKg, gorduraPct, bracoCm, peitoCm, pescocoCm, ombrosCm, antebracoCm, cinturaCm, quadrilCm, coxaCm, panturrilhaCm,
        bracoEsqCm, antebracoEsqCm, coxaEsqCm, panturrilhaEsqCm,
    )

    companion object {
        fun de(m: Medida, usuarioId: String) = MedidaDto(
            m.id, usuarioId, m.data, m.pesoKg, m.gorduraPct, m.bracoCm, m.peitoCm, m.pescocoCm, m.ombrosCm, m.antebracoCm,
            m.cinturaCm, m.quadrilCm, m.coxaCm, m.panturrilhaCm,
            m.bracoEsqCm, m.antebracoEsqCm, m.coxaEsqCm, m.panturrilhaEsqCm,
        )
    }
}

@Serializable
internal data class FotoDto(
    val id: String,
    @SerialName("usuario_id") val usuarioId: String? = null,
    val data: String,
    val angulo: String,
    @SerialName("arquivo_path") val arquivoPath: String?,
) {
    fun dominio(): FotoProgresso? {
        val a = AnguloFoto.entries.firstOrNull { it.chave == angulo } ?: return null
        return FotoProgresso(id, data, a, arquivoPath ?: return null)
    }

    companion object {
        fun de(f: FotoProgresso, usuarioId: String) = FotoDto(f.id, usuarioId, f.data, f.angulo.chave, f.arquivoPath)
    }
}
