package app.lrfit.shared.treino

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOne
import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.db.Serie_local
import app.lrfit.shared.db.Sessao_local
import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.domain.ArquivoFit
import app.lrfit.shared.domain.AtividadeExterna
import app.lrfit.shared.domain.Batimentos
import app.lrfit.shared.domain.CorrecaoSeries
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * [TreinoRepositorio] offline-first (requisito "Offline" da spec).
 *
 * - O treino (sessao e series) e gravado no banco do aparelho; [aoMudar] pede ao app para
 *   sincronizar, e o [Sincronizador] envia ao Supabase quando houver internet.
 * - Ficha, catalogo e historico sao lidos do Supabase e guardados numa copia local; sem
 *   internet, a tela abre com essa copia.
 */
class TreinoRepositorioOffline(
    private val remoto: TreinoRemoto,
    private val banco: BancoLrFit,
    private val usuarioId: () -> String?,
    private val aoMudar: () -> Unit,
    private val agora: () -> Long,
) : TreinoRepositorio {

    private val q get() = banco.treinoQueries

    private fun uid(): String = usuarioId() ?: error("Sem usuário logado")

    /**
     * Treinos excluidos nesta execucao do app. O Supabase pode devolver o treino num carregamento
     * que comecou antes de a exclusao chegar la, quando o aparelho ja apagou a marca local.
     */
    private val excluidas = mutableSetOf<String>()

    override suspend fun carregar(): Carregamento {
        val uid = uid()
        var offline = false
        var copiaDe: Long? = null
        val copia: CopiaRemota = try {
            coroutineScope {
                val catalogo = async { remoto.catalogo() }
                val ficha = async { remoto.fichaAtiva() }
                val fichas = async { remoto.fichas() }
                val historico = async { remoto.historico() }
                val descanso = async { remoto.descansoPadraoS() }
                CopiaRemota(catalogo.await(), ficha.await(), historico.await(), descanso.await(), fichas.await())
            }.also { salvarCopia(uid, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val salva = lerCopia(uid) ?: throw e
            offline = true
            copiaDe = salva.second
            salva.first
        }
        return local {
            limparAntigas(uid)
            Carregamento(
                catalogo = copia.catalogo,
                ficha = copia.ficha,
                fichas = copia.fichas,
                historico = juntarHistorico(
                    copia.historico.filter { it.id !in q.sessoesDescartadas(uid).executeAsList().toSet() && it.id !in excluidas },
                    sessoesFinalizadasLocais(uid),
                ),
                descansoPadraoS = copia.descansoPadraoS,
                sessaoAberta = q.sessaoAberta(uid).executeAsOneOrNull()?.let(::sessaoComSeries),
                offline = offline,
                copiaDeMillis = copiaDe,
            )
        }
    }

    override fun pendentes(): Flow<Long> {
        val uid = usuarioId() ?: return flowOf(0L)
        return q.pendentes(uid).asFlow().mapToOne(Dispatchers.IO)
    }

    override suspend fun criarExercicio(exercicio: Exercicio): Exercicio = remoto.criarExercicio(exercicio)

    override suspend fun atualizarExercicio(exercicio: Exercicio) = remoto.atualizarExercicio(exercicio)

    override suspend fun excluirExercicio(id: String): Exclusao {
        // Series ainda nao enviadas tambem contam como uso.
        val usadoNoAparelho = local { q.exercicioUsadoLocal(id).executeAsOne() > 0 }
        if (usadoNoAparelho || remoto.exercicioEmUso(id)) {
            remoto.arquivarExercicio(id)
            return Exclusao.ARQUIVADO
        }
        return try {
            remoto.apagarExercicio(id)
            Exclusao.APAGADO
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Passou a ser usado entre a consulta e a exclusao (o banco recusa): arquiva.
            remoto.arquivarExercicio(id)
            Exclusao.ARQUIVADO
        }
    }

    override suspend fun salvarFicha(ficha: Ficha): Ficha = remoto.salvarFicha(ficha)

    override suspend fun salvarApelidos(apelidos: Map<String, String>) = remoto.salvarApelidos(apelidos)

    override suspend fun guardarPdfFicha(fichaId: String, pdf: ByteArray) = remoto.guardarPdfFicha(fichaId, pdf)

    override suspend fun baixarPdfFicha(caminho: String) = remoto.baixarPdfFicha(caminho)

    override suspend fun criarTipoDia(nome: String, musculos: List<String>) = remoto.criarTipoDia(nome, musculos)

    override suspend fun excluirTipoDia(id: String) = remoto.excluirTipoDia(id)

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun iniciarSessao(treinoId: String?, inicioMillis: Long, tipoDiaId: String?, plano: List<ItemTreino>?): Sessao {
        val id = Uuid.random().toString()
        val planoJson = plano?.let { json.encodeToString(ListSerializer(ItemTreino.serializer()), it) }
        local { q.inserirSessao(id, uid(), treinoId, inicioMillis, tipoDiaId, planoJson) }
        aoMudar()
        return Sessao(id = id, inicioMillis = inicioMillis, treinoId = treinoId, tipoDia = tipoDiaId, plano = plano)
    }

    override suspend fun salvarPlanoSessao(sessaoId: String, plano: List<ItemTreino>) {
        val planoJson = json.encodeToString(ListSerializer(ItemTreino.serializer()), plano)
        local { q.atualizarPlanoSessao(planoJson, sessaoId) }
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun registrarSerie(sessaoId: String, serie: Serie): String {
        val id = Uuid.random().toString()
        local {
            q.inserirSerie(
                id, sessaoId, serie.exercicioId, serie.exercicioPrevistoId, serie.numero.toLong(),
                serie.pesoKg, serie.reps.toLong(), serie.feitaEmMillis, if (serie.recorde) 1L else 0L,
                serie.duracaoS?.toLong(), serie.distanciaKm,
            )
        }
        aoMudar()
        return id
    }

    override suspend fun apagarSerie(serieId: String) {
        local {
            val serie = q.seriePorId(serieId).executeAsOneOrNull() ?: return@local
            // Ainda nao enviada: some daqui e pronto. Ja enviada: o Sincronizador apaga no Supabase.
            if (serie.enviada == 0L) q.apagarSerie(serieId) else q.marcarSerieRemovida(serieId)
        }
        aoMudar()
    }

    override suspend fun finalizarSessao(sessaoId: String, fimMillis: Long) {
        local {
            q.transaction {
                q.finalizarSessao(fimMillis, sessaoId)
                resumoLocal(sessaoId)?.let { q.atualizarFcSessao(Batimentos.FONTE_GALAXY_WATCH, it.media.toLong(), it.maxima.toLong(), sessaoId) }
            }
        }
        aoMudar()
    }

    override suspend fun registrarBatimentos(sessaoId: String, amostras: List<AmostraFc>) {
        val validas = amostras.filter(Batimentos::valida)
        if (validas.isEmpty()) return
        local { q.transaction { validas.forEach { q.inserirAmostraFc(sessaoId, it.momentoMillis, it.bpm.toLong()) } } }
        aoMudar()
    }

    override suspend fun resumoBatimentos(sessaoId: String): Batimentos.Resumo? = local { resumoLocal(sessaoId) }

    private fun resumoLocal(sessaoId: String): Batimentos.Resumo? =
        Batimentos.resumo(q.amostrasFcDaSessao(sessaoId).executeAsList().map { AmostraFc(it.momento, it.bpm.toInt()) })

    override suspend fun descartarSessao(sessaoId: String) {
        local { q.descartarSessao(sessaoId) }
        aoMudar()
    }

    override suspend fun ajustarHorarioSessao(sessaoId: String, inicioMillis: Long, fimMillis: Long) {
        val noAparelho = local {
            val sessao = q.sessaoPorId(sessaoId).executeAsOneOrNull() ?: return@local false
            q.ajustarHorarioSessao(delta = inicioMillis - sessao.inicio, id = sessaoId, inicio = inicioMillis, fim = fimMillis)
            true
        }
        if (noAparelho) aoMudar() else remoto.ajustarHorarioSessao(sessaoId, inicioMillis, fimMillis)
    }

    override suspend fun corrigirSeries(sessaoId: String, originais: List<Serie>, corrigidas: List<Serie>) {
        val noAparelho = local {
            q.sessaoPorId(sessaoId).executeAsOneOrNull() ?: return@local false
            q.transaction {
                // No aparelho vale o que esta gravado aqui (pode ter mais que a tela viu).
                val gravadas = q.seriesDaSessao(sessaoId).executeAsList()
                val m = CorrecaoSeries.mudancas(gravadas.map { it.dominio() }, corrigidas)
                for (id in m.removidas) {
                    val enviada = gravadas.first { it.id == id }.enviada == 1L
                    if (enviada) q.marcarSerieRemovida(id) else q.apagarSerie(id)
                }
                for (s in m.alteradas) {
                    q.atualizarSerie(
                        s.numero.toLong(), s.pesoKg, s.reps.toLong(), if (s.recorde) 1L else 0L,
                        s.duracaoS?.toLong(), s.distanciaKm, s.id!!,
                    )
                }
                for (s in m.novas) {
                    q.inserirSerie(
                        s.id!!, sessaoId, s.exercicioId, s.exercicioPrevistoId, s.numero.toLong(),
                        s.pesoKg, s.reps.toLong(), s.feitaEmMillis, if (s.recorde) 1L else 0L,
                        s.duracaoS?.toLong(), s.distanciaKm,
                    )
                }
            }
            true
        }
        if (noAparelho) {
            aoMudar()
            return
        }
        // So no Supabase: os ids vem da tela, entao repetir depois de uma falha nao duplica.
        val m = CorrecaoSeries.mudancas(originais, corrigidas)
        for (s in m.novas + m.alteradas) remoto.enviarSerie(sessaoId, s)
        for (id in m.removidas) remoto.apagarSerie(id)
    }

    override suspend fun excluirSessao(sessaoId: String) {
        excluidas += sessaoId
        val noAparelho = local {
            q.sessaoPorId(sessaoId).executeAsOneOrNull() ?: return@local false
            q.descartarSessao(sessaoId)
            true
        }
        if (noAparelho) aoMudar() else remoto.apagarSessao(sessaoId)
    }

    // --- Apoio ---------------------------------------------------------------------------

    private suspend fun <T> local(bloco: () -> T): T = withContext(Dispatchers.IO) { bloco() }

    private fun sessaoComSeries(s: Sessao_local): Sessao = Sessao(
        id = s.id,
        inicioMillis = s.inicio,
        fimMillis = s.fim,
        treinoId = s.treino_id,
        tipoDia = s.tipo_dia_id,
        plano = s.plano?.let { runCatching { json.decodeFromString(ListSerializer(ItemTreino.serializer()), it) }.getOrNull() },
        series = q.seriesDaSessao(s.id).executeAsList().map { it.dominio() },
        fcMedia = s.fc_media?.toInt(),
        fcMax = s.fc_max?.toInt(),
        fonteFc = s.fonte_fc,
    )

    private fun sessoesFinalizadasLocais(uid: String): List<Sessao> =
        q.sessoesFinalizadas(uid).executeAsList().map {
            sessaoComSeries(Sessao_local(it.id, it.usuario_id, it.treino_id, it.inicio, it.fim, it.descartada, it.versao, it.versao_enviada, it.tipo_dia_id, it.plano, it.fonte_fc, it.fc_media, it.fc_max))
        }

    private fun limparAntigas(uid: String) {
        q.transaction {
            val limite = agora() - DIAS_NO_APARELHO * DIA_MS
            q.sessoesFinalizadas(uid).executeAsList()
                .filter { it.versao_enviada == it.versao && it.inicio < limite }
                .filter { s -> q.seriesDaSessao(s.id).executeAsList().all { it.enviada == 1L } }
                .filter { s -> q.amostrasFcPendentes(s.id).executeAsOne() == 0L }
                .forEach { s ->
                    q.apagarSeriesDaSessao(s.id)
                    q.apagarSessao(s.id)
                }
        }
    }

    override suspend fun importarAtividades(resumos: List<ArquivoFit.Resumo>): List<Importacao> {
        val uid = uid()
        // Catalogo e historico da copia salva; sem copia ainda, carrega do Supabase (que salva uma).
        val copia = lerCopia(uid)?.first ?: run { carregar(); lerCopia(uid)?.first }
            ?: error("Sem os dados do app para importar")
        val noHistorico = copia.historico.map { it.id }.toSet()
        var mudou = false
        val resultado = resumos.map { resumo ->
            when (val r = AtividadeExterna.sessao(resumo, uid, copia.catalogo.exercicios)) {
                is AtividadeExterna.Resultado.Recusada -> Importacao.Recusada(r.motivo)
                is AtividadeExterna.Resultado.Pronta -> {
                    val s = r.sessao
                    val gravada = local {
                        if (s.id in noHistorico || q.sessaoPorId(s.id).executeAsOneOrNull() != null) return@local false
                        q.transaction {
                            q.inserirSessao(s.id, uid, null, s.inicioMillis, null, null)
                            q.finalizarSessao(requireNotNull(s.fimMillis), s.id)
                            for (serie in s.series) {
                                q.inserirSerie(
                                    requireNotNull(serie.id), s.id, serie.exercicioId, null, serie.numero.toLong(),
                                    0.0, 0L, serie.feitaEmMillis, 0L, serie.duracaoS?.toLong(), serie.distanciaKm,
                                )
                            }
                            if (s.fonteFc != null && s.fcMedia != null && s.fcMax != null) {
                                q.atualizarFcSessao(s.fonteFc, s.fcMedia.toLong(), s.fcMax.toLong(), s.id)
                            }
                        }
                        true
                    }
                    if (gravada) {
                        mudou = true
                        Importacao.Nova(s, r.nome)
                    } else {
                        Importacao.JaExistia(s, r.nome)
                    }
                }
            }
        }
        if (mudou) aoMudar()
        return resultado
    }

    private suspend fun salvarCopia(uid: String, copia: CopiaRemota) = local {
        q.salvarCache(uid, CHAVE_COPIA, json.encodeToString(CopiaRemota.serializer(), copia), agora())
    }

    /** Copia salva e quando foi salva; nulo se nao houver ou se o formato mudou. */
    private suspend fun lerCopia(uid: String): Pair<CopiaRemota, Long>? = local {
        val linha = q.lerCache(uid, CHAVE_COPIA).executeAsOneOrNull() ?: return@local null
        runCatching { json.decodeFromString(CopiaRemota.serializer(), linha.json) }.getOrNull()?.let { it to linha.atualizado_em }
    }

    companion object {
        private const val CHAVE_COPIA = "dados_treino_v1"
        private const val DIA_MS = 86_400_000L

        /** Sessoes ja enviadas ficam no aparelho por este tempo (para abrir offline com o historico recente). */
        const val DIAS_NO_APARELHO = 30L

        private val json = Json { ignoreUnknownKeys = true }

        /** Junta o historico do Supabase com o do aparelho; a versao do aparelho prevalece. */
        fun juntarHistorico(remoto: List<Sessao>, local: List<Sessao>): List<Sessao> {
            val ids = local.map { it.id }.toSet()
            return (local + remoto.filter { it.id !in ids }).sortedByDescending { it.inicioMillis }
        }
    }
}

/** O que vem do Supabase e fica guardado no aparelho. */
@Serializable
internal data class CopiaRemota(
    val catalogo: Catalogo,
    val ficha: Ficha?,
    val historico: List<Sessao>,
    val descansoPadraoS: Int,
    val fichas: List<app.lrfit.shared.domain.FichaResumo> = emptyList(),
)

internal fun Serie_local.dominio() = Serie(
    exercicioId = exercicio_id,
    numero = numero.toInt(),
    pesoKg = peso_kg,
    reps = reps.toInt(),
    feitaEmMillis = feita_em,
    exercicioPrevistoId = exercicio_previsto_id,
    id = id,
    recorde = recorde == 1L,
    duracaoS = duracao_s?.toInt(),
    distanciaKm = distancia_km,
)
