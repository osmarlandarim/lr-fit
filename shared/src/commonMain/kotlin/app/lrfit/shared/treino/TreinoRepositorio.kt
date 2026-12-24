package app.lrfit.shared.treino

import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.domain.ArquivoFit
import app.lrfit.shared.domain.Batimentos
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.FichaResumo
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.Musculo
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.domain.TipoDia
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** Resultado da importacao de uma atividade de arquivo .FIT (pedal, corrida...). */
sealed interface Importacao {
    data class Nova(val sessao: Sessao, val nome: String) : Importacao
    data class JaExistia(val sessao: Sessao, val nome: String) : Importacao
    data class Recusada(val motivo: String) : Importacao
}

/** Catalogo do app mais os exercicios criados pela usuaria. */
@Serializable
data class Catalogo(
    val exercicios: Map<String, Exercicio>,
    val musculos: Map<String, Musculo>,
    /** RF02 — Tipos de dia (padrao do app + criados pela usuaria). */
    val tiposDia: List<TipoDia> = emptyList(),
    /** RF01 — Nome do PDF (chave normalizada) -> exercicio escolhido pela usuaria numa importacao. */
    val apelidos: Map<String, String> = emptyMap(),
) {
    fun nomeMusculo(id: String): String = musculos[id]?.nome ?: id
    fun nomeExercicio(id: String): String = exercicios[id]?.nome ?: "Exercício"

    /** Nome do item na ficha: o da treinadora, se houver; senao o do exercicio. */
    fun nomeItem(item: ItemTreino): String = item.nomeExibicao?.trim()?.ifEmpty { null } ?: nomeExercicio(item.exercicioId)
}

/** Tudo que as telas de treino precisam para abrir. */
data class Carregamento(
    val catalogo: Catalogo,
    val ficha: Ficha?,
    /** Ficha ativa e arquivadas, para os ciclos de treino. */
    val fichas: List<FichaResumo> = emptyList(),
    /** Sessoes finalizadas (Supabase + as do aparelho ainda nao enviadas), da mais recente para a mais antiga. */
    val historico: List<Sessao>,
    val descansoPadraoS: Int,
    /** Treino iniciado neste aparelho e ainda nao finalizado. */
    val sessaoAberta: Sessao?,
    /** Sem internet: dados vieram da copia salva no aparelho. */
    val offline: Boolean,
    /** Quando a copia usada foi atualizada (so quando [offline]). */
    val copiaDeMillis: Long? = null,
)

/**
 * O que as telas usam. O treino (sessao e series) e gravado no aparelho e enviado depois,
 * entao funciona sem internet; ficha e exercicio novo precisam de conexao.
 */
interface TreinoRepositorio {

    suspend fun carregar(): Carregamento

    /** Quantas mudancas do treino ainda nao chegaram ao Supabase. */
    fun pendentes(): Flow<Long>

    /** Precisa de internet. Devolve o exercicio com o id do banco. */
    suspend fun criarExercicio(exercicio: Exercicio): Exercicio

    /** Precisa de internet. So exercicios criados pela usuaria. */
    suspend fun atualizarExercicio(exercicio: Exercicio)

    /**
     * Precisa de internet. Apaga o exercicio se nunca foi usado; se ja esta em algum treino,
     * serie ou ficha, arquiva (sai das listas, fica no historico).
     */
    suspend fun excluirExercicio(id: String): Exclusao

    /**
     * Precisa de internet. Ficha nova (sem id) passa a ser a ativa e arquiva a anterior;
     * com id, atualiza nome, treinos e exercicios mantendo o historico das sessoes.
     */
    suspend fun salvarFicha(ficha: Ficha): Ficha

    /** Precisa de internet. RF01 — Lembra "nome do PDF (chave) -> exercicio" para as proximas importacoes. */
    suspend fun salvarApelidos(apelidos: Map<String, String>)

    /** RF01 — Guarda o PDF original da ficha no Storage (privado) e devolve o caminho. */
    suspend fun guardarPdfFicha(fichaId: String, pdf: ByteArray): String =
        throw UnsupportedOperationException("guardarPdfFicha")

    /** RF01 — Baixa o PDF original guardado da ficha. */
    suspend fun baixarPdfFicha(caminho: String): ByteArray = throw UnsupportedOperationException("baixarPdfFicha")

    /** RF02 — Tipo de dia criado pela usuaria (nome e musculos); precisa de internet. */
    suspend fun criarTipoDia(nome: String, musculos: List<String>): TipoDia =
        throw UnsupportedOperationException("criarTipoDia")

    /** RF02 — Apaga um tipo de dia da usuaria; os treinos feitos com ele ficam sem tipo. */
    suspend fun excluirTipoDia(id: String): Unit = throw UnsupportedOperationException("excluirTipoDia")

    /** [tipoDiaId] e [plano]: treino montado pela sugestao por tipo de dia (RF02), sem ficha. */
    suspend fun iniciarSessao(
        treinoId: String?,
        inicioMillis: Long,
        tipoDiaId: String? = null,
        plano: List<ItemTreino>? = null,
    ): Sessao

    /**
     * Guarda no aparelho a lista do treino em andamento (ordem, exercicios incluidos ou removidos e
     * numero de series), para retomar igual se o app fechar no meio. Nao vai para o servidor.
     */
    suspend fun salvarPlanoSessao(sessaoId: String, plano: List<ItemTreino>) {}

    /** Grava a serie no aparelho e devolve o id dela. */
    suspend fun registrarSerie(sessaoId: String, serie: Serie): String

    suspend fun apagarSerie(serieId: String)

    /** Fecha o treino; com batimentos gravados, calcula a media e a maxima (RF13). */
    suspend fun finalizarSessao(sessaoId: String, fimMillis: Long)

    /** RF13 — Leituras de frequencia cardiaca do treino em andamento (vindas do relogio). */
    suspend fun registrarBatimentos(sessaoId: String, amostras: List<AmostraFc>) {}

    /** RF13 — Media e maxima dos batimentos gravados no aparelho para o treino. */
    suspend fun resumoBatimentos(sessaoId: String): Batimentos.Resumo? = null

    /** Cancela o treino: apaga a sessao e as series dela. */
    suspend fun descartarSessao(sessaoId: String)

    /**
     * RF08 — Muda data, hora e duracao de um treino finalizado (as series andam junto).
     * Treino ainda no aparelho: vale na hora e sincroniza depois; so no Supabase: precisa de internet.
     */
    suspend fun ajustarHorarioSessao(sessaoId: String, inicioMillis: Long, fimMillis: Long)

    /**
     * RF08 — Corrige as series de um treino finalizado. [corrigidas] e a lista completa, todas
     * com id (id que nao estava em [originais] = serie incluida; id que sumiu = serie apagada).
     * Treino ainda no aparelho: vale na hora e sincroniza depois; so no Supabase: precisa de internet.
     */
    suspend fun corrigirSeries(sessaoId: String, originais: List<Serie>, corrigidas: List<Serie>)

    /**
     * RF08 — Exclui um treino finalizado com as series dele.
     * Treino ainda no aparelho: some na hora e e apagado no Supabase depois; so no Supabase: precisa de internet.
     */
    suspend fun excluirSessao(sessaoId: String)

    /**
     * Grava como treinos finalizados as atividades lidas de um arquivo .FIT. A mesma atividade
     * importada de novo devolve [Importacao.JaExistia] e nao duplica.
     */
    suspend fun importarAtividades(resumos: List<ArquivoFit.Resumo>): List<Importacao> =
        throw UnsupportedOperationException("importarAtividades")
}

/** Acesso ao Supabase. Todas as funcoes lancam excecao sem internet ou em erro do servidor. */
enum class Exclusao { APAGADO, ARQUIVADO }

interface TreinoRemoto {
    suspend fun catalogo(): Catalogo
    suspend fun criarExercicio(exercicio: Exercicio): Exercicio
    suspend fun atualizarExercicio(exercicio: Exercicio)
    /** Ha serie, ficha ou treino (inclusive arquivados) que usa o exercicio. */
    suspend fun exercicioEmUso(id: String): Boolean
    suspend fun arquivarExercicio(id: String)
    suspend fun apagarExercicio(id: String)
    suspend fun fichaAtiva(): Ficha?
    /** Todas as fichas (ativa e arquivadas), para os ciclos de treino. */
    suspend fun fichas(): List<FichaResumo> = emptyList()
    suspend fun salvarFicha(ficha: Ficha): Ficha
    suspend fun salvarApelidos(apelidos: Map<String, String>)
    suspend fun criarTipoDia(nome: String, musculos: List<String>): TipoDia =
        throw UnsupportedOperationException("criarTipoDia")
    suspend fun excluirTipoDia(id: String): Unit = throw UnsupportedOperationException("excluirTipoDia")
    suspend fun guardarPdfFicha(fichaId: String, pdf: ByteArray): String = throw UnsupportedOperationException("guardarPdfFicha")
    suspend fun baixarPdfFicha(caminho: String): ByteArray = throw UnsupportedOperationException("baixarPdfFicha")
    suspend fun historico(): List<Sessao>
    suspend fun descansoPadraoS(): Int

    /** Cria ou atualiza a sessao com o id gerado no aparelho. */
    suspend fun enviarSessao(id: String, treinoId: String?, tipoDiaId: String?, inicioMillis: Long, fimMillis: Long?)
    suspend fun apagarSessao(id: String)
    suspend fun ajustarHorarioSessao(id: String, inicioMillis: Long, fimMillis: Long)

    /** RF13 — Fonte, media e maxima da frequencia cardiaca do treino. */
    suspend fun enviarFcSessao(id: String, fonte: String, media: Int, maxima: Int) {}

    /** RF13 — Leituras de frequencia cardiaca (reenviar nao duplica). */
    suspend fun enviarAmostrasFc(sessaoId: String, amostras: List<AmostraFc>) {}

    /** Cria ou atualiza a serie com o id gerado no aparelho ([Serie.id] obrigatorio). */
    suspend fun enviarSerie(sessaoId: String, serie: Serie)
    suspend fun apagarSerie(id: String)
}
