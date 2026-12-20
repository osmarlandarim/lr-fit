package app.lrfit.android.ui.evolucao

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.lrfit.android.LrFitApp
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.historico.nomeSessao
import app.lrfit.android.ui.perfil.CampoData
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.AnguloFoto
import app.lrfit.shared.domain.CampoMedida
import app.lrfit.shared.domain.Comparacao
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.domain.FotoProgresso
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.RelatorioEvolucao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Periodos do relatorio. */
enum class PeriodoRelatorio(val rotulo: String) {
    ESTE_MES("Este mês"), MES_PASSADO("Mês passado"), DIAS_30("Últimos 30 dias"), MESES_3("Últimos 3 meses"),
    CICLO_ATUAL("Ciclo atual"), CICLO_ANTERIOR("Ciclo anterior"), PERSONALIZADO("Escolher datas");

    /** Inicio e fim (inclusivo). */
    fun datas(hoje: LocalDate): Pair<LocalDate, LocalDate>? = when (this) {
        ESTE_MES -> hoje.withDayOfMonth(1) to hoje
        MES_PASSADO -> hoje.minusMonths(1).withDayOfMonth(1).let { it to it.plusMonths(1).minusDays(1) }
        DIAS_30 -> hoje.minusDays(29) to hoje
        MESES_3 -> hoje.minusMonths(3).plusDays(1) to hoje
        // Os ciclos vem da ficha: o dialogo calcula as datas.
        CICLO_ATUAL, CICLO_ANTERIOR, PERSONALIZADO -> null
    }
}

/** RF15 — Relatorio de evolucao em PDF: escolhe o periodo e se as fotos entram. */
@Composable
fun DialogoRelatorio(
    dados: DadosTreino,
    medidas: List<Medida>,
    fotos: List<FotoProgresso>,
    nome: String?,
    aoFechar: () -> Unit,
) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val hoje = LocalDate.now()
    var periodo by rememberSaveable { mutableStateOf(PeriodoRelatorio.ESTE_MES) }
    var deTexto by rememberSaveable { mutableStateOf(hoje.withDayOfMonth(1).toString()) }
    var ateTexto by rememberSaveable { mutableStateOf(hoje.toString()) }
    var comFotos by rememberSaveable { mutableStateOf(false) }
    // Peso e medidas tambem sao do corpo: so entram se a usuaria marcar, como as fotos.
    var comMedidas by rememberSaveable { mutableStateOf(false) }
    var comoImagem by rememberSaveable { mutableStateOf(false) }
    var gerando by rememberSaveable { mutableStateOf(false) }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }

    // Ciclos de treino (do atual para o mais antigo): o relatorio pode ser de um ciclo inteiro.
    val ciclos = androidx.compose.runtime.remember(dados) { app.lrfit.android.ui.ciclo.CiclosApp.comparacao(dados) }
    val cicloEscolhido = when (periodo) {
        PeriodoRelatorio.CICLO_ATUAL -> ciclos.getOrNull(0)
        PeriodoRelatorio.CICLO_ANTERIOR -> ciclos.getOrNull(1)
        else -> null
    }
    val (de, ate) = cicloEscolhido?.let {
        LocalDate.ofEpochDay(it.ciclo.inicioDia) to LocalDate.ofEpochDay(it.ciclo.fimDia ?: app.lrfit.android.ui.ciclo.CiclosApp.hoje())
    } ?: periodo.datas(hoje) ?: (LocalDate.parse(deTexto) to LocalDate.parse(ateTexto))
    val invalido = de > ate
    val fotosNoPeriodo = fotos.filter { it.data in de.toString()..ate.toString() }
    val datasFotos = fotosNoPeriodo.map { it.data }.distinct().sorted()
    val temMedidas = medidas.any { !it.vazia && it.data in de.toString()..ate.toString() }

    fun gerar() {
        gerando = true
        erro = null
        escopo.launch {
            try {
                val app = contexto.applicationContext as LrFitApp
                val completo = withContext(Dispatchers.Default) {
                    RelatorioEvolucao.montar(
                        historico = dados.historico,
                        catalogo = dados.catalogo.exercicios,
                        nomeSessao = { dados.nomeSessao(it) },
                        medidas = medidas,
                        fotos = fotos,
                        inicio = de.toString(),
                        fim = ate.toString(),
                        inicioMillis = Datas.inicio(de),
                        fimMillis = Datas.inicio(ate.plusDays(1)),
                    )
                }
                val incluirMedidas = comMedidas && temMedidas
                val relatorio = if (incluirMedidas) completo else completo.copy(datasMedidas = null, medidas = emptyList())
                val fotosPdf = if (comFotos && datasFotos.isNotEmpty()) {
                    val antes = datasFotos.first()
                    val depois = datasFotos.last()
                    val porAngulo = AnguloFoto.entries.mapNotNull { a ->
                        val fa = Comparacao.foto(fotos, antes, a)
                        val fd = Comparacao.foto(fotos, depois, a).takeIf { depois != antes }
                        if (fa == null && fd == null) null
                        else a to (fa?.let { app.fotosProgresso.carregar(it.arquivoPath, 900) } to fd?.let { app.fotosProgresso.carregar(it.arquivoPath, 900) })
                    }.toMap()
                    RelatorioPdf.Fotos(antes, depois, porAngulo)
                } else null
                val pesos = if (!incluirMedidas) emptyList()
                else Corpo.serie(medidas, CampoMedida.PESO, de.toString()).filter { it.first <= ate.toString() }
                val cicloPdf = cicloEscolhido?.let { c ->
                    val i = ciclos.indexOf(c)
                    RelatorioPdf.Ciclo(c, ciclos.getOrNull(i + 1))
                }
                val arquivo = withContext(Dispatchers.IO) {
                    RelatorioPdf.gerar(contexto, relatorio, nome, pesos, fotosPdf, dados.catalogo::nomeExercicio, cicloPdf)
                }
                if (comoImagem) {
                    val imagens = withContext(Dispatchers.IO) { RelatorioPdf.imagens(contexto, arquivo) }
                    RelatorioPdf.compartilharImagens(contexto, imagens)
                } else {
                    RelatorioPdf.compartilhar(contexto, arquivo)
                }
                aoFechar()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                erro = "Não foi possível gerar o PDF."
            } finally {
                gerando = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!gerando) aoFechar() },
        title = { Text("Relatório de evolução") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Treinos, frequência, exercícios e recordes do período, para enviar à treinadora. Peso, medidas e fotos só vão se você marcar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeriodoRelatorio.entries.filter { p ->
                        when (p) {
                            PeriodoRelatorio.CICLO_ATUAL -> ciclos.isNotEmpty()
                            PeriodoRelatorio.CICLO_ANTERIOR -> ciclos.size > 1
                            else -> true
                        }
                    }.forEach { p ->
                        FilterChip(selected = p == periodo, onClick = { periodo = p }, label = { Text(p.rotulo) })
                    }
                }
                if (periodo == PeriodoRelatorio.PERSONALIZADO) {
                    CampoData("De", deTexto, { it?.let { d -> deTexto = d } }, Modifier.fillMaxWidth())
                    CampoData("Até", ateTexto, { it?.let { d -> ateTexto = d } }, Modifier.fillMaxWidth())
                } else {
                    Text(
                        (cicloEscolhido?.let { it.ciclo.nome + ": " } ?: "") +
                            "${Datas.formatar(de, "dd/MM/yyyy")} a ${Datas.formatar(ate, "dd/MM/yyyy")}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (cicloEscolhido != null) {
                        Text(
                            "Com a comparação por semana com o ciclo anterior, e as cargas e medidas do começo e do fim do ciclo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (invalido) {
                    Text("A data inicial vem depois da final.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = comMedidas && temMedidas, onCheckedChange = { comMedidas = it }, enabled = temMedidas)
                    Column {
                        Text("Incluir peso e medidas")
                        Text(
                            if (temMedidas) "Do primeiro ao último registro do período, com a diferença."
                            else "Sem medidas no período.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = comFotos && datasFotos.isNotEmpty(),
                        onCheckedChange = { marcar ->
                            // Com a trava das fotos ligada, incluir fotos no relatorio tambem pede confirmacao.
                            val trava = (contexto.applicationContext as app.lrfit.android.LrFitApp).travaFotos
                            if (marcar && trava.ativa.value && !trava.liberada.value && app.lrfit.android.ui.perfil.podeAutenticar(contexto)) {
                                app.lrfit.android.ui.perfil.pedirConfirmacao(
                                    contexto,
                                    "Incluir fotos no relatório",
                                    aoOk = { trava.liberar(); comFotos = true },
                                    aoFalhar = { msg -> if (msg != null) erro = msg },
                                )
                            } else {
                                comFotos = marcar
                            }
                        },
                        enabled = datasFotos.isNotEmpty(),
                    )
                    Column {
                        Text("Incluir fotos de progresso")
                        Text(
                            if (datasFotos.isEmpty()) "Sem fotos no período."
                            else "Primeira e última data do período. Só envie a quem você confia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text("Enviar como", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !comoImagem, onClick = { comoImagem = false }, label = { Text("PDF") })
                    FilterChip(selected = comoImagem, onClick = { comoImagem = true }, label = { Text("Imagem") })
                }
                if (comoImagem) {
                    Text(
                        "Uma imagem por página, para abrir direto na conversa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::gerar, enabled = !gerando && !invalido) {
                if (gerando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Gerar e enviar")
            }
        },
        dismissButton = { TextButton(onClick = aoFechar, enabled = !gerando) { Text("Cancelar") } },
    )
}
