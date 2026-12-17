package app.lrfit.android.ui.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.android.ui.treino.mensagemErro
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.shared.domain.AnguloFoto
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.domain.FotoProgresso
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.Perfil
import app.lrfit.shared.perfil.PerfilRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class PerfilUi(
    val carregando: Boolean = true,
    val dados: PerfilRepositorio.Dados? = null,
    val erro: String? = null,
    val salvando: Boolean = false,
    /** Erro ao salvar, mostrado no formulario aberto. */
    val erroAoSalvar: String? = null,
)

/** RF09 — Perfil, preferencias e medidas. */
class PerfilViewModel(private val repositorio: PerfilRepositorio) : ViewModel() {

    private val _ui = MutableStateFlow(PerfilUi())
    val ui: StateFlow<PerfilUi> = _ui.asStateFlow()

    private var usuarioId: String? = null

    fun usuarioLogado(id: String) {
        if (id == usuarioId) return
        usuarioId = id
        _ui.value = PerfilUi()
        recarregar()
    }

    fun recarregar() {
        _ui.update { it.copy(carregando = true, erro = null) }
        viewModelScope.launch {
            try {
                val dados = repositorio.carregar()
                _ui.update { it.copy(carregando = false, dados = dados) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(carregando = false, erro = mensagemErro(e)) }
            }
        }
    }

    fun limparErroAoSalvar() = _ui.update { it.copy(erroAoSalvar = null) }

    /** Valida e salva; chama [aoSalvar] com o perfil anterior quando deu certo. */
    fun salvarPerfil(perfil: Perfil, aoSalvar: (anterior: Perfil) -> Unit) {
        Corpo.validar(perfil, hoje())?.let { erro -> _ui.update { it.copy(erroAoSalvar = erro) }; return }
        gravar { dados ->
            val anterior = dados.perfil
            repositorio.salvarPerfil(dados, perfil).also { aoSalvar(anterior) }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    fun novoIdMedida(): String = Uuid.random().toString()

    fun salvarMedida(medida: Medida, aoSalvar: () -> Unit) {
        Corpo.validar(medida, hoje())?.let { erro -> _ui.update { it.copy(erroAoSalvar = erro) }; return }
        gravar { dados -> repositorio.salvarMedida(dados, medida).also { aoSalvar() } }
    }

    fun apagarMedida(id: String, aoApagar: () -> Unit) = gravar { dados ->
        repositorio.apagarMedida(dados, id).also { aoApagar() }
    }

    /**
     * RF15 — Envia as fotos novas de [data] (angulo -> arquivo ja preparado). A foto que ja existia
     * no mesmo dia e angulo e substituida e o arquivo antigo, apagado.
     */
    @OptIn(ExperimentalUuidApi::class)
    fun salvarFotos(data: String, novas: Map<AnguloFoto, String>, fotos: FotosAparelho, aoSalvar: () -> Unit) {
        if (data > hoje()) { _ui.update { it.copy(erroAoSalvar = "A data não pode ser no futuro.") }; return }
        if (novas.isEmpty()) { _ui.update { it.copy(erroAoSalvar = "Escolha pelo menos uma foto.") }; return }
        gravar { dados ->
            var atual = dados
            for ((angulo, arquivo) in novas) {
                val caminho = fotos.enviar("progresso-$data-${angulo.chave}", arquivo)
                val antiga = atual.fotos.firstOrNull { it.data == data && it.angulo == angulo }
                atual = repositorio.salvarFoto(atual, FotoProgresso(antiga?.id ?: Uuid.random().toString(), data, angulo, caminho))
                antiga?.let { fotos.apagar(it.arquivoPath) }
            }
            atual.also { aoSalvar() }
        }
    }

    fun apagarFoto(foto: FotoProgresso, fotos: FotosAparelho, aoApagar: () -> Unit) = gravar { dados ->
        repositorio.apagarFoto(dados, foto.id).also {
            fotos.apagar(foto.arquivoPath)
            aoApagar()
        }
    }

    private fun gravar(bloco: suspend (PerfilRepositorio.Dados) -> PerfilRepositorio.Dados) {
        val dados = _ui.value.dados ?: return
        if (_ui.value.salvando) return
        _ui.update { it.copy(salvando = true, erroAoSalvar = null) }
        viewModelScope.launch {
            try {
                val novos = bloco(dados)
                _ui.update { it.copy(salvando = false, dados = novos) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(salvando = false, erroAoSalvar = mensagemErro(e)) }
            }
        }
    }

    companion object {
        fun hoje(): String = LocalDate.now().toString()

        fun fabrica(repositorio: PerfilRepositorio): ViewModelProvider.Factory = viewModelFactory {
            initializer { PerfilViewModel(repositorio) }
        }
    }
}
