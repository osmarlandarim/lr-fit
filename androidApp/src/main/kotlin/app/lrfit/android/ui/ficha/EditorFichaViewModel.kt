package app.lrfit.android.ui.ficha

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.treino.mensagemErro
import app.lrfit.shared.domain.CadastroExercicio
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Modalidade
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.domain.Funcional
import app.lrfit.shared.domain.trocadoPor
import app.lrfit.shared.treino.TreinoRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorFichaUi(
    val ficha: Ficha = Ficha(nome = ""),
    val treinoAtual: Int = 0,
    /** Tela de escolha de exercicio aberta para o treino atual. */
    val escolhendoExercicio: Boolean = false,
    /** Exercicio do treino atual sendo trocado (indice); o escolhido entra na mesma posicao. */
    val trocandoItem: Int? = null,
    /** Formulario de novo exercicio aberto (quando nao achou no catalogo). */
    val novoExercicio: NovoExercicioUi? = null,
    val salvando: Boolean = false,
    val erro: String? = null,
    /** Houve alteracao desde que o editor abriu (para avisar ao sair sem salvar). */
    val alterada: Boolean = false,
    /** Ficha como estava salva ao abrir (nula = ficha nova). */
    val original: Ficha? = null,
    /** Abriu com as alteracoes de uma vez em que o app fechou sem salvar. */
    val recuperado: Boolean = false,
) {
    /** Chave do rascunho: uma por ficha (outra ficha importada nao recebe o rascunho da anterior). */
    val chaveRascunho: String get() = chaveRascunhoFicha(original?.id)
}

fun chaveRascunhoFicha(fichaId: String?) = "ficha:" + (fichaId ?: "nova")

data class NovoExercicioUi(
    val nome: String = "",
    val musculoPrincipal: String? = null,
    val secundarios: Set<String> = emptySet(),
    val equipamento: Equipamento = Equipamento.HALTER,
    val incrementoTexto: String = Formatos.numero(CadastroExercicio.incrementoPadrao(Equipamento.HALTER)),
    /** RF16 — Como fazer (opcional). */
    val descricao: String = "",
    /** Como anotar as series: carga e reps, so reps ou tempo. */
    val medida: TipoMedida = TipoMedida.CARGA_REPS,
    /** Aparece no filtro "Funcional". */
    val funcional: Boolean = false,
    /** Foto ja salva no Storage (null = sem foto ou removida). */
    val fotoAtual: String? = null,
    /** Foto escolhida agora, arquivo no aparelho ainda nao enviado. */
    val fotoNova: String? = null,
    val salvando: Boolean = false,
    val erro: String? = null,
) {
    companion object
}

/** Troca o equipamento e, se o incremento ainda era o sugerido, sugere o do novo equipamento. */
fun NovoExercicioUi.comEquipamento(equipamento: Equipamento): NovoExercicioUi {
    val sugeridoAntes = Formatos.numero(CadastroExercicio.incrementoPadrao(this.equipamento))
    return copy(
        equipamento = equipamento,
        incrementoTexto = if (incrementoTexto == sugeridoAntes) {
            Formatos.numero(CadastroExercicio.incrementoPadrao(equipamento))
        } else incrementoTexto,
    )
}

/** Formulario a partir de um exercicio existente (edicao). */
fun NovoExercicioUi.Companion.de(e: Exercicio) = NovoExercicioUi(
    nome = e.nome,
    medida = e.medida,
    funcional = e.funcional,
    musculoPrincipal = e.musculoPrincipal,
    secundarios = e.musculosSecundarios.toSet(),
    equipamento = e.equipamento,
    incrementoTexto = Formatos.numero(e.incrementoKg),
    descricao = e.descricao.orEmpty(),
    fotoAtual = e.fotoPath,
)

/** RF01 (montagem manual) — cria ou edita a ficha ativa. */
class EditorFichaViewModel(
    private val repositorio: TreinoRepositorio,
    private val fotos: FotosAparelho,
) : ViewModel() {

    private val _ui = MutableStateFlow(EditorFichaUi())
    val ui: StateFlow<EditorFichaUi> = _ui.asStateFlow()

    /** Abre o editor com a ficha atual, ou com uma ficha nova so com o treino A (os demais entram por "+ Treino"). */
    fun abrir(fichaAtual: Ficha?, rascunho: Ficha? = null) {
        val ficha = fichaAtual ?: Ficha(nome = "Minha ficha", treinos = listOf(Treino(nome = "A")))
        val recuperada = rascunho?.takeIf { it != ficha && it.id == fichaAtual?.id }
        _ui.value = EditorFichaUi(
            ficha = recuperada ?: ficha,
            original = fichaAtual,
            alterada = recuperada != null,
            recuperado = recuperada != null,
        )
    }

    /** Descarta as alteracoes recuperadas e volta a ficha como esta salva. */
    fun descartarRascunho() = abrir(_ui.value.original)

    fun alterarNomeFicha(nome: String) = editarFicha { it.copy(nome = nome) }

    /** Ciclo de treino: inicio ("2026-12-18"; nulo = dia em que a ficha foi criada). */
    fun alterarInicioCiclo(inicio: String?) = editarFicha { it.copy(inicio = inicio) }

    /** Ciclo de treino: duracao em semanas (vazio = sem duracao). */
    fun alterarSemanasCiclo(texto: String) = editarFicha { it.copy(semanas = texto.toIntOrNull()?.coerceIn(1, 52)) }

    fun selecionarTreino(indice: Int) = _ui.update { it.copy(treinoAtual = indice) }

    fun adicionarTreino() {
        val treinos = _ui.value.ficha.treinos
        val nome = proximoNome(treinos.map { it.nome })
        editarFicha { it.copy(treinos = it.treinos + Treino(nome = nome)) }
        _ui.update { it.copy(treinoAtual = treinos.size) }
    }

    fun removerTreinoAtual() {
        val atual = _ui.value.treinoAtual
        editarFicha { f -> f.copy(treinos = f.treinos.filterIndexed { i, _ -> i != atual }) }
        _ui.update { it.copy(treinoAtual = (atual - 1).coerceAtLeast(0)) }
    }

    fun alterarNomeTreino(nome: String) = editarTreino { it.copy(nome = nome) }

    fun alternarDia(dia: Int) = editarTreino {
        it.copy(diasSemana = if (dia in it.diasSemana) it.diasSemana - dia else it.diasSemana + dia)
    }

    fun abrirEscolhaExercicio(aberta: Boolean) = _ui.update { it.copy(escolhendoExercicio = aberta) }

    fun abrirTrocaItem(indice: Int?) = _ui.update { it.copy(trocandoItem = indice) }

    /**
     * Troca o exercicio [indice] do treino atual por [novo], na mesma posicao, mantendo a
     * prescricao quando os dois sao anotados do mesmo jeito ([ItemTreino.trocadoPor]).
     */
    fun trocarItem(indice: Int, novo: Exercicio, antigo: Exercicio?) {
        editarTreino { t ->
            t.copy(itens = t.itens.mapIndexed { i, item ->
                if (i != indice) item else item.trocadoPor(novo.id, Funcional.medida(antigo) == Funcional.medida(novo), ItemTreino(novo.id))
            })
        }
        _ui.update { it.copy(trocandoItem = null) }
    }

    fun adicionarExercicio(exercicioId: String) {
        editarTreino { it.copy(itens = it.itens + ItemTreino(exercicioId)) }
        _ui.update { it.copy(escolhendoExercicio = false) }
    }

    // --- Novo exercicio (nao encontrado no catalogo) ----------------------------------

    /** Abre o formulario ja com o texto buscado e o musculo filtrado. */
    fun abrirNovoExercicio(nome: String, musculo: String?) = _ui.update {
        it.copy(novoExercicio = NovoExercicioUi(nome = CadastroExercicio.normalizarNome(nome), musculoPrincipal = musculo))
    }

    fun fecharNovoExercicio() = _ui.update { it.copy(novoExercicio = null) }

    fun editarNovoExercicio(transformar: (NovoExercicioUi) -> NovoExercicioUi) = _ui.update { s ->
        s.copy(novoExercicio = s.novoExercicio?.let { transformar(it).copy(erro = null) })
    }

    /** Troca o equipamento e, se o incremento ainda era o sugerido, sugere o do novo equipamento. */
    fun alterarEquipamento(equipamento: Equipamento) = editarNovoExercicio { it.comEquipamento(equipamento) }

    /**
     * Grava o exercicio na conta da usuaria e coloca no treino atual.
     * [aoCriar] avisa o app para incluir o exercicio no catalogo em memoria.
     */
    fun salvarNovoExercicio(existentes: Collection<Exercicio>, aoCriar: (Exercicio) -> Unit) {
        val n = _ui.value.novoExercicio ?: return
        val incremento = Formatos.lerNumero(n.incrementoTexto)
        val erro = CadastroExercicio.validar(n.nome, n.musculoPrincipal, incremento, existentes)
        if (erro != null) {
            _ui.update { s -> s.copy(novoExercicio = s.novoExercicio?.copy(erro = erro)) }
            return
        }
        _ui.update { s -> s.copy(novoExercicio = n.copy(salvando = true, erro = null)) }
        viewModelScope.launch {
            try {
                val criado = criarExercicioProprio(repositorio, fotos, n, incremento!!)
                aoCriar(criado)
                val troca = _ui.value.trocandoItem
                if (troca != null) {
                    trocarItem(troca, criado, existentes.firstOrNull { it.id == _ui.value.ficha.treinos.getOrNull(_ui.value.treinoAtual)?.itens?.getOrNull(troca)?.exercicioId })
                } else {
                    editarTreino { it.copy(itens = it.itens + ItemTreino(criado.id)) }
                }
                _ui.update { it.copy(novoExercicio = null, escolhendoExercicio = false, trocandoItem = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { s -> s.copy(novoExercicio = s.novoExercicio?.copy(salvando = false, erro = mensagemErro(e))) }
            }
        }
    }


    fun alterarItem(indice: Int, transformar: (ItemTreino) -> ItemTreino) = editarTreino { t ->
        t.copy(itens = t.itens.mapIndexed { i, item -> if (i == indice) transformar(item) else item })
    }

    fun removerItem(indice: Int) = editarTreino { t -> t.copy(itens = t.itens.filterIndexed { i, _ -> i != indice }) }

    fun moverItem(indice: Int, delta: Int) = editarTreino { t ->
        val destino = indice + delta
        if (destino !in t.itens.indices) return@editarTreino t
        val itens = t.itens.toMutableList()
        itens.add(destino, itens.removeAt(indice))
        t.copy(itens = itens)
    }

    /** Valida e salva. Chama [aoSalvar] quando der certo. */
    fun salvar(aoSalvar: () -> Unit) {
        val ficha = _ui.value.ficha
        val erro = validar(ficha)
        if (erro != null) {
            _ui.update { it.copy(erro = erro) }
            return
        }
        _ui.update { it.copy(salvando = true, erro = null) }
        viewModelScope.launch {
            try {
                repositorio.salvarFicha(ficha)
                _ui.update { it.copy(salvando = false, alterada = false) }
                aoSalvar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(salvando = false, erro = mensagemErro(e)) }
            }
        }
    }

    private fun editarFicha(transformar: (Ficha) -> Ficha) =
        _ui.update { it.copy(ficha = transformar(it.ficha), alterada = true, erro = null) }

    private fun editarTreino(transformar: (Treino) -> Treino) = editarFicha { f ->
        val atual = _ui.value.treinoAtual
        f.copy(treinos = f.treinos.mapIndexed { i, t -> if (i == atual) transformar(t) else t })
    }

    companion object {
        /** Proxima letra livre: A, B, C... */
        fun proximoNome(usados: List<String>): String =
            ('A'..'Z').map { it.toString() }.firstOrNull { l -> usados.none { it.trim().equals(l, true) } } ?: "Novo"

        fun validar(ficha: Ficha): String? = when {
            ficha.nome.isBlank() -> "Dê um nome para a ficha."
            ficha.treinos.isEmpty() -> "Adicione pelo menos um treino."
            ficha.treinos.any { it.nome.isBlank() } -> "Todo treino precisa de um nome."
            ficha.treinos.any { it.itens.isEmpty() } ->
                "O treino ${ficha.treinos.first { it.itens.isEmpty() }.nome} está sem exercícios."
            ficha.treinos.any { t -> t.itens.any { it.series !in 1..20 } } -> "O número de séries deve ficar entre 1 e 20."
            else -> null
        }

        fun fabrica(repositorio: TreinoRepositorio, fotos: FotosAparelho): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditorFichaViewModel(repositorio, fotos) }
        }
    }
}

/**
 * Grava o exercicio proprio do formulario [n] na conta da usuaria (usado no editor da ficha e
 * no treino em andamento). A foto, se escolhida, vai depois; se falhar, fica sem foto.
 */
internal suspend fun criarExercicioProprio(
    repositorio: TreinoRepositorio,
    fotos: FotosAparelho?,
    n: NovoExercicioUi,
    incremento: Double,
): Exercicio {
    val criado = repositorio.criarExercicio(
        Exercicio(
            id = "",
            nome = CadastroExercicio.normalizarNome(n.nome),
            musculoPrincipal = n.musculoPrincipal!!,
            musculosSecundarios = n.secundarios.filter { it != n.musculoPrincipal },
            equipamento = n.equipamento,
            incrementoKg = incremento,
            descricao = n.descricao.trim().ifBlank { null },
            medida = n.medida,
            modalidade = if (n.funcional) Modalidade.FUNCIONAL else Modalidade.MUSCULACAO,
        ),
    )
    val arquivo = n.fotoNova ?: return criado
    if (fotos == null) return criado
    return try {
        val comFoto = criado.copy(fotoPath = fotos.enviar(criado.id, arquivo))
        repositorio.atualizarExercicio(comFoto)
        comFoto
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        criado
    }
}
