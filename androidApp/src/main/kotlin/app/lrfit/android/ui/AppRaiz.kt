package app.lrfit.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.R
import app.lrfit.android.ui.auth.AuthViewModel
import app.lrfit.android.ui.auth.TelaAuth
import app.lrfit.android.ui.auth.TelasAuth
import app.lrfit.android.ui.auth.acoes
import app.lrfit.android.ui.evolucao.Periodo
import app.lrfit.android.ui.exercicios.MeusExerciciosViewModel
import app.lrfit.android.ui.exercicios.TelaEditarExercicio
import app.lrfit.android.ui.exercicios.TelaMeusExercicios
import app.lrfit.android.ui.exercicios.proprios
import app.lrfit.shared.treino.Exclusao
import app.lrfit.android.ui.evolucao.TelaEvolucao
import app.lrfit.android.ui.ficha.EditorFichaViewModel
import app.lrfit.android.ui.ficha.ImportarFichaViewModel
import app.lrfit.android.ui.ficha.PdfRecebido
import android.net.Uri
import app.lrfit.android.ui.ficha.TelaImportarFicha
import app.lrfit.android.LrFitApp
import app.lrfit.shared.relogio.ProtocoloRelogio
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.lrfit.android.ui.ficha.TelaEditarFicha
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.historico.DialogoAjustarHorario
import app.lrfit.android.ui.historico.DialogoExcluirSessao
import app.lrfit.android.ui.historico.TelaCorrigirSeries
import app.lrfit.android.ui.historico.TelaDetalheSessao
import app.lrfit.android.ui.treino.mensagemErro
import app.lrfit.android.ui.historico.TelaHistorico
import app.lrfit.android.ui.inicio.AcoesInicio
import app.lrfit.android.ui.inicio.TelaInicio
import app.lrfit.android.ui.inicio.TelaVerTreino
import app.lrfit.android.ui.perfil.AcoesPerfil
import app.lrfit.android.ui.perfil.AvisoAtividades
import app.lrfit.android.ui.perfil.PerfilViewModel
import app.lrfit.android.ui.perfil.RascunhoMedida
import app.lrfit.android.ui.ficha.chaveRascunhoFicha
import app.lrfit.android.ui.perfil.TelaEditarPerfil
import app.lrfit.android.ui.perfil.TelaMedidas
import app.lrfit.android.ui.perfil.versaoCurta
import app.lrfit.android.ui.atualizacao.DialogoAtualizacao
import app.lrfit.android.ui.admin.TelaPainelAdmin
import app.lrfit.android.ui.perfil.PreferenciaMedidas
import app.lrfit.android.ui.perfil.TelaCompararDatas
import app.lrfit.android.ui.perfil.TelaNovasFotos
import app.lrfit.android.ui.perfil.TelaFotosProgresso
import app.lrfit.android.ui.perfil.ComTravaFotos
import app.lrfit.android.ui.perfil.TelaPerfil
import app.lrfit.android.ui.perfil.TelaRegistrarMedida
import app.lrfit.android.ui.sessao.SessaoViewModel
import app.lrfit.android.ui.sugestao.SugestaoViewModel
import app.lrfit.android.ui.perfil.ExportarDados
import androidx.compose.ui.platform.LocalContext
import app.lrfit.android.ui.sugestao.TelaMontarTreino
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lrfit.android.ui.sessao.TelaResumo
import app.lrfit.android.ui.sessao.caloriasDaSessaoUi
import app.lrfit.android.ui.sessao.caloriasDoTreino
import app.lrfit.android.ui.sessao.TelaSessao
import app.lrfit.android.ui.treino.Aba
import app.lrfit.android.ui.treino.Rota
import app.lrfit.android.ui.treino.TreinoViewModel
import app.lrfit.android.ui.treino.aba
import app.lrfit.shared.auth.EstadoSessao
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.domain.CampoMedida
import app.lrfit.shared.domain.Evolucao
import app.lrfit.shared.domain.LembreteMedidas
import app.lrfit.android.ui.inicio.LembreteInicio
import java.time.LocalDate
import java.time.YearMonth

/** Decide entre as telas de conta e o app, conforme a sessao. */
@Composable
fun AppRaiz(
    authViewModel: AuthViewModel,
    treinoViewModel: TreinoViewModel,
    editorViewModel: EditorFichaViewModel,
    sessaoViewModel: SessaoViewModel,
    perfilViewModel: PerfilViewModel,
    meusExerciciosViewModel: MeusExerciciosViewModel,
) {
    val sessao by authViewModel.sessao.collectAsStateWithLifecycle()
    val ui by authViewModel.ui.collectAsStateWithLifecycle()
    val logado = sessao as? EstadoSessao.Logado

    // Testadores: aviso de versao nova (a busca roda em MainActivity.onStart, inclusive antes do login).
    DialogoAtualizacao((LocalContext.current.applicationContext as LrFitApp).atualizador)

    when {
        sessao is EstadoSessao.Carregando -> Carregando()
        // O link de nova senha cria uma sessao temporaria: mostra a troca de senha antes do app.
        ui.tela == TelaAuth.NOVA_SENHA && logado != null -> TelasAuth(ui, authViewModel.acoes())
        logado != null -> {
            val contextoApp = LocalContext.current
            LaunchedEffect(logado.usuarioId) {
                Rascunhos.trocarUsuario(contextoApp, logado.usuarioId)
                treinoViewModel.usuarioLogado(logado.usuarioId)
                perfilViewModel.usuarioLogado(logado.usuarioId)
                (contextoApp.applicationContext as LrFitApp).painelAdmin.aoEntrar(logado.usuarioId, versaoCurta())
            }
            val sugestaoViewModel: SugestaoViewModel = viewModel()
            val app = LocalContext.current.applicationContext as LrFitApp
            val importarViewModel: ImportarFichaViewModel = viewModel(factory = ImportarFichaViewModel.fabrica(app.treinoRepositorio))
            AppLogado(
                logado,
                AppVms(authViewModel, treinoViewModel, editorViewModel, sessaoViewModel, perfilViewModel, meusExerciciosViewModel, sugestaoViewModel, importarViewModel),
            )
            AvisoAtividades(app.importadorAtividades, aoImportar = treinoViewModel::recarregar)
        }
        else -> TelasAuth(ui, authViewModel.acoes())
    }
}

private class AppVms(
    val auth: AuthViewModel,
    val treino: TreinoViewModel,
    val editor: EditorFichaViewModel,
    val sessao: SessaoViewModel,
    val perfil: PerfilViewModel,
    val exercicios: MeusExerciciosViewModel,
    val sugestao: SugestaoViewModel,
    val importar: ImportarFichaViewModel,
)

/** Escolhas das telas de historico/evolucao, mantidas ao trocar de tela. */
private class Escolhas(
    val mesHistorico: MutableState<String>,
    val historicoEmLista: MutableState<Boolean>,
    val metrica: MutableState<Evolucao.Metrica>,
    val periodo: MutableState<Periodo>,
    /** Estado guardado de cada tela (rolagem), para voltar onde estava. */
    val estados: SaveableStateHolder,
    /** Chaves de telas que nao guardam estado (apagadas ao sair delas). */
    val temporarias: MutableSet<String>,
)

/** Telas que guardam a rolagem ao voltar para elas; nulo = abre do zero (formularios, treino). */
private fun Rota.chaveEstado(): String? = when (this) {
    Rota.Inicio -> "inicio"
    Rota.Historico -> "historico"
    Rota.Perfil -> "perfil"
    is Rota.Evolucao -> "evolucao:$exercicioId"
    is Rota.DetalheSessao -> "detalhe:$sessaoId"
    is Rota.Medidas -> "medidas"
    is Rota.FotosProgresso -> "fotos"
    Rota.MeusExercicios -> "meus-exercicios"
    is Rota.Suplementos -> "suplementos"
    else -> null
}

private val ABAS = listOf(
    Triple(Aba.INICIO, "Início", R.drawable.ic_inicio),
    Triple(Aba.HISTORICO, "Histórico", R.drawable.ic_calendario),
    Triple(Aba.EVOLUCAO, "Evolução", R.drawable.ic_grafico),
    Triple(Aba.PERFIL, "Perfil", R.drawable.ic_perfil),
)

private fun Aba.rota(): Rota = when (this) {
    Aba.INICIO -> Rota.Inicio
    Aba.HISTORICO -> Rota.Historico
    Aba.EVOLUCAO -> Rota.Evolucao(null, Rota.Inicio)
    Aba.PERFIL -> Rota.Perfil
}

@Composable
private fun AppLogado(conta: EstadoSessao.Logado, vms: AppVms) {
    val treinoUi by vms.treino.ui.collectAsStateWithLifecycle()
    val escolhas = Escolhas(
        mesHistorico = rememberSaveable { mutableStateOf(YearMonth.now().toString()) },
        historicoEmLista = rememberSaveable { mutableStateOf(false) },
        metrica = rememberSaveable { mutableStateOf(Evolucao.Metrica.CARGA) },
        periodo = rememberSaveable { mutableStateOf(Periodo.MESES_3) },
        estados = rememberSaveableStateHolder(),
        temporarias = remember { mutableSetOf() },
    )
    // Relogio: o treino do dia vai para o Tile (atualiza quando os dados recarregam).
    val app = LocalContext.current.applicationContext as LrFitApp
    LaunchedEffect(treinoUi.dados) {
        val dados = treinoUi.dados ?: return@LaunchedEffect
        app.relogio.publicarDoDia(ProtocoloRelogio.doDia(dados.treinoDoDia, dados.catalogo, LocalDate.now().toEpochDay()))
    }
    val rota = treinoUi.rota
    val aba = rota.aba
    if (aba == null) {
        Tela(rota, conta, vms, escolhas)
        return
    }
    // Abas principais com a barra de navegacao inferior (padrao Material 3)
    Scaffold(
        bottomBar = {
            NavigationBar {
                ABAS.forEach { (a, rotulo, icone) ->
                    NavigationBarItem(
                        selected = a == aba,
                        onClick = {
                            if (a == Aba.HISTORICO && aba != Aba.HISTORICO) escolhas.mesHistorico.value = YearMonth.now().toString()
                            vms.treino.irPara(a.rota())
                        },
                        icon = { Icon(painterResource(icone), contentDescription = null) },
                        label = { Text(rotulo) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
            Tela(rota, conta, vms, escolhas)
        }
    }
}

@Composable
private fun Tela(rota: Rota, conta: EstadoSessao.Logado, vms: AppVms, escolhas: Escolhas) {
    val treinoUi by vms.treino.ui.collectAsStateWithLifecycle()
    val editorUi by vms.editor.ui.collectAsStateWithLifecycle()
    val sessaoUi by vms.sessao.ui.collectAsStateWithLifecycle()
    val perfilUi by vms.perfil.ui.collectAsStateWithLifecycle()
    val exerciciosUi by vms.exercicios.ui.collectAsStateWithLifecycle()
    val sugestaoUi by vms.sugestao.ui.collectAsStateWithLifecycle()
    val importarUi by vms.importar.ui.collectAsStateWithLifecycle()
    val contaUi by vms.auth.conta.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val lrFit = contexto.applicationContext as LrFitApp
    val admin by lrFit.painelAdmin.admin.collectAsStateWithLifecycle()
    val dados = treinoUi.dados
    val perfil = perfilUi.dados
    var mesHistorico by escolhas.mesHistorico
    var historicoEmLista by escolhas.historicoEmLista
    var metrica by escolhas.metrica
    var periodo by escolhas.periodo
    val irPara: (Rota) -> Unit = vms.treino::irPara
    val irParaInicio = { irPara(Rota.Inicio) }

    // RF06 — Tela ligada conforme a preferencia (padrao: enquanto houver treino em andamento).
    val treinoEmAndamento = sessaoUi.sessaoId != null || dados?.sessaoAberta != null
    app.lrfit.android.ui.perfil.ManterTelaLigada(treinoEmAndamento = treinoEmAndamento)

    // Testadores: o aviso de versao nova espera o treino terminar.
    val atualizador = (LocalContext.current.applicationContext as LrFitApp).atualizador
    DisposableEffect(treinoEmAndamento) {
        atualizador.treinoEmAndamento(treinoEmAndamento)
        onDispose { atualizador.treinoEmAndamento(false) }
    }

    // Lembretes dos suplementos: reagenda quando a lista ou as marcacoes de hoje mudam.
    app.lrfit.android.ui.suplementos.ManterLembretesSuplementos()

    // RF15 — Lembrete de medidas: reagenda quando as medidas ou a escolha mudam.
    val lembrete = (contexto.applicationContext as LrFitApp).lembreteMedidas
    val fotosProgresso = (contexto.applicationContext as LrFitApp).fotosProgresso
    val lembreteSemanas by lembrete.semanas.collectAsStateWithLifecycle()
    val lembreteAdiado by lembrete.adiadoAte.collectAsStateWithLifecycle()
    val ultimaMedida = perfil?.medidas?.let(Corpo::ultimaData)
    LaunchedEffect(perfil != null, ultimaMedida, lembreteSemanas) {
        if (perfil != null) lembrete.agendar(ultimaMedida)
    }
    val hoje = LocalDate.now()
    val ultimaDia = ultimaMedida?.let { LocalDate.parse(it) }
    val lembreteInicio = if (perfil != null && !perfil.offline &&
        LembreteMedidas.devido(ultimaDia?.toEpochDay(), lembreteSemanas, hoje.toEpochDay(), lembreteAdiado)
    ) {
        LembreteInicio(
            texto = ultimaDia?.let {
                "Último registro em ${Datas.formatar(it, "dd/MM/yyyy")}, há ${hoje.toEpochDay() - it.toEpochDay()} dias."
            } ?: "Registre seu peso e suas medidas para acompanhar a evolução.",
            aoRegistrar = {
                vms.perfil.limparErroAoSalvar()
                irPara(Rota.RegistrarMedida(null, Rota.Inicio))
            },
            aoAdiar = { lembrete.adiar() },
        )
    } else {
        null
    }
    // RF01 — O PDF e lido no aparelho; depois abre a revisao, voltando para a tela de onde veio.
    val escolherPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val catalogo = dados?.catalogo
        if (uri != null && catalogo != null) {
            vms.importar.ler(contexto, uri, catalogo)
            irPara(Rota.ImportarFicha(voltar = if (rota is Rota.ImportarFicha) rota.voltar else rota))
        }
    }
    val importarPdf = { escolherPdf.launch(arrayOf("application/pdf")) }

    // RF01 — PDF que chegou de outro app (WhatsApp › Compartilhar): abre a revisao direto.
    val pdfRecebido by PdfRecebido.pendente.collectAsStateWithLifecycle()
    LaunchedEffect(pdfRecebido, dados != null) {
        val pdf = pdfRecebido ?: return@LaunchedEffect
        val catalogo = dados?.catalogo ?: return@LaunchedEffect
        PdfRecebido.consumir()
        vms.importar.ler(contexto, Uri.fromFile(pdf.arquivo), catalogo, pdf.nome)
        irPara(Rota.ImportarFicha(voltar = if (rota is Rota.ImportarFicha) rota.voltar else rota))
    }

    treinoUi.ajusteHorario?.let { a ->
        DialogoAjustarHorario(
            inicioMillis = a.inicioMillis,
            duracaoMillis = a.duracaoMillis,
            salvando = a.salvando,
            erro = a.erro,
            aoSalvar = vms.treino::salvarAjusteHorario,
            aoCancelar = vms.treino::fecharAjusteHorario,
        )
    }

    treinoUi.exclusaoSessao?.let { e ->
        DialogoExcluirSessao(
            series = e.series,
            excluindo = e.excluindo,
            erro = e.erro,
            aoConfirmar = vms.treino::confirmarExclusaoSessao,
            aoCancelar = vms.treino::cancelarExclusaoSessao,
        )
    }

    // Telas de lista voltam na mesma rolagem; as demais (formularios, treino) abrem do zero.
    val chaveEstado = rota.chaveEstado() ?: "tela:$rota"
    LaunchedEffect(chaveEstado) {
        escolhas.temporarias.filter { it != chaveEstado }.forEach { escolhas.estados.removeState(it); escolhas.temporarias.remove(it) }
        if (rota.chaveEstado() == null) escolhas.temporarias.add(chaveEstado)
    }
    escolhas.estados.SaveableStateProvider(chaveEstado) {
    when (rota) {
        Rota.Inicio -> TelaInicio(
            subtitulo = perfil?.perfil?.nome?.trim()?.takeIf { it.isNotEmpty() }?.let { "Olá, ${it.substringBefore(' ')}" },
            estado = treinoUi,
            lembreteMedidas = lembreteInicio,
            iniciando = sessaoUi.iniciando,
            erroAoIniciar = sessaoUi.erro.takeIf { sessaoUi.sessaoId == null },
            acoes = AcoesInicio(
                aoRecarregar = vms.treino::recarregar,
                aoEditarFicha = {
                    val rascunho = Rascunhos.ler(contexto, chaveRascunhoFicha(dados?.ficha?.id))?.let { texto ->
                        runCatching { Rascunhos.json.decodeFromString(app.lrfit.shared.domain.Ficha.serializer(), texto) }.getOrNull()
                    }
                    vms.editor.abrir(dados?.ficha, rascunho)
                    irPara(Rota.EditarFicha)
                },
                aoIniciar = { treino ->
                    if (dados != null) vms.sessao.iniciar(treino, dados) { irPara(Rota.Sessao) }
                },
                aoMontarTreino = {
                    vms.sugestao.abrirPorTipo()
                    irPara(Rota.MontarTreino)
                },
                aoTreinoFuncional = {
                    if (dados != null) {
                        vms.sugestao.escolherFuncional(dados)
                        irPara(Rota.MontarTreino)
                    }
                },
                aoVerTreino = { treino -> treino.id?.let { irPara(Rota.VerTreino(it)) } },
                aoSuplementos = { irPara(Rota.Suplementos(Rota.Inicio)) },
                aoImportarPdf = importarPdf,
                aoContinuar = {
                    val aberta = dados?.sessaoAberta
                    if (aberta != null) {
                        // Se a sessao ainda esta na memoria, volta para ela sem remontar.
                        if (sessaoUi.sessaoId != aberta.id) vms.sessao.retomar(aberta, dados)
                        irPara(Rota.Sessao)
                    }
                },
            ),
        )
        is Rota.VerTreino -> {
            val treino = dados?.ficha?.treinos?.firstOrNull { it.id == rota.treinoId }
            if (dados == null || treino == null) {
                LaunchedEffect(rota) { if (dados != null) irParaInicio() }
                Carregando()
            } else {
                TelaVerTreino(
                    treino = treino,
                    dados = dados,
                    iniciando = sessaoUi.iniciando,
                    aoIniciar = if (dados.sessaoAberta != null) null else {
                        { vms.sessao.iniciar(treino, dados) { irPara(Rota.Sessao) } }
                    },
                    aoVoltar = irParaInicio,
                )
            }
        }
        Rota.MontarTreino -> if (dados == null) Carregando() else TelaMontarTreino(
            vm = vms.sugestao,
            ui = sugestaoUi,
            dados = dados,
            iniciando = sessaoUi.iniciando,
            erro = sessaoUi.erro.takeIf { sessaoUi.sessaoId == null },
            aoIniciar = {
                vms.sessao.iniciarSugestao(sugestaoUi.nome, sugestaoUi.tipo?.id, sugestaoUi.itens, dados) {
                    vms.sugestao.limpar()
                    irPara(Rota.Sessao)
                }
            },
            aoVoltar = irParaInicio,
            aoSalvarTipo = { nome, aoTerminar ->
                vms.treino.criarTipoDia(nome, sugestaoUi.musculos) { r ->
                    r.onSuccess { vms.sugestao.escolherTipo(it, dados) }
                    aoTerminar(r.exceptionOrNull()?.let(::mensagemErro))
                }
            },
            aoExcluirTipo = { tipo, aoTerminar ->
                vms.treino.excluirTipoDia(tipo.id) { r ->
                    if (r.isSuccess) vms.sugestao.limpar()
                    aoTerminar(r.exceptionOrNull()?.let(::mensagemErro))
                }
            },
        )
        Rota.Historico -> if (dados == null) Carregando() else TelaHistorico(
            dados = dados,
            metaSemanal = perfil?.perfil?.metaTreinosSemana,
            mes = YearMonth.parse(mesHistorico),
            aoMudarMes = { mesHistorico = it.toString() },
            emLista = historicoEmLista,
            aoMudarModo = { historicoEmLista = it },
            aoAbrirSessao = { irPara(Rota.DetalheSessao(it, Rota.Historico)) },
            aoVoltar = irParaInicio,
            mostrarVoltar = false,
        )
        is Rota.DetalheSessao -> {
            val sessao = dados?.historico?.firstOrNull { it.id == rota.sessaoId }
            if (dados == null || sessao == null) {
                LaunchedEffect(rota) { if (dados != null) irPara(rota.voltar) }
                Carregando()
            } else {
                TelaDetalheSessao(
                    sessao = sessao,
                    dados = dados,
                    aoAbrirExercicio = { irPara(Rota.Evolucao(it, rota)) },
                    calorias = caloriasDaSessaoUi(sessao, perfil?.medidas.orEmpty(), dados.catalogo.exercicios, perfil?.perfil),
                    aoAjustarHorario = {
                        val fim = sessao.fimMillis ?: sessao.series.maxOfOrNull { it.feitaEmMillis } ?: sessao.inicioMillis
                        vms.treino.abrirAjusteHorario(sessao.id, sessao.inicioMillis, fim - sessao.inicioMillis)
                    },
                    aoCorrigirSeries = { vms.treino.abrirCorrecaoSeries(sessao.id, rota) },
                    aoExcluir = { vms.treino.pedirExclusaoSessao(sessao.id, sessao.series.size, rota.voltar) },
                    aoVoltar = { irPara(rota.voltar) },
                    aoRepetir = if (dados.sessaoAberta != null || sessaoUi.sessaoId != null) null else {
                        { vms.sessao.repetir(sessao, dados) { irPara(Rota.Sessao) } }
                    },
                    iniciando = sessaoUi.iniciando,
                    erroRepetir = sessaoUi.erro.takeIf { sessaoUi.sessaoId == null },
                )
            }
        }
        is Rota.CorrigirSeries -> {
            val sessao = dados?.historico?.firstOrNull { it.id == rota.sessaoId }
            if (dados == null || sessao == null) {
                // Vindo do resumo, o treino aparece no historico quando a recarga terminar.
                LaunchedEffect(rota, treinoUi.carregando) { if (dados != null && !treinoUi.carregando) irPara(rota.voltar) }
                Carregando()
            } else {
                TelaCorrigirSeries(
                    sessao = sessao,
                    dados = dados,
                    salvando = treinoUi.salvandoSeries,
                    erro = treinoUi.erroSeries,
                    aoSalvar = { vms.treino.salvarCorrecaoSeries(sessao, it, rota.voltar) },
                    aoVoltar = { irPara(rota.voltar) },
                )
            }
        }
        is Rota.Evolucao -> if (dados == null) Carregando() else TelaEvolucao(
            dados = dados,
            medidas = perfil?.medidas.orEmpty(),
            perfil = perfil?.perfil,
            exercicioId = rota.exercicioId,
            metrica = metrica,
            aoMudarMetrica = { metrica = it },
            periodo = periodo,
            aoMudarPeriodo = { periodo = it },
            aoAbrirExercicio = { irPara(Rota.Evolucao(it, rota)) },
            aoAbrirSessao = { irPara(Rota.DetalheSessao(it, rota)) },
            aoAbrirMedidas = { irPara(Rota.Medidas(rota)) },
            aoVoltar = { irPara(rota.voltar) },
            mostrarVoltar = rota.aba == null,
            fotos = perfil?.fotos.orEmpty(),
            aoSuplementos = { irPara(Rota.Suplementos(rota)) },
        )
        Rota.Perfil -> {
            LaunchedEffect(Unit) { lrFit.painelAdmin.verificar() }
            TelaPerfil(
            conta = conta,
            admin = admin,
            ui = perfilUi,
            contaUi = contaUi,
            exerciciosProprios = dados?.catalogo?.proprios()?.size ?: 0,
            acoes = AcoesPerfil(
                aoEditar = {
                    vms.perfil.limparErroAoSalvar()
                    if (perfil != null && !perfil.offline) irPara(Rota.EditarPerfil)
                },
                aoRegistrarMedida = {
                    vms.perfil.limparErroAoSalvar()
                    irPara(Rota.RegistrarMedida(null, Rota.Perfil))
                },
                aoVerMedidas = { irPara(Rota.Medidas(Rota.Perfil)) },
                aoMeusExercicios = {
                    vms.exercicios.limparAviso()
                    irPara(Rota.MeusExercicios)
                },
                aoRecarregar = vms.perfil::recarregar,
                aoSair = {
                    vms.sessao.encerrar()
                    vms.treino.irPara(Rota.Inicio)
                    RascunhoMedida.apagarTudo(contexto)
                    Rascunhos.apagarTudo(contexto)
                    lrFit.painelAdmin.aoSair()
                    app.lrfit.android.lembrete.LembreteSuplementos.cancelarTodos(contexto)
                    vms.auth.sair()
                },
                aoExportar = { vms.auth.exportarDados { json -> ExportarDados.compartilhar(contexto, json) } },
                aoExcluirConta = {
                    vms.auth.excluirConta {
                        vms.sessao.encerrar()
                        vms.treino.irPara(Rota.Inicio)
                    }
                },
                aoFecharErroConta = vms.auth::limparErroConta,
                aoPainelAdmin = { irPara(Rota.PainelAdmin) },
                aoSuplementos = { irPara(Rota.Suplementos(Rota.Perfil)) },
            ),
        )
        }
        Rota.PainelAdmin -> TelaPainelAdmin(lrFit.painelAdmin, aoVoltar = { irPara(Rota.Perfil) })
        is Rota.Suplementos -> app.lrfit.android.ui.suplementos.TelaSuplementos(dados, aoVoltar = { irPara(rota.voltar) })
        Rota.EditarPerfil -> if (perfil == null) Carregando() else TelaEditarPerfil(
            perfil = perfil.perfil,
            salvando = perfilUi.salvando,
            erro = perfilUi.erroAoSalvar,
            aoSalvar = { novo ->
                vms.perfil.salvarPerfil(novo) { anterior ->
                    // O descanso padrao e lido junto com os dados do treino.
                    if (anterior.descansoPadraoS != novo.descansoPadraoS) vms.treino.recarregar()
                    irPara(Rota.Perfil)
                }
            },
            aoVoltar = { irPara(Rota.Perfil) },
        )
        is Rota.Medidas -> if (perfil == null) Carregando() else TelaMedidas(
            medidas = perfil.medidas,
            podeAlterar = !perfil.offline,
            lembreteSemanas = lembreteSemanas,
            aoEscolherLembrete = { lembrete.escolher(it, ultimaMedida) },
            aoRegistrar = {
                vms.perfil.limparErroAoSalvar()
                irPara(Rota.RegistrarMedida(null, rota))
            },
            aoAbrir = { id ->
                vms.perfil.limparErroAoSalvar()
                irPara(Rota.RegistrarMedida(id, rota))
            },
            aoFotos = { irPara(Rota.FotosProgresso(rota)) },
            aoComparar = { irPara(Rota.CompararDatas(rota)) },
            aoVoltar = { irPara(rota.voltar) },
        )
        is Rota.FotosProgresso -> if (perfil == null) Carregando() else ComTravaFotos({ irPara(rota.voltar) }) {
            TelaFotosProgresso(
                fotos = perfil.fotos,
                podeAlterar = !perfil.offline,
                salvando = perfilUi.salvando,
                aoAdicionar = {
                    vms.perfil.limparErroAoSalvar()
                    irPara(Rota.NovasFotos(rota))
                },
                aoComparar = { irPara(Rota.CompararDatas(rota)) },
                aoApagar = { foto, aoApagar -> vms.perfil.apagarFoto(foto, fotosProgresso, aoApagar) },
                aoVoltar = { irPara(rota.voltar) },
            )
        }
        is Rota.NovasFotos -> if (perfil == null) Carregando() else ComTravaFotos({ irPara(rota.voltar) }) {
            TelaNovasFotos(
                existentes = perfil.fotos,
                salvando = perfilUi.salvando,
                erro = perfilUi.erroAoSalvar,
                aoSalvar = { data, novas -> vms.perfil.salvarFotos(data, novas, fotosProgresso) { irPara(rota.voltar) } },
                aoVoltar = { irPara(rota.voltar) },
            )
        }
        is Rota.CompararDatas -> if (perfil == null) Carregando() else ComTravaFotos({ irPara(rota.voltar) }) {
            TelaCompararDatas(
                medidas = perfil.medidas,
                fotos = perfil.fotos,
                aoVoltar = { irPara(rota.voltar) },
            )
        }
        is Rota.RegistrarMedida -> if (perfil == null) Carregando() else TelaRegistrarMedida(
            existente = rota.medidaId?.let { id -> perfil.medidas.firstOrNull { it.id == id } },
            novoId = vms.perfil::novoIdMedida,
            salvando = perfilUi.salvando,
            erro = perfilUi.erroAoSalvar,
            aoSalvar = { m ->
                val alvo = if (rota.medidaId == null) RascunhoMedida.alvo(null) else m.id
                vms.perfil.salvarMedida(m) {
                    RascunhoMedida.apagar(contexto, conta.usuarioId, alvo)
                    irPara(rota.voltar)
                }
            },
            aoApagar = { id ->
                vms.perfil.apagarMedida(id) {
                    RascunhoMedida.apagar(contexto, conta.usuarioId, id)
                    irPara(rota.voltar)
                }
            },
            aoVoltar = { irPara(rota.voltar) },
            doisLadosInicial = PreferenciaMedidas.doisLados(contexto) ?: CampoMedida.usaDoisLados(perfil.medidas),
            usuarioId = conta.usuarioId,
        )
        Rota.MeusExercicios -> if (dados == null) Carregando() else TelaMeusExercicios(
            catalogo = dados.catalogo,
            aviso = exerciciosUi.aviso,
            offline = dados.offline,
            aoAbrir = { e ->
                vms.exercicios.abrir(e)
                irPara(Rota.EditarExercicio(e.id))
            },
            aoVoltar = { irPara(Rota.Perfil) },
        )
        is Rota.EditarExercicio -> {
            val exercicio = dados?.catalogo?.exercicios?.get(rota.exercicioId)
            val form = exerciciosUi.form
            if (dados == null || exercicio == null || form == null || exerciciosUi.editandoId != rota.exercicioId) {
                // Salvou, excluiu ou o exercicio nao existe mais: volta para a lista.
                LaunchedEffect(rota) { irPara(Rota.MeusExercicios) }
                Carregando()
            } else {
                TelaEditarExercicio(
                    exercicio = exercicio,
                    form = form,
                    catalogo = dados.catalogo,
                    aoMudar = vms.exercicios::mudar,
                    aoSalvar = { vms.exercicios.salvar(dados.catalogo.exercicios.values, vms.treino::adicionarAoCatalogo) },
                    aoExcluir = {
                        vms.exercicios.excluir(exercicio) { resultado ->
                            when (resultado) {
                                Exclusao.APAGADO -> vms.treino.removerDoCatalogo(exercicio.id)
                                Exclusao.ARQUIVADO -> vms.treino.adicionarAoCatalogo(exercicio.copy(arquivado = true))
                            }
                        }
                    },
                    aoVoltar = {
                        vms.exercicios.fechar()
                        irPara(Rota.MeusExercicios)
                    },
                )
            }
        }
        Rota.EditarFicha -> if (dados == null) Carregando() else TelaEditarFicha(
            ui = editorUi,
            catalogo = dados.catalogo,
            vm = vms.editor,
            aoSalvar = { vms.treino.voltarAoInicio(recarregar = true) },
            aoVoltar = { vms.treino.voltarAoInicio(recarregar = false) },
            aoCriarExercicio = vms.treino::adicionarAoCatalogo,
            aoImportarPdf = importarPdf,
            pdfOriginal = dados.ficha?.arquivoPdf,
        )
        is Rota.ImportarFicha -> if (dados == null) Carregando() else TelaImportarFicha(
            ui = importarUi,
            catalogo = dados.catalogo,
            vm = vms.importar,
            temFichaAtual = dados.ficha != null,
            aoCriarExercicio = vms.treino::adicionarAoCatalogo,
            aoSalvar = { vms.treino.voltarAoInicio(recarregar = true) },
            aoVoltar = { irPara(rota.voltar) },
        )
        Rota.Sessao -> {
            val resumo = sessaoUi.resumo
            when {
                dados == null || sessaoUi.sessaoId == null -> Carregando()
                resumo != null -> TelaResumo(
                    treinoNome = sessaoUi.treinoNome,
                    resumo = resumo,
                    catalogo = dados.catalogo,
                    aoConcluir = {
                        vms.sessao.encerrar()
                        vms.treino.voltarAoInicio(recarregar = true)
                    },
                    calorias = caloriasDoTreino(
                        resumo.duracaoMillis, resumo.cardioMillis, sessaoUi.inicioMillis, resumo.fcMedia,
                        perfil?.medidas.orEmpty(), perfil?.perfil,
                    ),
                    aoAjustarHorario = {
                        sessaoUi.sessaoId?.let { id -> vms.treino.abrirAjusteHorario(id, sessaoUi.inicioMillis, resumo.duracaoMillis) }
                    },
                    aoCorrigirSeries = {
                        sessaoUi.sessaoId?.let { id ->
                            // Fecha o resumo; ao salvar (ou sair), volta para o detalhe do treino no historico.
                            vms.sessao.encerrar()
                            vms.treino.voltarAoInicio(recarregar = true)
                            vms.treino.abrirCorrecaoSeries(id, Rota.DetalheSessao(id, Rota.Historico))
                        }
                    },
                )
                else -> TelaSessao(
                    ui = sessaoUi,
                    dados = dados,
                    vm = vms.sessao,
                    aoSair = { vms.treino.voltarAoInicio(recarregar = true) },
                    aoMudarFicha = vms.treino::trocarFicha,
                    aoCriarExercicio = vms.treino::adicionarAoCatalogo,
                )
            }
        }
    }
    }
}

@Composable
private fun Carregando() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
