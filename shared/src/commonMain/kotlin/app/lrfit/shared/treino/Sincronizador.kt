package app.lrfit.shared.treino

import app.lrfit.shared.db.BancoLrFit
import app.lrfit.shared.domain.AmostraFc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Envia ao Supabase o que o treino gravou no aparelho. Pode rodar quantas vezes for preciso:
 * os ids sao os mesmos dos dois lados, entao reenviar nao duplica. Lanca excecao sem internet;
 * quem chama tenta de novo depois.
 */
class Sincronizador(
    private val remoto: TreinoRemoto,
    private val banco: BancoLrFit,
    private val usuarioId: () -> String?,
) {
    private val q get() = banco.treinoQueries

    suspend fun sincronizar() {
        val uid = usuarioId() ?: return

        // 1. Sessoes primeiro: a serie no Supabase precisa da sessao.
        for (s in local { q.sessoesParaEnviar(uid).executeAsList() }) {
            if (s.descartada == 1L) {
                remoto.apagarSessao(s.id)
                local {
                    q.transaction {
                        q.apagarSeriesDaSessao(s.id)
                        q.apagarSessao(s.id)
                    }
                }
            } else {
                remoto.enviarSessao(s.id, s.treino_id, s.tipo_dia_id, s.inicio, s.fim)
                if (s.fonte_fc != null && s.fc_media != null && s.fc_max != null) {
                    remoto.enviarFcSessao(s.id, s.fonte_fc, s.fc_media.toInt(), s.fc_max.toInt())
                }
                // So marca a versao enviada: se mudou no meio do caminho, vai de novo na proxima.
                local { q.marcarSessaoEnviada(s.versao, s.id) }
            }
        }

        // 2. Series desmarcadas depois de enviadas.
        for (r in local { q.seriesParaApagar(uid).executeAsList() }) {
            remoto.apagarSerie(r.id)
            local { q.apagarSerie(r.id) }
        }

        // 3. Series novas.
        for (r in local { q.seriesParaEnviar(uid).executeAsList() }) {
            val sessao = local { q.sessaoPorId(r.sessao_id).executeAsOneOrNull() }
            // Sessao criada depois do passo 1: a serie vai na proxima rodada.
            if (sessao == null || sessao.versao_enviada == 0L) continue
            remoto.enviarSerie(r.sessao_id, r.dominio())
            val agora = local { q.seriePorId(r.id).executeAsOneOrNull() }
            if (agora == null || agora.removida == 1L) {
                // Desmarcada enquanto era enviada: apaga de novo no Supabase.
                remoto.apagarSerie(r.id)
                local { q.apagarSerie(r.id) }
            } else if (agora.dominio() != r.dominio()) {
                // Corrigida enquanto era enviada: continua pendente e vai de novo na proxima.
            } else {
                local { q.marcarSerieEnviada(r.id) }
            }
        }

        enviarBatimentos(uid)
    }

    /** 4. RF13 — Batimentos, em lotes por sessao. */
    private suspend fun enviarBatimentos(uid: String) {
        while (true) {
            val lote = local { q.amostrasFcParaEnviar(uid).executeAsList() }
            if (lote.isEmpty()) return
            for ((sessaoId, linhas) in lote.groupBy { it.sessao_id }) {
                remoto.enviarAmostrasFc(sessaoId, linhas.map { AmostraFc(it.momento, it.bpm.toInt()) })
                local { q.marcarAmostrasFcEnviadas(sessaoId, linhas.map { it.momento }) }
            }
        }
    }

    private suspend fun <T> local(bloco: () -> T): T = withContext(Dispatchers.IO) { bloco() }
}
