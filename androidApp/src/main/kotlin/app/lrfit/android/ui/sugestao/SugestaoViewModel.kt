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
import kotlin.random.Random

data class SugestaoUi(
    /** Tipo de dia escolhido; nulo com [personalizado] ou antes da escolha. */
    val tipo: TipoDia? = null,
    /** "Escolher músculos": a usuaria marca os musculos do dia. */
    val personalizado: Boolean = false,
    val musculos: List<String> = emptyList(),
    val quantidade: Int = Sugestao.QUANTIDADE_PADRAO,
    val itens: List<ItemTreino> = emptyList(),
    val escolhendoExercicio: Boolean = false,
    /** Treino funcional: exercicios funcionais variados, sem escolher musculos. */
    val funcional: Boolean = false,
    /** Muda a cada "Sugerir de novo" no funcional, para vir outra combinacao. */
    val semente: Int = 0,
) {
    val algumaEscolha: Boolean get() = tipo != null || personalizado || funcional
    val nome: String get() = tipo?.nome ?: if (funcional) "Funcional" else "Treino livre"
}

/** RF02 — Monta o treino pelo tipo do dia e deixa editar antes de iniciar. */
class SugestaoViewModel : ViewModel() {

    private val _ui = MutableStateFlow(SugestaoUi())
    val ui: StateFlow<SugestaoUi> = _ui.asStateFlow()

    /** "Treino funcional" do Inicio: ja chega com a lista montada. */
    fun escolherFuncional(dados: DadosTreino) = gerar(dados) {
        SugestaoUi(
            tipo = dados.catalogo.tiposDia.firstOrNull { t -> t.funcional },
            funcional = true,
            semente = Random.nextInt(),
        )
    }

    /** "Treinar por tipo de dia": sai do modo funcional se tinha ficado nele. */
    fun abrirPorTipo() = _ui.update { if (it.funcional) SugestaoUi() else it }

    fun escolherTipo(tipo: TipoDia, dados: DadosTreino) =
        gerar(dados) { it.copy(tipo = tipo, personalizado = false, musculos = tipo.musculos) }

    fun escolherPersonalizado(dados: DadosTreino) =
        gerar(dados) { it.copy(tipo = null, personalizado = true, musculos = if (it.personalizado) it.musculos else emptyList()) }

    fun alternarMusculo(id: String, dados: DadosTreino) =
        gerar(dados) { it.copy(musculos = if (id in it.musculos) it.musculos - id else it.musculos + id) }

    fun alterarQuantidade(delta: Int, dados: DadosTreino) =
        gerar(dados) { it.copy(quantidade = (it.quantidade + delta).coerceIn(Sugestao.MINIMO, Sugestao.MAXIMO)) }

    /** Sugere de novo, desfazendo as edicoes da lista. */
    fun refazer(dados: DadosTreino) = gerar(dados) { if (it.funcional) it.copy(semente = Random.nextInt()) else it }

    fun mover(indice: Int, delta: Int) = _ui.update { u ->
        val destino = indice + delta
        if (destino !in u.itens.indices) return@update u
        u.copy(itens = u.itens.toMutableList().apply { add(destino, removeAt(indice)) })
    }

    fun remover(indice: Int) = _ui.update { it.copy(itens = it.itens.filterIndexed { i, _ -> i != indice }) }

    fun abrirEscolha(aberta: Boolean) = _ui.update { it.copy(escolhendoExercicio = aberta) }

    fun adicionar(exercicioId: String, dados: DadosTreino) = _ui.update { u ->
        val exercicio = dados.catalogo.exercicios[exercicioId]
        val item = if (u.funcional && exercicio?.funcional == true) Sugestao.itemFuncional(exercicio, dados.historico)
        else dados.ficha?.treinos.orEmpty().flatMap { it.itens }.firstOrNull { it.exercicioId == exercicioId }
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
            itens = if (u.funcional) Sugestao.montarFuncional(dados.catalogo.exercicios.values, dados.historico, u.quantidade, u.semente)
            else if (u.musculos.isEmpty()) emptyList()
            else Sugestao.montar(u.musculos, dados.catalogo.exercicios.values, dados.ficha, dados.historico, u.quantidade),
        )
    }
}
