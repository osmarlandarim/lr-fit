package app.lrfit.android.ui.sugestao

import androidx.lifecycle.ViewModel
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.Sugestao
import app.lrfit.shared.domain.TipoDia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SugestaoUi(
    /** Tipo de dia escolhido; nulo com [personalizado] ou antes da escolha. */
    val tipo: TipoDia? = null,
    /** "Escolher músculos": a usuaria marca os musculos do dia. */
    val personalizado: Boolean = false,
    val musculos: List<String> = emptyList(),
    val quantidade: Int = Sugestao.QUANTIDADE_PADRAO,
    val itens: List<ItemTreino> = emptyList(),
    val escolhendoExercicio: Boolean = false,
) {
    val algumaEscolha: Boolean get() = tipo != null || personalizado
    val nome: String get() = tipo?.nome ?: "Treino livre"
}

/** RF02 — Monta o treino pelo tipo do dia e deixa editar antes de iniciar. */
class SugestaoViewModel : ViewModel() {

    private val _ui = MutableStateFlow(SugestaoUi())
    val ui: StateFlow<SugestaoUi> = _ui.asStateFlow()

    fun escolherTipo(tipo: TipoDia, dados: DadosTreino) =
        gerar(dados) { it.copy(tipo = tipo, personalizado = false, musculos = tipo.musculos) }

    fun escolherPersonalizado(dados: DadosTreino) =
        gerar(dados) { it.copy(tipo = null, personalizado = true, musculos = if (it.personalizado) it.musculos else emptyList()) }

    fun alternarMusculo(id: String, dados: DadosTreino) =
        gerar(dados) { it.copy(musculos = if (id in it.musculos) it.musculos - id else it.musculos + id) }

    fun alterarQuantidade(delta: Int, dados: DadosTreino) =
        gerar(dados) { it.copy(quantidade = (it.quantidade + delta).coerceIn(Sugestao.MINIMO, Sugestao.MAXIMO)) }

    /** Sugere de novo, desfazendo as edicoes da lista. */
    fun refazer(dados: DadosTreino) = gerar(dados) { it }

    fun mover(indice: Int, delta: Int) = _ui.update { u ->
        val destino = indice + delta
        if (destino !in u.itens.indices) return@update u
        u.copy(itens = u.itens.toMutableList().apply { add(destino, removeAt(indice)) })
    }

    fun remover(indice: Int) = _ui.update { it.copy(itens = it.itens.filterIndexed { i, _ -> i != indice }) }

    fun abrirEscolha(aberta: Boolean) = _ui.update { it.copy(escolhendoExercicio = aberta) }

    fun adicionar(exercicioId: String, dados: DadosTreino) = _ui.update { u ->
        val item = dados.ficha?.treinos.orEmpty().flatMap { it.itens }.firstOrNull { it.exercicioId == exercicioId }
            ?: Sugestao.itemPeloHistorico(exercicioId, dados.historico)
        u.copy(itens = if (u.itens.any { it.exercicioId == exercicioId }) u.itens else u.itens + item, escolhendoExercicio = false)
    }

    /** Volta ao comeco (depois de iniciar o treino). */
    fun limpar() {
        _ui.value = SugestaoUi()
    }

    private fun gerar(dados: DadosTreino, mudanca: (SugestaoUi) -> SugestaoUi) = _ui.update { atual ->
        val u = mudanca(atual)
        u.copy(
            itens = if (u.musculos.isEmpty()) emptyList()
            else Sugestao.montar(u.musculos, dados.catalogo.exercicios.values, dados.ficha, dados.historico, u.quantidade),
        )
    }
}
