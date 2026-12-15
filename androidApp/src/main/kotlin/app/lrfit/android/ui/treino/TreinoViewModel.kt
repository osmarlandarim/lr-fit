package app.lrfit.android.ui.treino

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.shared.domain.Agenda
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.treino.Catalogo
import app.lrfit.shared.treino.TreinoRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Dados carregados do Supabase e usados por todas as telas de treino. */
data class DadosTreino(
    val catalogo: Catalogo,
    val ficha: Ficha?,
    val historico: List<Sessao>,
    val sessaoAberta: Sessao?,
    val descansoPadraoS: Int,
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
    data object Sessao : Rota
}

data class TreinoUiState(
    val carregando: Boolean = true,
    val dados: DadosTreino? = null,
    val erro: String? = null,
    val rota: Rota = Rota.Inicio,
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
        recarregar()
    }

    fun recarregar() {
        _ui.update { it.copy(carregando = true, erro = null) }
        viewModelScope.launch {
            try {
                val catalogo = async { repositorio.catalogo() }
                val ficha = async { repositorio.fichaAtiva() }
                val historico = async { repositorio.historico() }
                val aberta = async { repositorio.sessaoAberta() }
                val descanso = async { repositorio.descansoPadraoS() }
                val dados = DadosTreino(catalogo.await(), ficha.await(), historico.await(), aberta.await(), descanso.await())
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
