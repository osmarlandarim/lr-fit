package app.lrfit.android.ui.sessao

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.android.descanso.CircuitoAtivo
import app.lrfit.android.descanso.CronometroTreino
import app.lrfit.android.descanso.TreinoAtivo
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.historico.nomeSessao
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.android.ui.treino.mensagemErro
import app.lrfit.shared.domain.BaseTreino
import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.Execucao
import app.lrfit.shared.domain.Circuito
import app.lrfit.shared.domain.ConfigCircuito
import app.lrfit.shared.domain.Funcional
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.domain.Ficha
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.comExercicio
import app.lrfit.shared.domain.comTroca
import app.lrfit.shared.domain.trocadoPor
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.CadastroExercicio
import app.lrfit.android.fotos.FotosAparelho
import app.lrfit.android.ui.ficha.NovoExercicioUi
import app.lrfit.android.ui.ficha.criarExercicioProprio
import app.lrfit.shared.treino.Catalogo
import app.lrfit.shared.domain.RepetirTreino
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao
import app.lrfit.shared.domain.Sugestao
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.domain.UltimaCarga
import app.lrfit.shared.treino.TreinoRepositorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import app.lrfit.android.relogio.PonteRelogio
import app.lrfit.shared.relogio.CircuitoRelogio
import app.lrfit.shared.relogio.ComandoRelogio
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.ExercicioRelogio
import app.lrfit.shared.relogio.LoteFc
import app.lrfit.shared.relogio.SerieRelogio
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Linha de uma serie. No cardio, [pesoTexto] guarda os minutos e [repsTexto] a distancia em km;
 * no funcional por tempo, [pesoTexto] guarda os segundos; no so repeticoes, vale [repsTexto].
 */
data class SerieUi(
    val numero: Int,
    val pesoTexto: String,
    val repsTexto: String,
    /** Esta serie na ultima vez (RF04), ja formatada: "25 kg × 10" ou "20 min · 2 km". */
    val ultima: String?,
    val feita: Boolean = false,
    /** Id no banco; nulo se ainda nao foi salva. */
    val id: String? = null,
    val feitaEmMillis: Long? = null,
    val recorde: Boolean = false,
    /** Marcada como feita mas ainda nao gravada (sem internet). */
    val pendente: Boolean = false,
)

data class ExercicioUi(
    /** Exercicio da ficha. */
    val previstoId: String,
    /** Exercicio que esta sendo feito (diferente do previsto quando houve troca, RF03). */
    val executadoId: String,
    val repsAlvo: String?,
    val cargaAlvoKg: Double?,
    val descansoS: Int?,
    val observacao: String?,
    val series: List<SerieUi>,
    /** Nome do exercicio previsto como esta na ficha (RF01); nulo = nome do cadastro. */
    val nomeFicha: String? = null,
    /** Como anotar as series do exercicio feito (carga e reps, so reps, tempo, cardio). */
    val medida: TipoMedida = TipoMedida.CARGA_REPS,
    /** Identifica o cartao na lista (para arrastar e mudar a ordem). */
    val chave: String = java.util.UUID.randomUUID().toString(),
) {
    val cardio: Boolean get() = medida == TipoMedida.TEMPO_DISTANCIA

    val trocado: Boolean get() = previstoId != executadoId

    /** Como o exercicio fica guardado no plano do treino (para retomar igual). */
    fun paraPlano(): ItemTreino = ItemTreino(
        exercicioId = previstoId,
        series = series.size,
        repsAlvo = repsAlvo,
        cargaAlvoKg = cargaAlvoKg,
        descansoS = descansoS,
        observacao = observacao,
        nomeExibicao = nomeFicha,
    )

    /** Nome do que esta sendo feito: o da ficha, ou o do exercicio que entrou na troca. */
    fun nome(catalogo: Catalogo): String =
        if (!trocado && !nomeFicha.isNullOrBlank()) nomeFicha else catalogo.nomeExercicio(executadoId)

    fun nomePrevisto(catalogo: Catalogo): String = nomeFicha?.takeIf { it.isNotBlank() } ?: catalogo.nomeExercicio(previstoId)
    val concluido: Boolean get() = series.isNotEmpty() && series.all { it.feita }
}

/**
 * Serie em andamento: [indice] da serie em [ex], desde [inicioMillis]. Com [segundos], conta para
 * baixo e termina sozinha em [fimMillis]; sem, conta para cima ate tocar em Concluir.
 */
data class SerieCronometradaUi(val ex: Int, val indice: Int, val inicioMillis: Long, val segundos: Int?) {
    val fimMillis: Long? get() = segundos?.let { inicioMillis + it * 1000L }
}

data class SessaoUi(
    val sessaoId: String? = null,
    val treinoNome: String = "",
    val treinoId: String? = null,
    /** RF06: sessao anterior usada para pre-preencher (nulo = ultima vez de cada exercicio). */
    val baseSessaoId: String? = null,
    val inicioMillis: Long = 0,
    val exercicios: List<ExercicioUi> = emptyList(),
    /** Indice do exercicio aberto na tela de troca (RF03). */
    val trocando: Int? = null,
    /** Escolhendo um exercicio para incluir no treino em andamento. */
    val incluindo: Boolean = false,
    /** Aviso depois de incluir tambem na ficha (ou de nao conseguir). */
    val avisoFicha: String? = null,
    val avisoFichaErro: Boolean = false,
    /** Formulario de exercicio novo (nao achou na busca de trocar ou incluir). */
    val novoExercicio: NovoExercicioUi? = null,
    /** O exercicio novo vai tambem para a ficha (opcao marcada na tela de onde veio). */
    val novoNaFicha: Boolean = false,
    val iniciando: Boolean = false,
    val finalizando: Boolean = false,
    val erro: String? = null,
    val resumo: Execucao.Resumo? = null,
    /** RF13 — Ultima leitura de frequencia cardiaca vinda do relogio. */
    val bpm: Int? = null,
    /** Funcional, etapa 2 — Circuito (Tabata, EMOM, AMRAP) em andamento. */
    val circuito: CircuitoUi? = null,
    /** Serie cronometrada em andamento (ao fim, marca a serie e comeca o descanso). */
    val serieCronometrada: SerieCronometradaUi? = null,
) {
    val seriesFeitas: List<Serie>
        get() = exercicios.flatMap { ex -> ex.series.filter { it.feita }.mapNotNull { serieDe(ex, it) } }

    /** Serie do dominio a partir da linha da tela (nulo se o peso digitado for invalido). */
    fun serieDe(ex: ExercicioUi, s: SerieUi): Serie? {
        val base = Serie(
            exercicioId = ex.executadoId,
            numero = s.numero,
            pesoKg = 0.0,
            reps = 0,
            feitaEmMillis = s.feitaEmMillis ?: 0,
            exercicioPrevistoId = ex.previstoId.takeIf { ex.trocado },
            id = s.id,
            recorde = s.recorde,
        )
        when (ex.medida) {
            TipoMedida.TEMPO_DISTANCIA -> {
                val minutos = s.pesoTexto.trim().toIntOrNull() ?: return null
                return Cardio.serie(base, minutos, Formatos.lerNumero(s.repsTexto))
            }
            TipoMedida.TEMPO -> return Funcional.serieTempo(base, s.pesoTexto.trim().toIntOrNull() ?: return null)
            TipoMedida.REPS -> return Funcional.serieReps(base, s.repsTexto.toIntOrNull() ?: return null)
            TipoMedida.CARGA_REPS -> Unit
        }
        val peso = Formatos.lerNumero(s.pesoTexto) ?: return null
        return base.copy(pesoKg = peso, reps = s.repsTexto.toIntOrNull() ?: 0)
    }
}

/** RF04 / RF05 / RF06 — Execucao do treino, serie a serie. */
class SessaoViewModel(
    private val repositorio: TreinoRepositorio,
    /** Cronometro do treino e do descanso, compartilhado com a notificacao. */
    private val cronometro: CronometroTreino,
    /** Relogio pareado (nulo nos testes). */
    private val relogio: PonteRelogio? = null,
    private val agora: () -> Long = System::currentTimeMillis,
    /** Foto do exercicio criado no meio do treino (nulo nos testes). */
    private val fotos: FotosAparelho? = null,
    /** RF17 — Musica do celular, para a tela de musica do relogio (nulo nos testes). */
    private val musica: app.lrfit.android.musica.ControleMusica? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow(SessaoUi())
    val ui: StateFlow<SessaoUi> = _ui.asStateFlow()

    /** Treino e descanso em andamento (o mesmo estado da notificacao). */
    val treinoAtivo: StateFlow<TreinoAtivo?> = cronometro.estado

    private lateinit var dados: DadosTreino

    /** Gravacoes de series em andamento: finalizar espera todas terminarem. */
    private val gravacoes = mutableListOf<Job>()

    /** Contagem da serie cronometrada (cancelada se a serie for cancelada ou concluida antes). */
    private var esforco: Job? = null

    init {
        // Ordem, exercicios incluidos ou removidos e numero de series ficam guardados no treino:
        // se o app fechar no meio, o treino volta como estava, e nao como a ficha.
        viewModelScope.launch {
            _ui.map { s -> s.sessaoId?.let { id -> id to s.exercicios.map { it.paraPlano() } } }
                .distinctUntilChanged()
                .collect { par ->
                    val (id, plano) = par ?: return@collect
                    try {
                        repositorio.salvarPlanoSessao(id, plano)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // So o retomar fica pior; o treino segue normal.
                    }
                }
        }
        // Circuito: os bipes saem do TreinoService (tocam com a tela bloqueada). Ao encerrar pelo
        // botao, para; ao terminar o tempo, fica ate fechar, para o bipe final sair.
        viewModelScope.launch {
            _ui.map { s ->
                s.circuito?.let { c ->
                    val terminou = Circuito.posicao(c.fases, c.decorridoMs(agora())).terminou
                    if (c.encerrado && !terminou) null
                    else CircuitoAtivo(c.inicioMillis, c.pausaMs, c.pausadoEm, Circuito.avisos(c.fases))
                }
            }.distinctUntilChanged().collect { cronometro.definirCircuito(it) }
        }
        if (relogio != null) {
            // O relogio espelha a tela: cada mudanca (serie, descanso) vai para o pulso.
            if (musica != null) {
                // Com treino aberto, acompanha o player para o relogio (tambem com o celular bloqueado).
                viewModelScope.launch {
                    _ui.map { it.sessaoId != null && it.resumo == null }.distinctUntilChanged()
                        .combine(musica.ligado) { aberto, ligado -> aberto && ligado }
                        .collect { if (it) musica.observar(app.lrfit.android.musica.ControleMusica.RELOGIO) else musica.parar(app.lrfit.android.musica.ControleMusica.RELOGIO) }
                }
            }
            viewModelScope.launch {
                val semMusica = kotlinx.coroutines.flow.flowOf<app.lrfit.android.musica.MusicaTocando?>(null)
                val semOpcao = kotlinx.coroutines.flow.flowOf(false)
                combine(_ui, cronometro.estado, musica?.musica ?: semMusica, musica?.ligado ?: semOpcao) { ui, treino, m, ligado ->
                    estadoRelogio(ui, treino).let { e -> if (e.ativo) e.copy(musica = musicaRelogio(m, ligado)) else e }
                }.collect { relogio.publicar(it) }
            }
            viewModelScope.launch { relogio.comandos.collect(::aplicarDoRelogio) }
            viewModelScope.launch { relogio.batimentos.collect(::registrarBatimentos) }
        }
    }

    /** RF17 — O que a tela de musica do relogio mostra. */
    private fun musicaRelogio(m: app.lrfit.android.musica.MusicaTocando?, ligado: Boolean): app.lrfit.shared.relogio.MusicaRelogio {
        val controle = musica
        return when {
            controle == null || !ligado -> app.lrfit.shared.relogio.MusicaRelogio(
                aviso = "Ligue \u201cControle de música no treino\u201d no Perfil do celular.",
            )
            !controle.temAcesso() -> app.lrfit.shared.relogio.MusicaRelogio(
                aviso = "Libere o acesso à música no celular (Perfil \u203a Controle de música no treino).",
            )
            m == null -> app.lrfit.shared.relogio.MusicaRelogio(aviso = "Nenhuma música tocando no celular.")
            else -> app.lrfit.shared.relogio.MusicaRelogio(titulo = m.titulo, artista = m.artista, tocando = m.tocando)
        }
    }

    override fun onCleared() {
        musica?.parar(app.lrfit.android.musica.ControleMusica.RELOGIO)
        super.onCleared()
    }

    private fun estadoRelogio(ui: SessaoUi, treino: TreinoAtivo?): EstadoRelogio {
        if (ui.sessaoId == null || ui.resumo != null || ui.exercicios.isEmpty()) return EstadoRelogio()
        return EstadoRelogio(
            ativo = true,
            treinoNome = ui.treinoNome,
            inicioMillis = ui.inicioMillis,
            exercicios = ui.exercicios.map { e ->
                ExercicioRelogio(
                    nome = e.nome(dados.catalogo),
                    medida = e.medida,
                    passo = when (e.medida) {
                        TipoMedida.TEMPO -> Funcional.PASSO_S.toDouble()
                        TipoMedida.TEMPO_DISTANCIA -> 1.0
                        TipoMedida.REPS -> 0.0
                        TipoMedida.CARGA_REPS -> dados.catalogo.exercicios[e.executadoId]?.incrementoKg ?: 2.5
                    },
                    series = e.series.map { SerieRelogio(it.numero, it.pesoTexto, it.repsTexto, it.feita, it.ultima) },
                )
            },
            descansoFimMillis = treino?.descanso?.fimMillis,
            descansoTotalS = treino?.descanso?.totalS,
            proximo = treino?.descanso?.proximo,
            aviso = ui.erro,
            circuito = ui.circuito?.let { c ->
                CircuitoRelogio(
                    config = c.config,
                    participantes = c.participantes,
                    inicioMillis = c.inicioMillis + c.pausaMs,
                    pausadoEm = c.pausadoEm,
                    voltas = c.voltas,
                    encerrado = c.encerrado,
                )
            },
        )
    }

    /** RF13 — Grava os batimentos do treino aberto (lote de outro treino e ignorado). */
    private suspend fun registrarBatimentos(lote: LoteFc) {
        val ui = _ui.value
        val sessaoId = ui.sessaoId ?: return
        if (ui.resumo != null || lote.inicioSessaoMillis != ui.inicioMillis) return
        lote.amostras.lastOrNull()?.let { a -> _ui.update { it.copy(bpm = a.bpm) } }
        try {
            repositorio.registrarBatimentos(sessaoId, lote.amostras)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem gravar uma leitura, o resumo fica so um pouco menos preciso.
        }
    }

    /** Acao feita no relogio: o mesmo que tocar na tela do celular. */
    private fun aplicarDoRelogio(comando: ComandoRelogio) {
        val ui = _ui.value
        if (ui.sessaoId == null || ui.resumo != null) return
        when (comando) {
            is ComandoRelogio.Marcar -> {
                val serie = ui.exercicios.getOrNull(comando.exercicio)?.series?.getOrNull(comando.serie) ?: return
                if (serie.feita) return
                editarSerie(comando.exercicio, comando.serie) { it.copy(pesoTexto = comando.valor1, repsTexto = comando.valor2) }
                alternarFeita(comando.exercicio, comando.serie)
            }
            is ComandoRelogio.Desmarcar -> {
                val serie = ui.exercicios.getOrNull(comando.exercicio)?.series?.getOrNull(comando.serie) ?: return
                if (serie.feita) alternarFeita(comando.exercicio, comando.serie)
            }
            is ComandoRelogio.AjustarDescanso -> ajustarDescanso(comando.deltaS)
            ComandoRelogio.PularDescanso -> pularDescanso()
            ComandoRelogio.PausarCircuito -> pausarCircuito()
            ComandoRelogio.ContinuarCircuito -> continuarCircuito()
            ComandoRelogio.VoltaCircuito -> voltaDoCircuito()
            ComandoRelogio.EncerrarCircuito -> encerrarCircuito()
            ComandoRelogio.MusicaTocarPausar -> musica?.tocarOuPausar()
            ComandoRelogio.MusicaProxima -> musica?.proxima()
            ComandoRelogio.MusicaAnterior -> musica?.anterior()
        }
    }

    /** Comeca um treino da ficha. Chama [aoIniciar] quando a sessao foi criada no banco. */
    fun iniciar(treino: Treino, dados: DadosTreino, aoIniciar: () -> Unit) =
        comecar("Treino ${treino.nome}", treino.id, null, treino.itens, dados, aoIniciar)

    /** RF02 — Treino sugerido por tipo de dia: sem treino da ficha, o plano fica guardado na sessao. */
    fun iniciarSugestao(nome: String, tipoDiaId: String?, itens: List<ItemTreino>, dados: DadosTreino, aoIniciar: () -> Unit) =
        comecar(nome, null, tipoDiaId, itens, dados, aoIniciar)

    /**
     * Fazer de novo um treino do historico: os mesmos exercicios, na ordem em que foram feitos e com o
     * mesmo numero de series. Continua ligado ao treino da ficha, se ele ainda existe; o plano fica
     * guardado na sessao para retomar igual, mesmo diferente da ficha.
     */
    fun repetir(sessao: Sessao, dados: DadosTreino, aoIniciar: () -> Unit) {
        val treino = dados.ficha?.treinos?.firstOrNull { it.id == sessao.treinoId }
        val itens = RepetirTreino.itens(sessao, treino?.itens ?: sessao.plano.orEmpty())
        if (itens.isEmpty()) return
        comecar(dados.nomeSessao(sessao), treino?.id, sessao.tipoDia, itens, dados, aoIniciar, plano = itens)
    }

    private fun comecar(
        nome: String,
        treinoId: String?,
        tipoDiaId: String?,
        itens: List<ItemTreino>,
        dados: DadosTreino,
        aoIniciar: () -> Unit,
        /** Plano guardado na sessao; o treino da ficha nao precisa, a nao ser que mude a lista. */
        plano: List<ItemTreino>? = itens.takeIf { treinoId == null },
    ) {
        this.dados = dados
        _ui.value = SessaoUi(iniciando = true, treinoNome = nome)
        viewModelScope.launch {
            try {
                val sessao = repositorio.iniciarSessao(treinoId, agora(), tipoDiaId, plano)
                _ui.value = SessaoUi(
                    sessaoId = sessao.id,
                    treinoNome = nome,
                    treinoId = treinoId,
                    inicioMillis = sessao.inicioMillis,
                    exercicios = itens.map { montar(it, it.exercicioId) },
                )
                cronometro.iniciarTreino(nome, sessao.inicioMillis)
                aoIniciar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(iniciando = false, erro = mensagemErro(e)) }
            }
        }
    }

    /** Retoma a sessao que ficou aberta (app fechado no meio do treino, RF06). */
    fun retomar(aberta: Sessao, dados: DadosTreino) {
        this.dados = dados
        val treino = dados.ficha?.treinos?.firstOrNull { it.id == aberta.treinoId }
        // Plano guardado vem primeiro: um treino refeito do historico pode ser diferente da ficha.
        val planejados = aberta.plano ?: treino?.itens.orEmpty()
        // Exercicios incluidos durante o treino (fora da ficha ou do plano) tambem voltam.
        val incluidos = aberta.series.map { it.exercicioPrevistoId ?: it.exercicioId }.distinct()
            .filter { id -> planejados.none { it.exercicioId == id } }
            .map { ItemTreino(it) }
        val itens = planejados + incluidos

        val exercicios = itens.map { item ->
            val feitas = aberta.series
                .filter { (it.exercicioPrevistoId ?: it.exercicioId) == item.exercicioId }
                .sortedBy { it.numero }
            val executado = feitas.firstOrNull()?.exercicioId ?: item.exercicioId
            val base = montar(item, executado)
            val quantidade = maxOf(base.series.size, feitas.maxOfOrNull { it.numero } ?: 0)
            base.copy(
                series = (1..quantidade).map { n ->
                    val salva = feitas.firstOrNull { it.numero == n }
                    val planejada = base.series.getOrNull(n - 1) ?: novaSerie(item, executado, n)
                    if (salva == null) planejada else planejada.copy(
                        pesoTexto = textosDe(salva, base.medida).first,
                        repsTexto = textosDe(salva, base.medida).second,
                        feita = true,
                        id = salva.id,
                        feitaEmMillis = salva.feitaEmMillis,
                        recorde = salva.recorde,
                    )
                },
            )
        }
        _ui.value = SessaoUi(
            sessaoId = aberta.id,
            treinoNome = dados.nomeSessao(aberta),
            treinoId = aberta.treinoId,
            inicioMillis = aberta.inicioMillis,
            exercicios = exercicios,
        )
        cronometro.iniciarTreino(dados.nomeSessao(aberta), aberta.inicioMillis)
    }

    fun alterarPeso(ex: Int, serie: Int, texto: String) {
        // Funcional por tempo: o campo e de segundos inteiros.
        val tempo = _ui.value.exercicios[ex].medida == TipoMedida.TEMPO
        editarSerie(ex, serie) { if (it.feita) it else it.copy(pesoTexto = if (tempo) texto.filter(Char::isDigit).take(4) else texto) }
    }

    fun alterarReps(ex: Int, serie: Int, texto: String) {
        // No cardio o segundo campo e a distancia (com virgula).
        val cardio = _ui.value.exercicios[ex].cardio
        editarSerie(ex, serie) {
            if (it.feita) it
            else it.copy(repsTexto = if (cardio) texto.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6) else texto.filter(Char::isDigit).take(3))
        }
    }

    /** Botoes +/- de peso, usando o incremento do exercicio (RF04). No cardio, +/- 1 minuto; no funcional por tempo, +/- 5 s. */
    fun somarPeso(ex: Int, serie: Int, sinal: Int) {
        val exercicio = _ui.value.exercicios[ex]
        if (exercicio.medida == TipoMedida.TEMPO) {
            editarSerie(ex, serie) {
                if (it.feita) it
                else it.copy(pesoTexto = Funcional.ajustarSegundos(it.pesoTexto.trim().toIntOrNull() ?: 0, sinal).toString())
            }
            return
        }
        if (exercicio.cardio) {
            editarSerie(ex, serie) {
                if (it.feita) it
                else it.copy(pesoTexto = ((it.pesoTexto.trim().toIntOrNull() ?: 0) + sinal).coerceIn(0, Cardio.MINUTOS_MAXIMO).toString())
            }
            return
        }
        val incremento = dados.catalogo.exercicios[exercicio.executadoId]?.incrementoKg ?: 2.5
        editarSerie(ex, serie) {
            if (it.feita) it
            else it.copy(pesoTexto = Formatos.numero(Execucao.ajustarPeso(Formatos.lerNumero(it.pesoTexto) ?: 0.0, sinal * incremento)))
        }
    }

    /** +/- repeticoes; no cardio, +/- 0,1 km. */
    fun somarReps(ex: Int, serie: Int, delta: Int) {
        val cardio = _ui.value.exercicios[ex].cardio
        editarSerie(ex, serie) {
            when {
                it.feita -> it
                cardio -> it.copy(repsTexto = Formatos.numero(Cardio.ajustarDistancia(Formatos.lerNumero(it.repsTexto) ?: 0.0, delta)))
                else -> it.copy(repsTexto = Execucao.ajustarReps(it.repsTexto.toIntOrNull() ?: 0, delta).toString())
            }
        }
    }

    /** Marca a serie como feita (grava e inicia o descanso) ou desfaz a marcacao. */
    fun alternarFeita(ex: Int, indice: Int) {
        val exercicio = _ui.value.exercicios[ex]
        val serie = exercicio.series[indice]
        if (serie.feita) desmarcar(ex, indice, serie) else marcar(ex, indice, exercicio, serie)
    }

    private fun marcar(ex: Int, indice: Int, exercicio: ExercicioUi, serie: SerieUi, descanso: Boolean = true) {
        if (exercicio.cardio) return marcarCardio(ex, indice, exercicio, serie)
        if (exercicio.medida != TipoMedida.CARGA_REPS) return marcarFuncional(ex, indice, exercicio, serie, descanso)
        val peso = Formatos.lerNumero(serie.pesoTexto)
        val reps = serie.repsTexto.toIntOrNull()
        if (peso == null || reps == null) {
            _ui.update { it.copy(erro = "Confira o peso e as repetições da série ${serie.numero}.") }
            return
        }
        val momento = agora()
        val feitasDoExercicio = _ui.value.seriesFeitas.filter { it.exercicioId == exercicio.executadoId }
        val nova = Serie(
            exercicioId = exercicio.executadoId,
            numero = serie.numero,
            pesoKg = peso,
            reps = reps,
            feitaEmMillis = momento,
            exercicioPrevistoId = exercicio.previstoId.takeIf { exercicio.trocado },
        )
        val recorde = Execucao.recordes(nova, dados.historico, feitasDoExercicio).isNotEmpty()
        editarSerie(ex, indice) { it.copy(feita = true, feitaEmMillis = momento, recorde = recorde, pendente = true) }
        if (descanso) iniciarDescanso(ex, indice)
        salvar(ex, indice, nova.copy(recorde = recorde))
    }

    /** Cardio: grava tempo e distancia; sem recorde de carga e sem descanso. */
    private fun marcarCardio(ex: Int, indice: Int, exercicio: ExercicioUi, serie: SerieUi) {
        val minutos = serie.pesoTexto.trim().toIntOrNull()
        val km = serie.repsTexto.trim().takeIf { it.isNotEmpty() }?.let { Formatos.lerNumero(it) ?: -1.0 }
        Cardio.validar(minutos, km)?.let { msg ->
            _ui.update { it.copy(erro = "Série ${serie.numero}: $msg") }
            return
        }
        val momento = agora()
        val nova = Cardio.serie(
            Serie(
                exercicioId = exercicio.executadoId,
                numero = serie.numero,
                pesoKg = 0.0,
                reps = 0,
                feitaEmMillis = momento,
                exercicioPrevistoId = exercicio.previstoId.takeIf { exercicio.trocado },
            ),
            minutos!!,
            km,
        )
        editarSerie(ex, indice) { it.copy(feita = true, feitaEmMillis = momento, recorde = false, pendente = true) }
        salvar(ex, indice, nova)
    }

    /** Funcional por tempo ou so repeticoes: sem carga, entao sem recorde; com descanso. */
    private fun marcarFuncional(ex: Int, indice: Int, exercicio: ExercicioUi, serie: SerieUi, descanso: Boolean = true) {
        val tempo = exercicio.medida == TipoMedida.TEMPO
        val valor = (if (tempo) serie.pesoTexto else serie.repsTexto).trim().toIntOrNull()
        val erro = if (tempo) Funcional.validarSegundos(valor) else Funcional.validarReps(valor)
        if (erro != null) {
            _ui.update { it.copy(erro = "Série ${serie.numero}: $erro") }
            return
        }
        val momento = agora()
        val base = Serie(
            exercicioId = exercicio.executadoId,
            numero = serie.numero,
            pesoKg = 0.0,
            reps = 0,
            feitaEmMillis = momento,
            exercicioPrevistoId = exercicio.previstoId.takeIf { exercicio.trocado },
        )
        val nova = if (tempo) Funcional.serieTempo(base, valor!!) else Funcional.serieReps(base, valor!!)
        editarSerie(ex, indice) { it.copy(feita = true, feitaEmMillis = momento, recorde = false, pendente = true) }
        if (descanso) iniciarDescanso(ex, indice)
        salvar(ex, indice, nova)
    }

    private fun salvar(ex: Int, indice: Int, serie: Serie) {
        val sessaoId = _ui.value.sessaoId ?: return
        gravacoes += viewModelScope.launch {
            try {
                val id = repositorio.registrarSerie(sessaoId, serie)
                val atual = _ui.value.exercicios.getOrNull(ex)?.series?.getOrNull(indice)
                if (atual?.feita == true && atual.feitaEmMillis == serie.feitaEmMillis) {
                    editarSerie(ex, indice) { it.copy(id = id, pendente = false) }
                } else {
                    // Foi desmarcada enquanto gravava: apaga do banco.
                    repositorio.apagarSerie(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fica pendente: sera gravada de novo ao finalizar o treino.
            }
        }
    }

    private fun desmarcar(ex: Int, indice: Int, serie: SerieUi) {
        editarSerie(ex, indice) { it.copy(feita = false, id = null, feitaEmMillis = null, recorde = false, pendente = false) }
        cronometro.encerrarDescanso()
        val id = serie.id ?: return
        viewModelScope.launch {
            try {
                repositorio.apagarSerie(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Volta a marcar: o banco ainda tem a serie.
                editarSerie(ex, indice) { serie }
                _ui.update { it.copy(erro = mensagemErro(e)) }
            }
        }
    }

    fun adicionarSerie(ex: Int) = editarExercicio(ex) { e ->
        val item = ItemTreino(e.previstoId, repsAlvo = e.repsAlvo, cargaAlvoKg = e.cargaAlvoKg)
        val ultimaFeita = e.series.lastOrNull { it.feita }
        val nova = novaSerie(item, e.executadoId, e.series.size + 1).let { s ->
            // Repete o que acabou de fazer, que e o mais provavel na serie extra.
            if (ultimaFeita == null) s else s.copy(pesoTexto = ultimaFeita.pesoTexto, repsTexto = ultimaFeita.repsTexto)
        }
        e.copy(series = e.series + nova)
    }

    fun removerUltimaSerie(ex: Int) = editarExercicio(ex) { e ->
        if (e.series.size <= 1 || e.series.last().feita) e else e.copy(series = e.series.dropLast(1))
    }

    // --- Funcional, etapa 2: circuito ----------------------------------------------------

    /** Exercicios que entram no circuito: todos menos o cardio, na ordem do treino. */
    fun participantesDoCircuito(): List<Int> = _ui.value.exercicios.indices.filter { !_ui.value.exercicios[it].cardio }

    fun iniciarCircuito(config: ConfigCircuito) {
        val participantes = participantesDoCircuito()
        if (participantes.isEmpty()) return
        cronometro.encerrarDescanso()
        _ui.update {
            it.copy(
                circuito = CircuitoUi(
                    config = config,
                    participantes = participantes,
                    fases = Circuito.fases(config, participantes.size),
                    inicioMillis = agora(),
                ),
            )
        }
    }

    fun pausarCircuito() = _ui.update { s ->
        val c = s.circuito ?: return@update s
        if (c.pausadoEm != null || c.encerrado) s else s.copy(circuito = c.copy(pausadoEm = agora()))
    }

    fun continuarCircuito() = _ui.update { s ->
        val c = s.circuito ?: return@update s
        val pausa = c.pausadoEm ?: return@update s
        s.copy(circuito = c.copy(pausadoEm = null, pausaMs = c.pausaMs + (agora() - pausa)))
    }

    /** Grava uma serie para cada esforco terminado desde a ultima vez; encerra no fim do tempo. */
    fun atualizarCircuito() {
        val c = _ui.value.circuito ?: return
        if (c.encerrado) return
        val decorrido = c.decorridoMs(agora())
        val concluidos = Circuito.esforcosConcluidos(c.fases, decorrido)
        if (concluidos.size > c.registrados) {
            _ui.update { s -> s.copy(circuito = s.circuito?.copy(registrados = concluidos.size)) }
            concluidos.drop(c.registrados).forEach { i ->
                c.fases[i].exercicio?.let { p -> marcarPeloCircuito(c.participantes[p], Circuito.segundosDoEsforco(c.config)) }
            }
        }
        if (Circuito.posicao(c.fases, decorrido).terminou) {
            _ui.update { s -> s.copy(circuito = s.circuito?.copy(encerrado = true, pausadoEm = null)) }
        }
    }

    /** AMRAP: uma volta completa pela lista = uma serie de cada exercicio. */
    fun voltaDoCircuito() {
        val c = _ui.value.circuito ?: return
        if (c.encerrado || c.pausadoEm != null) return
        _ui.update { s -> s.copy(circuito = s.circuito?.copy(voltas = c.voltas + 1)) }
        c.participantes.forEach { marcarPeloCircuito(it, null) }
    }

    /** Para antes do fim: o que ja terminou fica gravado; o esforco pela metade, nao. */
    fun encerrarCircuito() {
        atualizarCircuito()
        _ui.update { s -> s.copy(circuito = s.circuito?.copy(encerrado = true, pausadoEm = null)) }
    }

    fun fecharCircuito() = _ui.update { it.copy(circuito = null) }

    /**
     * Marca a proxima serie pendente do exercicio com o que ja esta preenchido (cria uma se
     * todas estiverem feitas), sem iniciar o descanso. Exercicio por tempo: [segundos], se vier.
     */
    private fun marcarPeloCircuito(ex: Int, segundos: Int?) {
        val e = _ui.value.exercicios.getOrNull(ex) ?: return
        if (e.cardio) return
        if (e.series.none { !it.feita }) adicionarSerie(ex)
        val indice = _ui.value.exercicios[ex].series.indexOfFirst { !it.feita }
        if (segundos != null && e.medida == TipoMedida.TEMPO) editarSerie(ex, indice) { it.copy(pesoTexto = segundos.toString()) }
        val atual = _ui.value.exercicios[ex]
        marcar(ex, indice, atual, atual.series[indice], descanso = false)
    }

    // --- Ordem dos exercicios no treino ---------------------------------------------------

    /**
     * Leva o exercicio da posicao [de] para [para] (so neste treino; a ficha nao muda). Os
     * indices guardados (troca aberta, serie cronometrada) acompanham a mudanca.
     */
    fun moverExercicio(de: Int, para: Int) {
        val s = _ui.value
        if (s.circuito != null || de == para || de !in s.exercicios.indices || para !in s.exercicios.indices) return
        val lista = s.exercicios.toMutableList().apply { add(para, removeAt(de)) }
        fun novo(i: Int) = when {
            i == de -> para
            de < para && i in (de + 1)..para -> i - 1
            de > para && i in para until de -> i + 1
            else -> i
        }
        _ui.update {
            it.copy(
                exercicios = lista,
                trocando = it.trocando?.let(::novo),
                serieCronometrada = it.serieCronometrada?.let { sc -> sc.copy(ex = novo(sc.ex)) },
            )
        }
    }

    /**
     * Tira o exercicio do treino de hoje (a ficha nao muda). As series ja feitas dele sao
     * apagadas; a que ainda estiver sendo gravada e apagada quando a gravacao terminar.
     */
    fun removerExercicio(ex: Int) {
        val s = _ui.value
        val e = s.exercicios.getOrNull(ex) ?: return
        if (s.circuito != null) return
        if (s.serieCronometrada?.ex == ex) cancelarSerieCronometrada()
        fun novo(i: Int) = if (i > ex) i - 1 else i
        _ui.update {
            it.copy(
                exercicios = it.exercicios.filterIndexed { i, _ -> i != ex },
                trocando = it.trocando?.takeIf { t -> t != ex }?.let(::novo),
                serieCronometrada = it.serieCronometrada?.let { sc -> sc.copy(ex = novo(sc.ex)) },
                erro = null,
            )
        }
        val ids = e.series.filter { it.feita }.mapNotNull { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                ids.forEach { repositorio.apagarSerie(it) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (erro: Exception) {
                _ui.update { it.copy(erro = mensagemErro(erro)) }
            }
        }
    }

    // --- Serie cronometrada --------------------------------------------------------------

    /**
     * Comeca a proxima serie pendente do exercicio (cria uma se todas estiverem feitas). Com
     * [segundos], conta para baixo e, ao fim, marca a serie sozinha (bipes do TreinoService); sem,
     * conta para cima ate Concluir. Ao concluir, marca com o que esta preenchido (no exercicio
     * por tempo, os segundos feitos) e comeca o descanso.
     */
    fun cronometrarSerie(ex: Int, segundos: Int?) {
        val e = _ui.value.exercicios.getOrNull(ex) ?: return
        if (e.cardio || (segundos != null && segundos <= 0)) return
        cancelarSerieCronometrada()
        cronometro.encerrarDescanso()
        if (e.series.none { !it.feita }) adicionarSerie(ex)
        val indice = _ui.value.exercicios[ex].series.indexOfFirst { !it.feita }
        val sc = SerieCronometradaUi(ex, indice, agora(), segundos)
        _ui.update { it.copy(serieCronometrada = sc, erro = null) }
        val fim = sc.fimMillis ?: return
        cronometro.iniciarEsforco(segundos!!, e.nome(dados.catalogo))
        esforco = viewModelScope.launch {
            // Um pouco depois do fim, para o bipe longo do TreinoService sair antes do descanso.
            delay((fim - agora()).coerceAtLeast(0) + 500)
            concluirSerieCronometrada()
        }
    }

    /** Proxima serie a fazer, na ordem do treino (fora o cardio): (exercicio, serie). */
    fun proximaSerie(): Pair<Int, Int>? {
        val lista = _ui.value.exercicios
        lista.forEachIndexed { i, e ->
            if (e.cardio) return@forEachIndexed
            val s = e.series.indexOfFirst { !it.feita }
            if (s >= 0) return i to s
        }
        return null
    }

    /** Conclui agora (antes do tempo) ou quando o tempo acaba. */
    fun concluirSerieCronometrada() {
        val sc = _ui.value.serieCronometrada ?: return
        if (cronometro.estado.value == null) {
            // O treino terminou ou foi descartado durante a contagem.
            _ui.update { it.copy(serieCronometrada = null) }
            return
        }
        esforco?.cancel()
        esforco = null
        _ui.update { it.copy(serieCronometrada = null) }
        cronometro.encerrarEsforco()
        val e = _ui.value.exercicios.getOrNull(sc.ex) ?: return
        val s = e.series.getOrNull(sc.indice)?.takeIf { !it.feita } ?: return
        if (e.medida == TipoMedida.TEMPO) {
            val decorridos = ((agora() - sc.inicioMillis) / 1000).toInt()
            val feitos = (sc.segundos?.let { minOf(it, decorridos) } ?: decorridos).coerceAtLeast(1)
            editarSerie(sc.ex, sc.indice) { it.copy(pesoTexto = feitos.toString()) }
        }
        val atual = _ui.value.exercicios[sc.ex]
        marcar(sc.ex, sc.indice, atual, atual.series[sc.indice])
    }

    fun cancelarSerieCronometrada() {
        esforco?.cancel()
        esforco = null
        if (_ui.value.serieCronometrada != null) {
            _ui.update { it.copy(serieCronometrada = null) }
            cronometro.encerrarEsforco()
        }
    }

    // --- RF05: descanso -----------------------------------------------------------------

    private fun iniciarDescanso(ex: Int, indice: Int) {
        val exercicio = _ui.value.exercicios[ex]
        val segundos = exercicio.descansoS ?: dados.descansoPadraoS
        if (segundos <= 0) return
        val ultimaDoExercicio = exercicio.series.all { it.feita || it.numero == exercicio.series[indice].numero }
        // Na ultima serie, o descanso leva ao proximo exercicio.
        val proximo = if (ultimaDoExercicio) {
            _ui.value.exercicios.drop(ex + 1).firstOrNull { !it.concluido }?.nome(dados.catalogo)
        } else null
        cronometro.iniciarDescanso(segundos, proximo)
    }

    fun ajustarDescanso(deltaS: Int) = cronometro.ajustarDescanso(deltaS)

    fun pularDescanso() = cronometro.encerrarDescanso()

    // --- RF03: troca ---------------------------------------------------------------------

    fun abrirTroca(ex: Int?) = _ui.update { it.copy(trocando = ex) }

    /**
     * Troca o exercicio nesta sessao (e, com [naFicha], tambem no treino da ficha). Permitido
     * enquanto nenhuma serie dele foi feita.
     */
    fun trocar(ex: Int, novoId: String, naFicha: Boolean = false, aoSalvarFicha: (Ficha) -> Unit = {}) {
        val antes = _ui.value.exercicios.getOrNull(ex) ?: return
        if (antes.series.any { it.feita }) {
            _ui.update { it.copy(trocando = null) }
            return
        }
        editarExercicio(ex) { e ->
            if (e.series.any { it.feita }) return@editarExercicio e
            val item = ItemTreino(e.previstoId, e.series.size, e.repsAlvo, e.cargaAlvoKg.takeIf { novoId == e.previstoId }, e.descansoS, e.observacao, e.nomeFicha)
            val base = _ui.value.baseSessaoId?.let { id -> dados.historico.firstOrNull { it.id == id } }
            montar(item, novoId).let { if (base != null) aplicarBase(it, base) else it }
        }
        _ui.update { it.copy(trocando = null) }
        if (naFicha && novoId != antes.previstoId) trocarNaFicha(antes.previstoId, novoId, aoSalvarFicha)
    }

    /** O exercicio [ex] esta no treino da ficha (nao foi incluido hoje). */
    fun podeTrocarNaFicha(ex: Int): Boolean {
        val previsto = _ui.value.exercicios.getOrNull(ex)?.previstoId ?: return false
        val treinoId = _ui.value.treinoId ?: return false
        return dados.ficha?.treinos?.firstOrNull { it.id == treinoId }?.itens?.any { it.exercicioId == previsto } == true
    }

    /**
     * Na ficha, o exercicio novo entra no lugar do antigo, com as series, repeticoes e descanso
     * do antigo (se for anotado do mesmo jeito; senao, a prescricao de quando se inclui). Nome
     * da treinadora, carga alvo e observacao eram do exercicio antigo e nao vao.
     */
    private fun trocarNaFicha(antigoId: String, novoId: String, aoSalvarFicha: (Ficha) -> Unit) {
        val treinoId = _ui.value.treinoId ?: return
        val treinoNome = _ui.value.treinoNome
        val ficha = dados.ficha ?: return
        val antigo = ficha.treinos.firstOrNull { it.id == treinoId }?.itens?.firstOrNull { it.exercicioId == antigoId } ?: return
        val mesmaMedida = Funcional.medida(dados.catalogo.exercicios[antigoId]) == Funcional.medida(dados.catalogo.exercicios[novoId])
        val novo = antigo.trocadoPor(novoId, mesmaMedida, itemParaIncluir(novoId))
        val nova = ficha.comTroca(treinoId, antigoId, novo) ?: return
        gravarFicha(nova, aoSalvarFicha, "Trocado também na ficha ($treinoNome).", "trocar") {
            // Na ficha o exercicio agora e o novo: no treino de hoje ele deixa de aparecer como troca.
            _ui.update { s ->
                s.copy(exercicios = s.exercicios.map { e ->
                    if (e.previstoId == antigoId && e.executadoId == novoId) e.copy(previstoId = novoId, nomeFicha = null, observacao = null) else e
                })
            }
        }
    }

    // --- Exercicio novo (nao achou na busca de trocar ou incluir) --------------------------

    fun abrirNovoExercicio(nome: String, musculo: String?, naFicha: Boolean) = _ui.update {
        it.copy(
            novoExercicio = NovoExercicioUi(nome = CadastroExercicio.normalizarNome(nome), musculoPrincipal = musculo),
            novoNaFicha = naFicha,
        )
    }

    fun fecharNovoExercicio() = _ui.update { it.copy(novoExercicio = null) }

    fun editarNovoExercicio(transformar: (NovoExercicioUi) -> NovoExercicioUi) = _ui.update { s ->
        s.copy(novoExercicio = s.novoExercicio?.let { transformar(it).copy(erro = null) })
    }

    /**
     * Grava o exercicio na conta e ja coloca no treino: no lugar do que estava sendo trocado,
     * ou no fim (incluir). [aoCriar] poe no catalogo do app.
     */
    fun salvarNovoExercicio(aoCriar: (Exercicio) -> Unit, aoSalvarFicha: (Ficha) -> Unit) {
        val n = _ui.value.novoExercicio ?: return
        val incremento = Formatos.lerNumero(n.incrementoTexto)
        val existentes = dados.catalogo.exercicios.values.filter { !it.arquivado }
        val erro = CadastroExercicio.validar(n.nome, n.musculoPrincipal, incremento, existentes)
        if (erro != null) {
            _ui.update { s -> s.copy(novoExercicio = s.novoExercicio?.copy(erro = erro)) }
            return
        }
        _ui.update { s -> s.copy(novoExercicio = n.copy(salvando = true, erro = null)) }
        viewModelScope.launch {
            try {
                val criado = criarExercicioProprio(repositorio, fotos, n, incremento!!)
                dados = dados.copy(catalogo = dados.catalogo.copy(exercicios = dados.catalogo.exercicios + (criado.id to criado)))
                aoCriar(criado)
                val naFicha = _ui.value.novoNaFicha && !dados.offline
                _ui.update { it.copy(novoExercicio = null) }
                val troca = _ui.value.trocando
                if (troca != null) trocar(troca, criado.id, naFicha, aoSalvarFicha) else incluirExercicio(criado.id, naFicha, aoSalvarFicha)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { s -> s.copy(novoExercicio = s.novoExercicio?.copy(salvando = false, erro = mensagemErro(e))) }
            }
        }
    }

    // --- Incluir exercicio no treino em andamento ------------------------------------------

    fun abrirInclusao(abrir: Boolean) = _ui.update { it.copy(incluindo = abrir) }

    /** Entra no fim da lista, com as series e repeticoes da ultima vez em que foi feito. */
    fun incluirExercicio(exercicioId: String, naFicha: Boolean = false, aoSalvarFicha: (Ficha) -> Unit = {}) {
        val item = itemParaIncluir(exercicioId)
        _ui.update { it.copy(exercicios = it.exercicios + montar(item, exercicioId), incluindo = false, erro = null) }
        if (naFicha) incluirNaFicha(item, aoSalvarFicha)
    }

    /** Series e repeticoes da ultima vez em que foi feito, ou o padrao para a forma de anotar. */
    private fun itemParaIncluir(exercicioId: String): ItemTreino {
        val doHistorico = Sugestao.itemPeloHistorico(exercicioId, dados.historico)
        // Nunca feito: cardio e uma serie so, e o funcional por tempo nao usa o 10-12 de repeticoes.
        val semHistorico = UltimaCarga.buscar(dados.historico, exercicioId) == null
        return when {
            !semHistorico -> doHistorico
            Cardio.eh(dados.catalogo.exercicios[exercicioId]) -> doHistorico.copy(series = 1, repsAlvo = null)
            Funcional.medida(dados.catalogo.exercicios[exercicioId]) == TipoMedida.TEMPO -> doHistorico.copy(repsAlvo = null)
            else -> doHistorico
        }
    }

    /** O treino em andamento veio de um treino da ficha (so ai da para incluir na ficha). */
    fun podeIncluirNaFicha(): Boolean {
        val treinoId = _ui.value.treinoId ?: return false
        return dados.ficha?.treinos?.any { it.id == treinoId } == true
    }

    /**
     * Leva o exercicio incluido para o fim do treino na ficha, com a prescricao com que entrou
     * hoje. Se falhar (sem internet), o exercicio continua no treino de hoje.
     */
    private fun incluirNaFicha(item: ItemTreino, aoSalvarFicha: (Ficha) -> Unit) {
        val treinoId = _ui.value.treinoId ?: return
        val treinoNome = _ui.value.treinoNome
        val nova = dados.ficha?.comExercicio(treinoId, item) ?: return
        gravarFicha(nova, aoSalvarFicha, "Incluído também na ficha ($treinoNome).", "incluir")
    }

    /** Grava a ficha mudada durante o treino; se falhar, a mudanca vale so para o treino de hoje. */
    private fun gravarFicha(nova: Ficha, aoSalvarFicha: (Ficha) -> Unit, aviso: String, acao: String, depois: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val salva = repositorio.salvarFicha(nova)
                dados = dados.copy(ficha = salva)
                aoSalvarFicha(salva)
                depois()
                _ui.update { it.copy(avisoFicha = aviso, avisoFichaErro = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(avisoFicha = "Não deu para $acao na ficha: " + mensagemErro(e) + " A mudança vale só para o treino de hoje.", avisoFichaErro = true)
                }
            }
        }
    }

    fun fecharAvisoFicha() = _ui.update { it.copy(avisoFicha = null) }

    // --- RF06: treino anterior como base ------------------------------------------------

    /** Sessoes que podem servir de base para os exercicios deste treino. */
    fun opcoesDeBase(): List<BaseTreino.Opcao> {
        val ui = _ui.value
        val ids = ui.exercicios.flatMap { listOf(it.executadoId, it.previstoId) }
        return BaseTreino.opcoes(dados.historico, ui.treinoId, ids)
    }

    /**
     * Preenche as series ainda nao feitas com os valores da sessao [sessaoId]. Nulo volta ao
     * padrao: a ultima vez em que cada exercicio foi feito.
     */
    fun usarBase(sessaoId: String?) {
        val base = sessaoId?.let { id -> dados.historico.firstOrNull { it.id == id } }
        _ui.update { s ->
            s.copy(baseSessaoId = base?.id, erro = null, exercicios = s.exercicios.map { aplicarBase(it, base) })
        }
    }

    private fun aplicarBase(e: ExercicioUi, base: Sessao?): ExercicioUi {
        val daBase = base?.let { BaseTreino.doExercicio(it, e.executadoId) }
        val origem = daBase ?: UltimaCarga.buscar(dados.historico, e.executadoId)
        val cargaAlvo = e.cargaAlvoKg.takeIf { !e.trocado }
        // Sem nenhuma serie feita, repete tambem a quantidade de series da base.
        val quantidade = if (daBase != null && e.series.none { it.feita }) maxOf(e.series.size, daBase.series.size) else e.series.size
        val item = ItemTreino(e.previstoId, quantidade, e.repsAlvo, cargaAlvo)
        val series = (1..quantidade).map { n ->
            val atual = e.series.getOrNull(n - 1) ?: novaSerie(item, e.executadoId, n)
            if (atual.feita) {
                atual
            } else if (e.cardio) {
                val (minutos, km) = Cardio.preenchimento(origem, n)
                atual.copy(pesoTexto = minutos.toString(), repsTexto = km?.let(Formatos::numero).orEmpty())
            } else if (e.medida == TipoMedida.TEMPO) {
                atual.copy(pesoTexto = Funcional.segundosIniciais(origem, n, e.repsAlvo).toString(), repsTexto = "")
            } else if (e.medida == TipoMedida.REPS) {
                atual.copy(pesoTexto = "0", repsTexto = Funcional.repsIniciais(origem, n, e.repsAlvo).toString())
            } else {
                val (peso, reps) = Execucao.preenchimento(origem, n, e.repsAlvo, cargaAlvo)
                atual.copy(pesoTexto = Formatos.numero(peso), repsTexto = reps.toString())
            }
        }
        return e.copy(series = series)
    }

    fun ultimaCarga(exercicioId: String): UltimaCarga.Resultado? = UltimaCarga.buscar(dados.historico, exercicioId)

    fun limparErro() = _ui.update { it.copy(erro = null) }

    // --- Fim do treino -------------------------------------------------------------------

    /** Grava o que ficou pendente, fecha a sessao e mostra o resumo (RF06 / RF14). */
    fun finalizar() {
        val sessaoId = _ui.value.sessaoId ?: return
        cronometro.encerrarDescanso()
        _ui.update { it.copy(finalizando = true, erro = null) }
        viewModelScope.launch {
            try {
                gravacoes.toList().joinAll()
                gravacoes.clear()
                _ui.value.exercicios.forEachIndexed { ex, e ->
                    e.series.forEachIndexed { i, s ->
                        val serie = if (s.feita && s.id == null) _ui.value.serieDe(e, s) else null
                        if (serie != null) {
                            val id = repositorio.registrarSerie(sessaoId, serie)
                            editarSerie(ex, i) { it.copy(id = id, pendente = false) }
                        }
                    }
                }
                val fim = agora()
                repositorio.finalizarSessao(sessaoId, fim)
                val fc = repositorio.resumoBatimentos(sessaoId)
                val resumo = Execucao.resumo(_ui.value.seriesFeitas, _ui.value.inicioMillis, fim, dados.catalogo.exercicios)
                    .copy(fcMedia = fc?.media, fcMax = fc?.maxima)
                cronometro.encerrarTreino()
                _ui.update { it.copy(finalizando = false, resumo = resumo) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(finalizando = false, erro = mensagemErro(e)) }
            }
        }
    }

    /** Cancela o treino e apaga o que foi registrado nele. */
    fun descartar(aoDescartar: () -> Unit) {
        val sessaoId = _ui.value.sessaoId ?: return aoDescartar()
        _ui.update { it.copy(finalizando = true, erro = null) }
        viewModelScope.launch {
            try {
                repositorio.descartarSessao(sessaoId)
                cronometro.encerrarTreino()
                _ui.value = SessaoUi()
                aoDescartar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(finalizando = false, erro = mensagemErro(e)) }
            }
        }
    }

    fun encerrar() {
        cronometro.encerrarTreino()
        _ui.value = SessaoUi()
    }

    // --- Apoio ---------------------------------------------------------------------------

    private fun montar(item: ItemTreino, executadoId: String) = ExercicioUi(
        previstoId = item.exercicioId,
        executadoId = executadoId,
        repsAlvo = item.repsAlvo,
        cargaAlvoKg = item.cargaAlvoKg,
        descansoS = item.descansoS,
        observacao = item.observacao,
        nomeFicha = item.nomeExibicao,
        series = (1..item.series.coerceAtLeast(1)).map { novaSerie(item, executadoId, it) },
        medida = Funcional.medida(dados.catalogo.exercicios[executadoId]),
    )

    private fun novaSerie(item: ItemTreino, executadoId: String, numero: Int): SerieUi {
        val ultima = UltimaCarga.buscar(dados.historico, executadoId)
        // Serie desta posicao na ultima vez (ou a ultima feita), para o "Última:".
        val anterior = ultima?.series?.let { s -> s.firstOrNull { it.numero == numero } ?: s.lastOrNull() }
        when (Funcional.medida(dados.catalogo.exercicios[executadoId])) {
            TipoMedida.TEMPO_DISTANCIA -> {
                val (minutos, km) = Cardio.preenchimento(ultima, numero)
                return SerieUi(
                    numero = numero,
                    pesoTexto = minutos.toString(),
                    repsTexto = km?.let(Formatos::numero).orEmpty(),
                    ultima = anterior?.takeIf { it.duracaoS != null }?.let(Formatos::serie),
                )
            }
            TipoMedida.TEMPO -> return SerieUi(
                numero = numero,
                pesoTexto = Funcional.segundosIniciais(ultima, numero, item.repsAlvo).toString(),
                repsTexto = "",
                ultima = anterior?.takeIf { it.duracaoS != null }?.let(Formatos::serie),
            )
            TipoMedida.REPS -> return SerieUi(
                numero = numero,
                pesoTexto = "0",
                repsTexto = Funcional.repsIniciais(ultima, numero, item.repsAlvo).toString(),
                ultima = anterior?.takeIf { it.duracaoS == null }?.let(Formatos::serie),
            )
            TipoMedida.CARGA_REPS -> Unit
        }
        val cargaAlvo = item.cargaAlvoKg.takeIf { executadoId == item.exercicioId }
        val (peso, reps) = Execucao.preenchimento(ultima, numero, item.repsAlvo, cargaAlvo)
        return SerieUi(
            numero = numero,
            pesoTexto = Formatos.numero(peso),
            repsTexto = reps.toString(),
            ultima = UltimaCarga.sugestao(ultima, numero)?.let { (kg, reps) -> Formatos.cargaReps(kg, reps) },
        )
    }

    /** Textos dos dois campos para uma serie ja gravada (cardio: minutos e km; funcional por tempo: segundos). */
    private fun textosDe(s: Serie, medida: TipoMedida): Pair<String, String> {
        val duracao = s.duracaoS ?: return Formatos.numero(s.pesoKg) to s.reps.toString()
        return if (medida == TipoMedida.TEMPO) duracao.toString() to ""
        else Cardio.minutos(duracao).toString() to s.distanciaKm?.let(Formatos::numero).orEmpty()
    }

    private fun editarExercicio(ex: Int, transformar: (ExercicioUi) -> ExercicioUi) = _ui.update { s ->
        s.copy(exercicios = s.exercicios.mapIndexed { i, e -> if (i == ex) transformar(e) else e }, erro = null)
    }

    private fun editarSerie(ex: Int, serie: Int, transformar: (SerieUi) -> SerieUi) = editarExercicio(ex) { e ->
        e.copy(series = e.series.mapIndexed { i, s -> if (i == serie) transformar(s) else s })
    }

    companion object {
        fun fabrica(
            repositorio: TreinoRepositorio,
            cronometro: CronometroTreino,
            relogio: PonteRelogio,
            fotos: FotosAparelho,
            musica: app.lrfit.android.musica.ControleMusica,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SessaoViewModel(repositorio, cronometro, relogio, fotos = fotos, musica = musica) }
        }
    }
}
