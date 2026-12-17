package app.lrfit.android.ui.exercicios

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.ficha.NovoExercicioUi
import app.lrfit.android.ui.ficha.de
import app.lrfit.android.ui.treino.mensagemErro
import app.lrfit.shared.domain.CadastroExercicio
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Modalidade
import app.lrfit.shared.treino.Exclusao
import app.lrfit.shared.treino.TreinoRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MeusExerciciosUi(
    /** Exercicio aberto na edicao. */
    val editandoId: String? = null,
    val form: NovoExercicioUi? = null,
    /** Resultado da ultima acao, mostrado na lista. */
    val aviso: String? = null,
)

/** RF01 — Edicao e exclusao dos exercicios criados pela usuaria. */
class MeusExerciciosViewModel(
    private val repositorio: TreinoRepositorio,
    private val fotos: FotosAparelho,
) : ViewModel() {

    private val _ui = MutableStateFlow(MeusExerciciosUi())
    val ui: StateFlow<MeusExerciciosUi> = _ui.asStateFlow()

    fun abrir(e: Exercicio) = _ui.update { it.copy(editandoId = e.id, form = NovoExercicioUi.de(e), aviso = null) }

    fun fechar() = _ui.update { it.copy(editandoId = null, form = null) }

    fun mudar(transformar: (NovoExercicioUi) -> NovoExercicioUi) = _ui.update { s ->
        s.copy(form = s.form?.let { transformar(it).copy(erro = null) })
    }

    fun limparAviso() = _ui.update { it.copy(aviso = null) }

    /** [catalogo]: todos os exercicios, para nao repetir nome. [aoSalvar] atualiza o catalogo em memoria. */
    fun salvar(catalogo: Collection<Exercicio>, aoSalvar: (Exercicio) -> Unit) {
        val id = _ui.value.editandoId ?: return
        val n = _ui.value.form ?: return
        val original = catalogo.firstOrNull { it.id == id } ?: return
        val incremento = Formatos.lerNumero(n.incrementoTexto)
        val outros = catalogo.filter { it.id != id && !it.arquivado }
        CadastroExercicio.validar(n.nome, n.musculoPrincipal, incremento, outros)?.let { erro ->
            _ui.update { s -> s.copy(form = s.form?.copy(erro = erro)) }
            return
        }
        val alterado = original.copy(
            nome = CadastroExercicio.normalizarNome(n.nome),
            musculoPrincipal = n.musculoPrincipal!!,
            musculosSecundarios = n.secundarios.filter { it != n.musculoPrincipal },
            equipamento = n.equipamento,
            incrementoKg = incremento!!,
            descricao = n.descricao.trim().ifBlank { null },
            fotoPath = n.fotoAtual,
            medida = if (original.cardio) original.medida else n.medida,
            modalidade = when {
                original.modalidade == Modalidade.CARDIO -> Modalidade.CARDIO
                n.funcional -> Modalidade.FUNCIONAL
                else -> Modalidade.MUSCULACAO
            },
        )
        executar {
            val final = n.fotoNova?.let { alterado.copy(fotoPath = fotos.enviar(id, it)) } ?: alterado
            repositorio.atualizarExercicio(final)
            original.fotoPath?.takeIf { it != final.fotoPath }?.let { fotos.apagar(it) }
            aoSalvar(final)
            "Alterações salvas."
        }
    }

    /** [aoExcluir] recebe o resultado: apagado (sai do catalogo) ou arquivado (fica no historico). */
    fun excluir(e: Exercicio, aoExcluir: (Exclusao) -> Unit) = executar {
        val resultado = repositorio.excluirExercicio(e.id)
        // Arquivado continua no historico com a foto; apagado leva a foto junto.
        if (resultado == Exclusao.APAGADO) e.fotoPath?.let { fotos.apagar(it) }
        aoExcluir(resultado)
        when (resultado) {
            Exclusao.APAGADO -> "\"${e.nome}\" foi excluído."
            Exclusao.ARQUIVADO -> "\"${e.nome}\" saiu da lista. Os treinos em que ele aparece continuam com ele."
        }
    }

    private fun executar(acao: suspend () -> String) {
        if (_ui.value.form?.salvando == true) return
        _ui.update { s -> s.copy(form = s.form?.copy(salvando = true, erro = null)) }
        viewModelScope.launch {
            try {
                val aviso = acao()
                _ui.value = MeusExerciciosUi(aviso = aviso)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { s -> s.copy(form = s.form?.copy(salvando = false, erro = mensagemErro(e))) }
            }
        }
    }

    companion object {
        fun fabrica(repositorio: TreinoRepositorio, fotos: FotosAparelho): ViewModelProvider.Factory = viewModelFactory {
            initializer { MeusExerciciosViewModel(repositorio, fotos) }
        }
    }
}
