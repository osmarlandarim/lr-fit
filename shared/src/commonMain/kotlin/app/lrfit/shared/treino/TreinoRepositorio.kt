package app.lrfit.shared.treino

import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.Musculo
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao

/** Catalogo do app mais os exercicios criados pela usuaria. */
data class Catalogo(
    val exercicios: Map<String, Exercicio>,
    val musculos: Map<String, Musculo>,
) {
    fun nomeMusculo(id: String): String = musculos[id]?.nome ?: id
    fun nomeExercicio(id: String): String = exercicios[id]?.nome ?: "Exercício"
}

/**
 * Fichas, sessoes e series da usuaria logada.
 * As funcoes lancam excecao em erro de rede ou do servidor; a tela decide a mensagem.
 */
interface TreinoRepositorio {

    suspend fun catalogo(): Catalogo

    /** Cria um exercicio so da usuaria (o id informado e ignorado) e devolve com o id do banco. */
    suspend fun criarExercicio(exercicio: Exercicio): Exercicio

    /** Ficha ativa com treinos e exercicios na ordem, ou nulo se ainda nao ha ficha. */
    suspend fun fichaAtiva(): Ficha?

    /**
     * Salva a ficha. Ficha nova (sem id) passa a ser a ativa e arquiva a anterior;
     * com id, atualiza nome, treinos e exercicios mantendo o historico das sessoes.
     */
    suspend fun salvarFicha(ficha: Ficha): Ficha

    /** Sessoes finalizadas com as series, da mais recente para a mais antiga. */
    suspend fun historico(): List<Sessao>

    /** Sessao iniciada e nao finalizada (app fechado no meio do treino), para retomar. */
    suspend fun sessaoAberta(): Sessao?

    suspend fun iniciarSessao(treinoId: String?, inicioMillis: Long): Sessao

    /** Grava a serie e devolve o id dela no banco. */
    suspend fun registrarSerie(sessaoId: String, serie: Serie): String

    suspend fun apagarSerie(serieId: String)

    suspend fun finalizarSessao(sessaoId: String, fimMillis: Long)

    /** Apaga a sessao e as series dela (treino cancelado). */
    suspend fun descartarSessao(sessaoId: String)

    /** Descanso padrao da usuaria, em segundos (RF05). */
    suspend fun descansoPadraoS(): Int
}
