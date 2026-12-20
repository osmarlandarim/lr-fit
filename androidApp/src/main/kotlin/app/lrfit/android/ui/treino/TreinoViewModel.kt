package app.lrfit.android.ui.treino

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.shared.domain.Agenda
import app.lrfit.shared.domain.CorrecaoSeries
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.domain.TipoDia
import app.lrfit.shared.treino.Catalogo
import app.lrfit.shared.treino.TreinoRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Dados usados por todas as telas de treino (do Supabase ou, sem internet, da copia no aparelho). */
data class DadosTreino(
    val catalogo: Catalogo,
    val ficha: Ficha?,
    val historico: List<Sessao>,
    /** Ficha ativa e arquivadas, para os ciclos de treino. */
    val fichas: List<app.lrfit.shared.domain.FichaResumo> = emptyList(),
    val sessaoAberta: Sessao?,
    val descansoPadraoS: Int,
    /** Sem internet: ficha e historico sao a copia salva no aparelho. */
    val offline: Boolean = false,
    val copiaDeMillis: Long? = null,
) {
    val treinoDoDia: Agenda.Sugestao? by lazy {
        Agenda.treinoDoDia(
            treinos = ficha?.treinos.orEmpty(),
            diaSemana = LocalDate.now().dayOfWeek.value,
            ultimoTreinoId = historico.firstOrNull { it.treinoId != null }?.treinoId,
        )
    }
}

sealed interface Rota {
    data object Inicio : Rota
    data object EditarFicha : Rota
    /** Ver um treino da ficha sem iniciar. */
    data class VerTreino(val treinoId: String) : Rota
    /** RF01 — Revisao da ficha lida do PDF. */
    data class ImportarFicha(val voltar: Rota) : Rota
    /** RF02 — Treino montado pelo tipo do dia. */
    data object MontarTreino : Rota
    data object Sessao : Rota
    data object Historico : Rota
    /** Um treino do historico; [voltar] = tela de onde veio. */
    data class DetalheSessao(val sessaoId: String, val voltar: Rota) : Rota
    /** RF08 — Corrigir as series de um treino ja feito. */
    data class CorrigirSeries(val sessaoId: String, val voltar: Rota) : Rota
    /** Evolucao geral (exercicioId nulo) ou de um exercicio. */
    data class Evolucao(val exercicioId: String?, val voltar: Rota) : Rota
    data object Perfil : Rota
    data object EditarPerfil : Rota
    data class Medidas(val voltar: Rota) : Rota
    /** Novo registro (medidaId nulo) ou edicao. */
    data class RegistrarMedida(val medidaId: String?, val voltar: Rota) : Rota
    /** RF15 — Fotos de progresso, novas fotos de um dia e comparacao entre duas datas. */
    data class FotosProgresso(val voltar: Rota) : Rota
    data class NovasFotos(val voltar: Rota) : Rota
    data class CompararDatas(val voltar: Rota) : Rota
    data object MeusExercicios : Rota
    data class EditarExercicio(val exercicioId: String) : Rota
    data object PainelAdmin : Rota
    data class Suplementos(val voltar: Rota) : Rota
}

/** Abas da barra inferior. */
enum class Aba { INICIO, HISTORICO, EVOLUCAO, PERFIL }

/** Aba da rota, ou nulo para telas de detalhe (sem a barra inferior). */
val Rota.aba: Aba?
    get() = when (this) {
        Rota.Inicio -> Aba.INICIO
        Rota.Historico -> Aba.HISTORICO
        is Rota.Evolucao -> Aba.EVOLUCAO.takeIf { exercicioId == null && voltar == Rota.Inicio }
        Rota.Perfil -> Aba.PERFIL
        else -> null
    }

data class TreinoUiState(
    val carregando: Boolean = true,
    val dados: DadosTreino? = null,
    val erro: String? = null,
    val rota: Rota = Rota.Inicio,
    /** Mudancas do treino ainda nao enviadas ao Supabase. */
    val pendentes: Long = 0,
    /** RF08 — Dialogo de data e duracao de um treino ja feito, quando aberto. */
    val ajusteHorario: AjusteHorarioUi? = null,
    /** RF08 — Correcao das series sendo salva / erro ao salvar. */
    val salvandoSeries: Boolean = false,
    val erroSeries: String? = null,
    /** RF08 — Confirmacao de exclusao de um treino, quando aberta. */
    val exclusaoSessao: ExclusaoSessaoUi? = null,
)

data class ExclusaoSessaoUi(
    val sessaoId: String,
    /** Tela para onde volta depois de excluir. */
    val voltar: Rota,
    val series: Int,
    val excluindo: Boolean = false,
    val erro: String? = null,
)

data class AjusteHorarioUi(
    val sessaoId: String,
    val inicioMillis: Long,
    val duracaoMillis: Long,
    val salvando: Boolean = false,
    val erro: String? = null,
)

/** Carrega os dados de treino e controla a navegacao entre as telas do app logado. */
class TreinoViewModel(private val repositorio: TreinoRepositorio) : ViewModel() {

    private val _ui = MutableStateFlow(TreinoUiState())
    val ui: StateFlow<TreinoUiState> = _ui.asStateFlow()

    private var usuarioId: String? = null

    /** Chamado quando a usuaria loga: carrega os dados dela (e limpa os de outra conta). */
    fun usuarioLogado(id: String) {
        if (id == usuarioId) return
        usuarioId = id
        _ui.value = TreinoUiState()
        pendentesJob?.cancel()
        pendentesJob = viewModelScope.launch {
            repositorio.pendentes().collect { n -> _ui.update { it.copy(pendentes = n) } }
        }
        recarregar()
    }

    private var pendentesJob: Job? = null

    /** RF02 — Salva os musculos escolhidos como tipo de dia da usuaria; [aoTerminar] recebe o tipo ou o erro. */
    fun criarTipoDia(nome: String, musculos: List<String>, aoTerminar: (Result<TipoDia>) -> Unit) {
        viewModelScope.launch {
            val r = try {
                Result.success(repositorio.criarTipoDia(nome, musculos))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (r.isSuccess) recarregar()
            aoTerminar(r)
        }
    }

    /** RF02 — Apaga um tipo de dia da usuaria. */
    fun excluirTipoDia(id: String, aoTerminar: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val r = try {
                Result.success(repositorio.excluirTipoDia(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (r.isSuccess) recarregar()
            aoTerminar(r)
        }
    }

    fun recarregar() {
        _ui.update { it.copy(carregando = true, erro = null) }
        viewModelScope.launch {
            try {
                val c = repositorio.carregar()
                val dados = DadosTreino(
                    catalogo = c.catalogo,
                    ficha = c.ficha,
                    historico = c.historico,
                    fichas = c.fichas,
                    sessaoAberta = c.sessaoAberta,
                    descansoPadraoS = c.descansoPadraoS,
                    offline = c.offline,
                    copiaDeMillis = c.copiaDeMillis,
                )
                _ui.update { it.copy(carregando = false, dados = dados) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(carregando = false, erro = mensagemErro(e)) }
            }
        }
    }

    fun irPara(rota: Rota) = _ui.update { it.copy(rota = rota) }

    /** Exercicio criado pela usuaria passa a aparecer nas buscas sem recarregar tudo. */
    fun adicionarAoCatalogo(exercicio: app.lrfit.shared.domain.Exercicio) = _ui.update { s ->
        val dados = s.dados ?: return@update s
        val catalogo = dados.catalogo.copy(exercicios = dados.catalogo.exercicios + (exercicio.id to exercicio))
        s.copy(dados = dados.copy(catalogo = catalogo))
    }

    /** Ficha salva fora do editor (exercicio incluido durante o treino): Inicio e relogio ja veem. */
    fun trocarFicha(ficha: app.lrfit.shared.domain.Ficha) = _ui.update { s ->
        s.copy(dados = s.dados?.copy(ficha = ficha))
    }

    /** Exercicio apagado (nunca usado) sai do catalogo em memoria. */
    fun removerDoCatalogo(id: String) = _ui.update { s ->
        val dados = s.dados ?: return@update s
        s.copy(dados = dados.copy(catalogo = dados.catalogo.copy(exercicios = dados.catalogo.exercicios - id)))
    }

    // --- RF08: data e duracao de um treino ja feito ---------------------------------------

    fun abrirAjusteHorario(sessaoId: String, inicioMillis: Long, duracaoMillis: Long) =
        _ui.update { it.copy(ajusteHorario = AjusteHorarioUi(sessaoId, inicioMillis, duracaoMillis)) }

    fun fecharAjusteHorario() = _ui.update { it.copy(ajusteHorario = null) }

    fun salvarAjusteHorario(inicioMillis: Long, fimMillis: Long) {
        val ajuste = _ui.value.ajusteHorario ?: return
        _ui.update { it.copy(ajusteHorario = ajuste.copy(salvando = true, erro = null)) }
        viewModelScope.launch {
            try {
                repositorio.ajustarHorarioSessao(ajuste.sessaoId, inicioMillis, fimMillis)
                _ui.update { it.copy(ajusteHorario = null) }
                recarregar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { s -> s.copy(ajusteHorario = s.ajusteHorario?.copy(salvando = false, erro = mensagemErro(e))) }
            }
        }
    }

    // --- RF08: corrigir as series de um treino ja feito ---------------------------------

    fun abrirCorrecaoSeries(sessaoId: String, voltar: Rota) =
        _ui.update { it.copy(rota = Rota.CorrigirSeries(sessaoId, voltar), salvandoSeries = false, erroSeries = null) }

    /** Salva e volta para [voltar]; sem nenhuma mudanca, so volta. */
    fun salvarCorrecaoSeries(sessao: Sessao, corrigidas: List<Serie>, voltar: Rota) {
        val dados = _ui.value.dados ?: return
        val prontas = CorrecaoSeries.preparar(sessao, corrigidas, dados.historico)
        if (CorrecaoSeries.mudancas(sessao.series, prontas).vazia) {
            irPara(voltar)
            return
        }
        _ui.update { it.copy(salvandoSeries = true, erroSeries = null) }
        viewModelScope.launch {
            try {
                repositorio.corrigirSeries(sessao.id, sessao.series, prontas)
                _ui.update { it.copy(salvandoSeries = false, rota = voltar) }
                recarregar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(salvandoSeries = false, erroSeries = mensagemErro(e)) }
            }
        }
    }

    // --- RF08: excluir um treino ja feito ------------------------------------------------

    fun pedirExclusaoSessao(sessaoId: String, series: Int, voltar: Rota) =
        _ui.update { it.copy(exclusaoSessao = ExclusaoSessaoUi(sessaoId, voltar, series)) }

    fun cancelarExclusaoSessao() = _ui.update { it.copy(exclusaoSessao = null) }

    fun confirmarExclusaoSessao() {
        val pedido = _ui.value.exclusaoSessao ?: return
        _ui.update { it.copy(exclusaoSessao = pedido.copy(excluindo = true, erro = null)) }
        viewModelScope.launch {
            try {
                repositorio.excluirSessao(pedido.sessaoId)
                // Tira da memoria ja, para a tela de detalhe nao piscar o treino excluido.
                _ui.update { s ->
                    s.copy(
                        exclusaoSessao = null,
                        rota = pedido.voltar,
                        dados = s.dados?.let { d -> d.copy(historico = d.historico.filter { it.id != pedido.sessaoId }) },
                    )
                }
                recarregar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { s -> s.copy(exclusaoSessao = s.exclusaoSessao?.copy(excluindo = false, erro = mensagemErro(e))) }
            }
        }
    }

    /** Volta ao inicio e recarrega (depois de salvar a ficha ou terminar um treino). */
    fun voltarAoInicio(recarregar: Boolean) {
        _ui.update { it.copy(rota = Rota.Inicio) }
        if (recarregar) recarregar()
    }

    companion object {
        fun fabrica(repositorio: TreinoRepositorio): ViewModelProvider.Factory = viewModelFactory {
            initializer { TreinoViewModel(repositorio) }
        }
    }
}

/** Mensagem curta para erros de rede/servidor nas telas de treino. */
internal fun mensagemErro(e: Throwable): String =
    if (e is io.github.jan.supabase.exceptions.HttpRequestException || e is java.io.IOException) {
        "Sem conexão com a internet. Verifique e tente de novo."
    } else {
        "Não foi possível falar com o servidor. Tente de novo."
    }
