package app.lrfit.shared.suplemento

import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.domain.FrequenciaSuplemento
import app.lrfit.shared.domain.Suplemento
import app.lrfit.shared.domain.SuplementoTomado
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Suplementos no servidor. */
interface SuplementoRemoto {
    suspend fun suplementos(): List<Suplemento>
    suspend fun tomados(): List<SuplementoTomado>
    suspend fun salvar(s: Suplemento)
    suspend fun apagar(id: String)
    suspend fun marcar(t: SuplementoTomado)
    suspend fun desmarcar(suplementoId: String, data: String)
}

/**
 * Suplementos e os dias em que foram tomados. Funciona sem internet: cada mudanca vale na hora
 * no aparelho e entra numa fila, enviada em ordem quando houver conexao. As operacoes sao
 * idempotentes (upsert e delete por chave), entao reenviar nao duplica.
 */
class SuplementoRepositorio(
    private val remoto: SuplementoRemoto,
    private val banco: BancoLrFit,
    private val usuarioId: () -> String?,
    private val agora: () -> Long,
    /** Chamado quando sobra algo na fila (para agendar uma nova tentativa). */
    private val aoFicarPendente: () -> Unit = {},
) {
    data class Dados(
        val suplementos: List<Suplemento> = emptyList(),
        val tomados: List<SuplementoTomado> = emptyList(),
        /** Mudancas ainda nao enviadas ao servidor. */
        val pendentes: Int = 0,
        /** Ja leu do servidor nesta abertura do app. */
        val atualizado: Boolean = false,
    ) {
        val ativos: List<Suplemento> get() = suplementos.filter { it.ativo }
        fun tomado(suplementoId: String, data: String) = tomados.any { it.suplementoId == suplementoId && it.data == data }
    }

    @Serializable
    sealed interface Operacao {
        @Serializable @SerialName("salvar") data class Salvar(val s: Suplemento) : Operacao
        @Serializable @SerialName("apagar") data class Apagar(val id: String) : Operacao
        @Serializable @SerialName("marcar") data class Marcar(val t: SuplementoTomado) : Operacao
        @Serializable @SerialName("desmarcar") data class Desmarcar(val suplementoId: String, val data: String) : Operacao
    }

    @Serializable
    private data class Copia(
        val suplementos: List<Suplemento> = emptyList(),
        val tomados: List<SuplementoTomado> = emptyList(),
        val fila: List<Operacao> = emptyList(),
    )

    private val trava = Mutex()
    private var dono: String? = null
    private var fila: List<Operacao> = emptyList()
    private val _dados = MutableStateFlow(Dados())
    val dados: StateFlow<Dados> = _dados.asStateFlow()

    /** Le a copia do aparelho (rapido, sem internet). Troca de conta zera o que estava em memoria. */
    suspend fun abrir() = trava.withLock { garantirDono() }

    /** Envia a fila e le o servidor. Lanca excecao sem internet (o que ja estava continua valendo). */
    suspend fun sincronizar() = trava.withLock {
        val uid = garantirDono() ?: return@withLock
        enviarFila(uid)
        val suplementos = remoto.suplementos()
        val tomados = remoto.tomados()
        // O que ainda esta na fila (enviado depois que o servidor respondeu) vale por cima.
        val base = Copia(suplementos, tomados)
        val atual = fila.fold(base) { c, op -> aplicar(c, op) }
        publicar(uid, atual, atualizado = true)
    }

    suspend fun salvar(s: Suplemento) = mudar(Operacao.Salvar(s.copy(nome = s.nome.trim())))

    suspend fun apagar(id: String) = mudar(Operacao.Apagar(id))

    /** Marca (ou desmarca) o suplemento como tomado no dia "aaaa-mm-dd". */
    suspend fun marcar(suplementoId: String, data: String, tomado: Boolean) =
        mudar(if (tomado) Operacao.Marcar(SuplementoTomado(suplementoId, data, agora())) else Operacao.Desmarcar(suplementoId, data))

    private suspend fun mudar(op: Operacao) {
        trava.withLock {
            val uid = garantirDono() ?: return
            fila = fila + op
            val atual = aplicar(Copia(_dados.value.suplementos, _dados.value.tomados), op)
            publicar(uid, atual, atualizado = _dados.value.atualizado)
            try {
                enviarFila(uid)
                publicar(uid, atual, atualizado = _dados.value.atualizado)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                aoFicarPendente()
            }
        }
    }

    /** Envia em ordem; para no primeiro erro (o resto fica para a proxima). */
    private suspend fun enviarFila(uid: String) {
        while (fila.isNotEmpty()) {
            when (val op = fila.first()) {
                is Operacao.Salvar -> remoto.salvar(op.s)
                is Operacao.Apagar -> remoto.apagar(op.id)
                is Operacao.Marcar -> remoto.marcar(op.t)
                is Operacao.Desmarcar -> remoto.desmarcar(op.suplementoId, op.data)
            }
            fila = fila.drop(1)
            guardar(uid, Copia(_dados.value.suplementos, _dados.value.tomados, fila))
        }
    }

    private suspend fun garantirDono(): String? {
        val uid = usuarioId()
        if (uid == null) {
            dono = null
            fila = emptyList()
            _dados.value = Dados()
            return null
        }
        if (uid != dono) {
            val copia = lerCopia(uid) ?: Copia()
            dono = uid
            fila = copia.fila
            _dados.value = Dados(copia.suplementos, copia.tomados, fila.size)
        }
        return uid
    }

    private suspend fun publicar(uid: String, c: Copia, atualizado: Boolean) {
        val ordenados = c.suplementos.sortedWith(compareBy<Suplemento>({ it.arquivadoEm != null }, { it.horario ?: "99" }, { it.nome.lowercase() }))
        _dados.value = Dados(ordenados, c.tomados, fila.size, atualizado)
        guardar(uid, Copia(ordenados, c.tomados, fila))
    }

    private suspend fun guardar(uid: String, c: Copia) {
        val texto = json.encodeToString(Copia.serializer(), c)
        withContext(Dispatchers.IO) { banco.treinoQueries.salvarCache(uid, CHAVE, texto, agora()) }
    }

    private suspend fun lerCopia(uid: String): Copia? {
        val linha = withContext(Dispatchers.IO) { banco.treinoQueries.lerCache(uid, CHAVE).executeAsOneOrNull() } ?: return null
        return runCatching { json.decodeFromString(Copia.serializer(), linha.json) }.getOrNull()
    }

    private companion object {
        const val CHAVE = "suplementos_v1"
        val json = Json { ignoreUnknownKeys = true }

        fun aplicar(c: Copia, op: Operacao): Copia = when (op) {
            is Operacao.Salvar -> c.copy(suplementos = c.suplementos.filter { it.id != op.s.id } + op.s)
            is Operacao.Apagar -> c.copy(
                suplementos = c.suplementos.filter { it.id != op.id },
                tomados = c.tomados.filter { it.suplementoId != op.id },
            )
            is Operacao.Marcar -> c.copy(tomados = c.tomados.filterNot { it.suplementoId == op.t.suplementoId && it.data == op.t.data } + op.t)
            is Operacao.Desmarcar -> c.copy(tomados = c.tomados.filterNot { it.suplementoId == op.suplementoId && it.data == op.data })
        }
    }
}

/** [SuplementoRemoto] no Supabase (tabelas suplemento e suplemento_tomado, com RLS). */
class SupabaseSuplementoRemoto(private val supabase: SupabaseClient) : SuplementoRemoto {

    private val usuarioId: String
        get() = supabase.auth.currentUserOrNull()?.id ?: error("Sem usuário logado")

    override suspend fun suplementos(): List<Suplemento> =
        supabase.from("suplemento").select(Columns.list(COLUNAS)).decodeList<SuplementoDto>().map { it.dominio() }

    /** Em paginas: o servidor devolve no maximo 1000 linhas por consulta. */
    override suspend fun tomados(): List<SuplementoTomado> {
        val todos = mutableListOf<SuplementoTomado>()
        var de = 0L
        while (true) {
            val pagina = supabase.from("suplemento_tomado")
                .select(Columns.list("suplemento_id", "data")) {
                    order("data", Order.ASCENDING)
                    order("suplemento_id", Order.ASCENDING)
                    range(de, de + PAGINA - 1)
                }
                .decodeList<TomadoDto>()
            pagina.mapTo(todos) { SuplementoTomado(it.suplementoId, it.data) }
            if (pagina.size < PAGINA) return todos
            de += PAGINA
        }
    }

    override suspend fun salvar(s: Suplemento) {
        supabase.from("suplemento").upsert(SuplementoDto.de(s, usuarioId))
    }

    override suspend fun apagar(id: String) {
        supabase.from("suplemento").delete { filter { eq("id", id) } }
    }

    override suspend fun marcar(t: SuplementoTomado) {
        supabase.from("suplemento_tomado").upsert(TomadoDto(t.suplementoId, usuarioId, t.data))
    }

    override suspend fun desmarcar(suplementoId: String, data: String) {
        supabase.from("suplemento_tomado").delete {
            filter {
                eq("suplemento_id", suplementoId)
                eq("data", data)
            }
        }
    }

    private companion object {
        const val PAGINA = 1000L
        val COLUNAS = listOf(
            "id", "nome", "dose", "unidade", "frequencia", "dias_semana", "horario", "lembrete",
            "quantidade_pote", "pote_aberto_em", "inicio", "arquivado_em",
        )
    }
}

@Serializable
internal data class SuplementoDto(
    val id: String,
    @SerialName("usuario_id") val usuarioId: String? = null,
    val nome: String,
    val dose: Double?,
    val unidade: String,
    val frequencia: String,
    @SerialName("dias_semana") val diasSemana: List<Int>,
    val horario: String?,
    val lembrete: Boolean,
    @SerialName("quantidade_pote") val quantidadePote: Double?,
    @SerialName("pote_aberto_em") val poteAbertoEm: String?,
    val inicio: String,
    @SerialName("arquivado_em") val arquivadoEm: String?,
) {
    fun dominio() = Suplemento(
        id = id,
        nome = nome,
        dose = dose,
        unidade = unidade,
        frequencia = FrequenciaSuplemento.de(frequencia),
        diasSemana = diasSemana.filter { it in 1..7 }.toSet(),
        // O Postgres devolve "07:30:00".
        horario = horario?.take(5),
        lembrete = lembrete,
        quantidadePote = quantidadePote,
        poteAbertoEm = poteAbertoEm,
        inicio = inicio,
        arquivadoEm = arquivadoEm,
    )

    companion object {
        fun de(s: Suplemento, usuarioId: String) = SuplementoDto(
            s.id, usuarioId, s.nome, s.dose, s.unidade, s.frequencia.chave,
            if (s.frequencia == FrequenciaSuplemento.DIAS) s.diasSemana.sorted() else emptyList(),
            s.horario, s.lembrete, s.quantidadePote, s.poteAbertoEm, s.inicio, s.arquivadoEm,
        )
    }
}

@Serializable
internal data class TomadoDto(
    @SerialName("suplemento_id") val suplementoId: String,
    @SerialName("usuario_id") val usuarioId: String? = null,
    val data: String,
)
