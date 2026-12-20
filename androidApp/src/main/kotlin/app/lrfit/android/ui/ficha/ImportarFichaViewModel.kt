package app.lrfit.android.ui.ficha

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.android.ui.treino.mensagemErro
import app.lrfit.shared.domain.CadastroExercicio
import app.lrfit.shared.domain.CasamentoExercicio
import app.lrfit.shared.domain.CasamentoExercicio.Tipo
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.ItemImportado
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.LeitorFichaPdf
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.treino.Catalogo
import app.lrfit.shared.treino.TreinoRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Um exercicio do PDF e o que o app vai usar no lugar dele. */
data class ItemRevisao(
    val importado: ItemImportado,
    /**
     * IGUAL: exercicio ja existe (ou a usuaria escolheu); PARECIDO: sugestao para conferir;
     * NOVO: sera criado na conta dela com [musculo] e [equipamento].
     */
    val tipo: Tipo,
    val exercicioId: String?,
    val musculo: String?,
    val equipamento: Equipamento,
)

data class TreinoRevisao(
    val nome: String,
    val titulo: String?,
    val itens: List<ItemRevisao>,
    /** Dias da semana do PDF (vao para a agenda). */
    val diasSemana: Set<Int> = emptySet(),
)

data class ImportarFichaUi(
    val lendo: Boolean = false,
    /** Erro ao ler o PDF (a tela mostra e volta). */
    val erroLeitura: String? = null,
    val nomeFicha: String = "",
    val treinos: List<TreinoRevisao> = emptyList(),
    val treinoAtual: Int = 0,
    /** Item cujo exercicio esta sendo trocado na lista do catalogo. */
    val trocando: Int? = null,
    /** Item novo com musculo/equipamento sendo escolhidos. */
    val ajustandoNovo: Int? = null,
    val salvando: Boolean = false,
    val erro: String? = null,
    /** O PDF nao tinha texto: os exercicios vieram do reconhecimento da imagem (conferir com atencao). */
    val escaneado: Boolean = false,
)

/** RF01 — Importa a ficha do PDF da treinadora: le no aparelho, liga aos exercicios e salva. */
class ImportarFichaViewModel(private val repositorio: TreinoRepositorio) : ViewModel() {

    private val _ui = MutableStateFlow(ImportarFichaUi())
    val ui: StateFlow<ImportarFichaUi> = _ui.asStateFlow()

    private var leitura: Job? = null

    /** Exercicios ja criados numa tentativa anterior de salvar (evita duplicar ao tentar de novo). */
    private val criados = mutableMapOf<String, String>()

    /** O PDF lido, para guardar no Storage depois de salvar a ficha. */
    private var pdf: ByteArray? = null

    /** [nomeArquivo]: nome original, quando o PDF veio de outro app (ja copiado para o cache). */
    fun ler(contexto: Context, uri: Uri, catalogo: Catalogo, nomeArquivo: String? = null) {
        leitura?.cancel()
        criados.clear()
        _ui.value = ImportarFichaUi(lendo = true)
        leitura = viewModelScope.launch {
            try {
                val leitura = LeitorPdfAparelho.ler(contexto, uri)
                pdf = leitura.bytes
                val ficha = LeitorFichaPdf.ler(leitura.linhas)
                if (ficha.treinos.isEmpty()) {
                    _ui.value = ImportarFichaUi(
                        erroLeitura = (if (leitura.escaneado) "Este PDF é uma imagem (escaneado) e não encontrei os exercícios nas letras reconhecidas. " else "Não encontrei os exercícios neste PDF. ") +
                            "A importação lê fichas com as colunas Exercício, Séries e Repetições ou com a prescrição \"3 × 8–12\" ao lado do exercício.",
                    )
                    return@launch
                }
                val ativos = catalogo.exercicios.values.filter { !it.arquivado }
                _ui.value = ImportarFichaUi(
                    escaneado = leitura.escaneado,
                    nomeFicha = ficha.nome ?: (nomeArquivo ?: LeitorPdfAparelho.nomeArquivo(contexto, uri))?.removeSuffix(".pdf")?.take(60) ?: "Ficha do PDF",
                    treinos = ficha.treinos.map { t ->
                        TreinoRevisao(
                            nome = t.nome,
                            titulo = t.titulo,
                            diasSemana = t.diasSemana,
                            itens = t.itens.map { item ->
                                val r = CasamentoExercicio.sugerir(item.nome, ativos, catalogo.apelidos)
                                ItemRevisao(item, r.tipo, r.exercicioId, r.musculoSugerido, r.equipamentoSugerido)
                            },
                        )
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: LeitorPdfAparelho.PdfInvalido) {
                _ui.value = ImportarFichaUi(erroLeitura = e.message)
            } catch (e: Exception) {
                _ui.value = ImportarFichaUi(erroLeitura = "Não foi possível ler este PDF.")
            }
        }
    }

    fun alterarNome(nome: String) = _ui.update { it.copy(nomeFicha = nome.take(60), erro = null) }

    fun selecionarTreino(i: Int) = _ui.update { it.copy(treinoAtual = i) }

    fun abrirTroca(indice: Int?) = _ui.update { it.copy(trocando = indice) }

    fun abrirAjusteNovo(indice: Int?) = _ui.update { it.copy(ajustandoNovo = indice) }

    /** Usa um exercicio do catalogo (escolhido pela usuaria: vira IGUAL). */
    fun usarExercicio(indice: Int, exercicioId: String) {
        editarItem(indice) { it.copy(tipo = Tipo.IGUAL, exercicioId = exercicioId) }
        _ui.update { it.copy(trocando = null) }
    }

    /** Confirma a sugestao parecida. */
    fun confirmar(indice: Int) = editarItem(indice) { it.copy(tipo = Tipo.IGUAL) }

    /** Cria um exercicio novo com o nome do PDF (ou o digitado na busca). */
    fun marcarNovo(indice: Int, nome: String? = null, musculo: String? = null) {
        editarItem(indice) { item ->
            item.copy(
                tipo = Tipo.NOVO,
                exercicioId = null,
                importado = if (nome.isNullOrBlank()) item.importado else item.importado.copy(nome = CadastroExercicio.normalizarNome(nome)),
                musculo = musculo ?: item.musculo,
            )
        }
        _ui.update { it.copy(trocando = null, ajustandoNovo = indice) }
    }

    fun ajustarNovo(indice: Int, musculo: String?, equipamento: Equipamento) {
        editarItem(indice) { it.copy(musculo = musculo, equipamento = equipamento) }
        _ui.update { it.copy(ajustandoNovo = null) }
    }

    fun removerItem(indice: Int) = editarTreino { t -> t.copy(itens = t.itens.filterIndexed { i, _ -> i != indice }) }

    fun removerTreinoAtual() {
        val atual = _ui.value.treinoAtual
        _ui.update { s ->
            s.copy(treinos = s.treinos.filterIndexed { i, _ -> i != atual }, treinoAtual = (atual - 1).coerceAtLeast(0), erro = null)
        }
    }

    /**
     * Cria os exercicios novos, lembra as associacoes e salva a ficha como a nova ativa
     * (a atual e arquivada, com o historico preservado).
     */
    fun salvar(catalogo: Catalogo, aoCriar: (Exercicio) -> Unit, aoSalvar: () -> Unit) {
        val s = _ui.value
        val erro = validar(s)
        if (erro != null) {
            _ui.update { it.copy(erro = erro) }
            return
        }
        _ui.update { it.copy(salvando = true, erro = null) }
        viewModelScope.launch {
            try {
                // 1. Exercicios novos (um por nome, mesmo que apareca em mais de um treino).
                val ids = mutableMapOf<String, String>()
                for (item in s.treinos.flatMap { it.itens }) {
                    if (item.tipo != Tipo.NOVO) continue
                    val chave = CasamentoExercicio.chave(item.importado.nome)
                    if (chave in ids) continue
                    val existente = criados[chave]
                    if (existente != null) {
                        ids[chave] = existente
                        continue
                    }
                    val criado = repositorio.criarExercicio(
                        Exercicio(
                            id = "",
                            nome = CadastroExercicio.normalizarNome(item.importado.nome),
                            musculoPrincipal = item.musculo!!,
                            equipamento = item.equipamento,
                            incrementoKg = CadastroExercicio.incrementoPadrao(item.equipamento),
                        ),
                    )
                    criados[chave] = criado.id
                    ids[chave] = criado.id
                    aoCriar(criado)
                }

                fun idDe(item: ItemRevisao) = item.exercicioId ?: ids.getValue(CasamentoExercicio.chave(item.importado.nome))

                // 2. Associacoes "nome do PDF -> exercicio" (so quando o nome e diferente).
                val apelidos = s.treinos.flatMap { it.itens }
                    .filter { it.tipo != Tipo.NOVO }
                    .associate { CasamentoExercicio.chave(it.importado.nome) to idDe(it) }
                    .filter { (chave, id) -> catalogo.exercicios[id]?.let { CasamentoExercicio.chave(it.nome) } != chave }
                    .filter { (chave, id) -> catalogo.apelidos[chave] != id }
                try {
                    repositorio.salvarApelidos(apelidos)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Nao impede a importacao; so nao lembra para a proxima.
                }

                // 3. A ficha.
                val salva = repositorio.salvarFicha(
                    Ficha(
                        nome = s.nomeFicha.trim(),
                        origem = Ficha.ORIGEM_PDF,
                        treinos = s.treinos.map { t ->
                            Treino(
                                nome = nomeTreino(t),
                                diasSemana = t.diasSemana,
                                itens = t.itens.map { item ->
                                    ItemTreino(
                                        exercicioId = idDe(item),
                                        series = item.importado.series,
                                        repsAlvo = item.importado.repsAlvo,
                                        descansoS = item.importado.descansoS,
                                        observacao = item.importado.observacao,
                                        nomeExibicao = nomeNaFicha(item, catalogo),
                                    )
                                },
                            )
                        },
                    ),
                )
                // 4. O PDF original, no Storage privado. Se falhar, a ficha fica salva sem ele.
                val arquivo = pdf
                val fichaId = salva.id
                if (arquivo != null && fichaId != null) {
                    try {
                        repositorio.guardarPdfFicha(fichaId, arquivo)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Sem internet para o arquivo: so nao da para abrir o PDF original depois.
                    }
                }
                criados.clear()
                pdf = null
                _ui.value = ImportarFichaUi()
                aoSalvar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(salvando = false, erro = mensagemErro(e)) }
            }
        }
    }

    fun limpar() {
        leitura?.cancel()
        criados.clear()
        pdf = null
        _ui.value = ImportarFichaUi()
    }

    private fun editarTreino(transformar: (TreinoRevisao) -> TreinoRevisao) = _ui.update { s ->
        s.copy(treinos = s.treinos.mapIndexed { i, t -> if (i == s.treinoAtual) transformar(t) else t }, erro = null)
    }

    private fun editarItem(indice: Int, transformar: (ItemRevisao) -> ItemRevisao) = editarTreino { t ->
        t.copy(itens = t.itens.mapIndexed { i, item -> if (i == indice) transformar(item) else item })
    }

    companion object {
        /**
         * Mantem o nome do PDF quando o exercicio ligado tem outro nome no cadastro
         * ("Hip thrust máquina" ligado a Elevação pélvica). Exercicio novo ja nasce com o nome do PDF.
         */
        fun nomeNaFicha(item: ItemRevisao, catalogo: Catalogo): String? {
            if (item.tipo == Tipo.NOVO) return null
            val nome = CadastroExercicio.normalizarNome(item.importado.nome).take(80)
            val doCadastro = item.exercicioId?.let { catalogo.exercicios[it]?.nome } ?: return nome
            return nome.takeIf { CasamentoExercicio.chave(it) != CasamentoExercicio.chave(doCadastro) }
        }

        /** "A · Quadríceps & glúteos" quando o PDF traz um titulo curto; senao so a letra. */
        fun nomeTreino(t: TreinoRevisao): String =
            t.titulo?.trim()?.takeIf { it.isNotEmpty() && it.length <= 50 }?.let { "${t.nome} · $it" } ?: t.nome

        fun validar(s: ImportarFichaUi): String? {
            val semMusculo = s.treinos.flatMap { it.itens }.firstOrNull { it.tipo == Tipo.NOVO && it.musculo == null }
            return when {
                s.nomeFicha.isBlank() -> "Dê um nome para a ficha."
                s.treinos.isEmpty() -> "Nenhum treino para importar."
                s.treinos.any { it.itens.isEmpty() } -> "O treino ${s.treinos.first { it.itens.isEmpty() }.nome} ficou sem exercícios."
                semMusculo != null -> "Escolha o músculo de \"${semMusculo.importado.nome}\" (exercício novo)."
                else -> null
            }
        }

        fun fabrica(repositorio: TreinoRepositorio): ViewModelProvider.Factory = viewModelFactory {
            initializer { ImportarFichaViewModel(repositorio) }
        }
    }
}
