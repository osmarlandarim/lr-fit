package app.lrfit.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.ui.auth.AuthViewModel
import app.lrfit.android.ui.auth.TelaAuth
import app.lrfit.android.ui.auth.TelasAuth
import app.lrfit.android.ui.auth.acoes
import app.lrfit.android.ui.ficha.EditorFichaViewModel
import app.lrfit.android.ui.ficha.TelaEditarFicha
import app.lrfit.android.ui.evolucao.Periodo
import app.lrfit.android.ui.evolucao.TelaEvolucao
import app.lrfit.android.ui.historico.TelaDetalheSessao
import app.lrfit.android.ui.historico.TelaHistorico
import app.lrfit.android.ui.inicio.AcoesInicio
import app.lrfit.android.ui.inicio.TelaInicio
import app.lrfit.android.ui.sessao.SessaoViewModel
import app.lrfit.android.ui.sessao.TelaResumo
import app.lrfit.android.ui.sessao.TelaSessao
import app.lrfit.android.ui.treino.Rota
import app.lrfit.android.ui.treino.TreinoViewModel
import app.lrfit.shared.auth.EstadoSessao
import app.lrfit.shared.domain.Evolucao
import java.time.YearMonth

/** Decide entre as telas de conta e o app, conforme a sessao. */
@Composable
fun AppRaiz(
    authViewModel: AuthViewModel,
    treinoViewModel: TreinoViewModel,
    editorViewModel: EditorFichaViewModel,
    sessaoViewModel: SessaoViewModel,
) {
    val sessao by authViewModel.sessao.collectAsStateWithLifecycle()
    val ui by authViewModel.ui.collectAsStateWithLifecycle()
    val logado = sessao as? EstadoSessao.Logado

    when {
        sessao is EstadoSessao.Carregando -> Carregando()
        // O link de nova senha cria uma sessao temporaria: mostra a troca de senha antes do app.
        ui.tela == TelaAuth.NOVA_SENHA && logado != null -> TelasAuth(ui, authViewModel.acoes())
        logado != null -> {
            LaunchedEffect(logado.usuarioId) {
                treinoViewModel.usuarioLogado(logado.usuarioId)
            }
            AppLogado(logado.email, authViewModel, treinoViewModel, editorViewModel, sessaoViewModel)
        }
        else -> TelasAuth(ui, authViewModel.acoes())
    }
}

@Composable
private fun AppLogado(
    email: String?,
    authViewModel: AuthViewModel,
    treinoViewModel: TreinoViewModel,
    editorViewModel: EditorFichaViewModel,
    sessaoViewModel: SessaoViewModel,
) {
    val treinoUi by treinoViewModel.ui.collectAsStateWithLifecycle()
    val editorUi by editorViewModel.ui.collectAsStateWithLifecycle()
    val sessaoUi by sessaoViewModel.ui.collectAsStateWithLifecycle()
    val dados = treinoUi.dados
    // Escolhas das telas de historico/evolucao, mantidas ao ir e voltar entre elas
    var mesHistorico by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var historicoEmLista by rememberSaveable { mutableStateOf(false) }
    var metrica by rememberSaveable { mutableStateOf(Evolucao.Metrica.CARGA) }
    var periodo by rememberSaveable { mutableStateOf(Periodo.MESES_3) }

    when (val rota = treinoUi.rota) {
        Rota.Inicio -> TelaInicio(
            email = email,
            estado = treinoUi,
            iniciando = sessaoUi.iniciando,
            erroAoIniciar = sessaoUi.erro.takeIf { sessaoUi.sessaoId == null },
            acoes = AcoesInicio(
                aoSair = {
                    sessaoViewModel.encerrar()
                    authViewModel.sair()
                },
                aoRecarregar = treinoViewModel::recarregar,
                aoEditarFicha = {
                    editorViewModel.abrir(dados?.ficha)
                    treinoViewModel.irPara(Rota.EditarFicha)
                },
                aoIniciar = { treino ->
                    if (dados != null) sessaoViewModel.iniciar(treino, dados) { treinoViewModel.irPara(Rota.Sessao) }
                },
                aoContinuar = {
                    val aberta = dados?.sessaoAberta
                    if (aberta != null) {
                        // Se a sessao ainda esta na memoria, volta para ela sem remontar.
                        if (sessaoUi.sessaoId != aberta.id) sessaoViewModel.retomar(aberta, dados)
                        treinoViewModel.irPara(Rota.Sessao)
                    }
                },
                aoHistorico = {
                    mesHistorico = YearMonth.now().toString()
                    treinoViewModel.irPara(Rota.Historico)
                },
                aoEvolucao = { treinoViewModel.irPara(Rota.Evolucao(null, Rota.Inicio)) },
            ),
        )
        Rota.Historico -> if (dados == null) Carregando() else TelaHistorico(
            dados = dados,
            mes = YearMonth.parse(mesHistorico),
            aoMudarMes = { mesHistorico = it.toString() },
            emLista = historicoEmLista,
            aoMudarModo = { historicoEmLista = it },
            aoAbrirSessao = { treinoViewModel.irPara(Rota.DetalheSessao(it, Rota.Historico)) },
            aoVoltar = { treinoViewModel.irPara(Rota.Inicio) },
        )
        is Rota.DetalheSessao -> {
            val sessao = dados?.historico?.firstOrNull { it.id == rota.sessaoId }
            if (dados == null || sessao == null) {
                LaunchedEffect(rota) { if (dados != null) treinoViewModel.irPara(rota.voltar) }
                Carregando()
            } else {
                TelaDetalheSessao(
                    sessao = sessao,
                    dados = dados,
                    aoAbrirExercicio = { treinoViewModel.irPara(Rota.Evolucao(it, rota)) },
                    aoVoltar = { treinoViewModel.irPara(rota.voltar) },
                )
            }
        }
        is Rota.Evolucao -> if (dados == null) Carregando() else TelaEvolucao(
            dados = dados,
            exercicioId = rota.exercicioId,
            metrica = metrica,
            aoMudarMetrica = { metrica = it },
            periodo = periodo,
            aoMudarPeriodo = { periodo = it },
            aoAbrirExercicio = { treinoViewModel.irPara(Rota.Evolucao(it, rota)) },
            aoAbrirSessao = { treinoViewModel.irPara(Rota.DetalheSessao(it, rota)) },
            aoVoltar = { treinoViewModel.irPara(rota.voltar) },
        )
        Rota.EditarFicha -> if (dados == null) Carregando() else TelaEditarFicha(
            ui = editorUi,
            catalogo = dados.catalogo,
            vm = editorViewModel,
            aoSalvar = { treinoViewModel.voltarAoInicio(recarregar = true) },
            aoVoltar = { treinoViewModel.voltarAoInicio(recarregar = false) },
            aoCriarExercicio = treinoViewModel::adicionarAoCatalogo,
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
                        sessaoViewModel.encerrar()
                        treinoViewModel.voltarAoInicio(recarregar = true)
                    },
                )
                else -> TelaSessao(
                    ui = sessaoUi,
                    dados = dados,
                    vm = sessaoViewModel,
                    aoSair = { treinoViewModel.voltarAoInicio(recarregar = true) },
                )
            }
        }
    }
}

@Composable
private fun Carregando() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
