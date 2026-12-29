package app.lrfit.android.ui.evolucao

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.mapa.SecaoMapaCardio
import app.lrfit.android.ui.mapa.SecaoMapaMuscular
import app.lrfit.shared.domain.MapaCardio
import app.lrfit.shared.domain.MapaMuscular
import app.lrfit.android.ui.sessao.Numero
import app.lrfit.android.ui.sessao.caloriasDaSessao
import app.lrfit.android.ui.sessao.textoCalorias
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.CampoMedida
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.domain.Evolucao
import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.Funcional
import app.lrfit.shared.domain.Perfil
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.FotoProgresso
import app.lrfit.android.ui.perfil.formatarMedida
import app.lrfit.android.ui.perfil.formatarVariacao
import app.lrfit.shared.domain.Recordes
import java.time.DayOfWeek
import java.time.LocalDate

enum class Periodo(val rotulo: String) {
    SEMANAS_4("4 semanas"), MESES_3("3 meses"), MESES_6("6 meses"), ANO("1 ano"), TUDO("Tudo");

    fun desdeMillis(): Long? {
        val hoje = LocalDate.now()
        val inicio = when (this) {
            SEMANAS_4 -> hoje.minusWeeks(4)
            MESES_3 -> hoje.minusMonths(3)
            MESES_6 -> hoje.minusMonths(6)
            ANO -> hoje.minusYears(1)
            TUDO -> return null
        }
        return Datas.inicio(inicio)
    }
}

/** RF15 — Periodo dos cartoes do topo da Evolucao, comparado com o mesmo ponto do periodo anterior. */
enum class PeriodoResumo(val rotulo: String, val anterior: String) {
    SEMANA("Esta semana", "da semana passada"),
    MES("Este mês", "do mês passado"),
    TRIMESTRE("3 meses", "dos 3 meses anteriores"),
    ANO("Este ano", "do ano passado");

    fun inicio(hoje: LocalDate): LocalDate = when (this) {
        SEMANA -> hoje.with(DayOfWeek.MONDAY)
        MES -> hoje.withDayOfMonth(1)
        TRIMESTRE -> hoje.withDayOfMonth(1).minusMonths(2)
        ANO -> hoje.withDayOfYear(1)
    }

    fun inicioAnterior(inicio: LocalDate): LocalDate = when (this) {
        SEMANA -> inicio.minusWeeks(1)
        MES -> inicio.minusMonths(1)
        TRIMESTRE -> inicio.minusMonths(3)
        ANO -> inicio.minusYears(1)
    }
}

private fun Evolucao.Metrica.rotulo() = when (this) {
    Evolucao.Metrica.CARGA -> "Maior carga"
    Evolucao.Metrica.VOLUME -> "Volume"
    Evolucao.Metrica.UM_RM -> "1RM estimado"
}

private fun Evolucao.Metrica.explicacao() = when (this) {
    Evolucao.Metrica.CARGA -> "Maior peso levantado em cada treino."
    Evolucao.Metrica.VOLUME -> "Séries × repetições × peso, somando o treino."
    Evolucao.Metrica.UM_RM -> "Carga máxima estimada para 1 repetição (fórmula de Epley)."
}

/**
 * RF07 / RF15 — Evolucao. Sem exercicio escolhido: resumo do mes, volume por semana,
 * recordes recentes e a lista de exercicios. Com exercicio: grafico, recordes e treinos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaEvolucao(
    dados: DadosTreino,
    /** Peso e medidas (RF09), para o grafico do peso corporal. */
    medidas: List<Medida>,
    /** Sexo e nascimento, para as calorias pelos batimentos. */
    perfil: Perfil?,
    exercicioId: String?,
    metrica: Evolucao.Metrica,
    aoMudarMetrica: (Evolucao.Metrica) -> Unit,
    periodo: Periodo,
    aoMudarPeriodo: (Periodo) -> Unit,
    aoAbrirExercicio: (String) -> Unit,
    aoAbrirSessao: (String) -> Unit,
    aoAbrirMedidas: () -> Unit,
    aoVoltar: () -> Unit,
    mostrarVoltar: Boolean = true,
    /** RF15 — Fotos de progresso, para o relatorio em PDF. */
    fotos: List<FotoProgresso> = emptyList(),
    aoSuplementos: () -> Unit = {},
) {
    BackHandler(onBack = aoVoltar)
    var relatorio by rememberSaveable { mutableStateOf(false) }
    if (relatorio) DialogoRelatorio(dados, medidas, fotos, perfil?.nome) { relatorio = false }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(exercicioId?.let { dados.catalogo.nomeExercicio(it) } ?: "Evolução") },
                actions = {
                    if (exercicioId == null) TextButton(onClick = { relatorio = true }) { Text("Relatório") }
                },
                navigationIcon = {
                    if (mostrarVoltar) {
                        IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                    }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        if (exercicioId == null) {
            VisaoGeral(dados, medidas, perfil, aoAbrirExercicio, aoAbrirMedidas, aoSuplementos, modifier)
        } else {
            DoExercicio(dados, exercicioId, metrica, aoMudarMetrica, periodo, aoMudarPeriodo, aoAbrirSessao, modifier)
        }
    }
}

@Composable
private fun VisaoGeral(dados: DadosTreino, medidas: List<Medida>, perfil: Perfil?, aoAbrirExercicio: (String) -> Unit, aoAbrirMedidas: () -> Unit, aoSuplementos: () -> Unit, modifier: Modifier) {
    val historico = dados.historico
    var periodo by rememberSaveable { mutableStateOf(PeriodoResumo.MES) }
    val agora = System.currentTimeMillis()
    val inicioData = periodo.inicio(LocalDate.now())
    val inicioPeriodo = Datas.inicio(inicioData)
    // Compara com o mesmo ponto do periodo anterior (ex.: 1 a 20/12 com 1 a 20/11).
    val inicioAnterior = Datas.inicio(periodo.inicioAnterior(inicioData))
    val fimAnterior = (inicioAnterior + (agora - inicioPeriodo)).coerceAtMost(inicioPeriodo)
    val atual = Evolucao.resumo(historico, inicioPeriodo, Long.MAX_VALUE, dados.catalogo.exercicios)
    val anterior = Evolucao.resumo(historico, inicioAnterior, fimAnterior, dados.catalogo.exercicios)
    val semanas = remember(historico) { Evolucao.volumeSemanal(historico, System.currentTimeMillis(), 8, Datas.inicioDaSemana) }
    var semanaEscolhida by rememberSaveable { mutableStateOf(semanas.lastIndex) }
    // RF15 — Filtro do volume por semana: so o musculo principal escolhido.
    val musculoDe: (String) -> String? = { dados.catalogo.exercicios[it]?.musculoPrincipal }
    val musculosOpcoes = remember(historico) { Evolucao.musculosComVolume(historico, semanas.first().inicioSemanaMillis, musculoDe) }
    var musculoFiltro by rememberSaveable { mutableStateOf<String?>(null) }
    val semanasFiltradas = remember(historico, musculoFiltro) {
        if (musculoFiltro == null) semanas
        else Evolucao.volumeSemanal(historico, System.currentTimeMillis(), 8, Datas.inicioDaSemana, musculoDe, musculoFiltro)
    }
    val semanasCardio = remember(historico) {
        MapaCardio.semanal(historico, System.currentTimeMillis(), 8, Datas.inicioDaSemana, dados.catalogo.exercicios)
    }
    val feitos = remember(historico) { Evolucao.exerciciosFeitos(historico) }
    val recentes = remember(historico) { Evolucao.recordesRecentes(historico, 5) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (historico.isEmpty()) {
            item {
                Text(
                    "Finalize alguns treinos para ver sua evolução aqui.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { PesoCorporal(medidas, aoAbrirMedidas) }
            item { MedidasCorporais(medidas, aoAbrirMedidas) }
            return@LazyColumn
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PeriodoResumo.entries.forEach { p ->
                    FilterChip(selected = p == periodo, onClick = { periodo = p }, label = { Text(p.rotulo) })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumeroComVariacao("Treinos", atual.treinos.toString(), Evolucao.variacaoPct(atual.treinos.toDouble(), anterior.treinos.toDouble()), Modifier.weight(1f))
                NumeroComVariacao("Volume", Formatos.kg(atual.volumeKg), Evolucao.variacaoPct(atual.volumeKg, anterior.volumeKg), Modifier.weight(1f))
                NumeroComVariacao("Recordes", atual.recordes.toString(), null, Modifier.weight(1f))
            }
        }
        item {
            Text(
                "Até o mesmo ponto ${periodo.anterior}: ${if (anterior.treinos == 1) "1 treino" else "${anterior.treinos} treinos"} · " +
                    Formatos.kg(anterior.volumeKg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        perfil?.metaTreinosSemana?.let { meta ->
            item {
                val esperado = Evolucao.metaNoPeriodo(meta, inicioPeriodo, agora)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Meta de $meta por semana: ${atual.treinos} de $esperado treinos até agora",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(
                        progress = { (atual.treinos.toFloat() / esperado).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        atual.fcMedia?.let { fc ->
            item {
                Text(
                    "FC média nos treinos: $fc bpm (${atual.treinosComFc} de ${atual.treinos} com batimentos)",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (atual.cardioMillis > 0) {
            item {
                Text("Cardio: " + Formatos.duracao(atual.cardioMillis), style = MaterialTheme.typography.bodyMedium)
            }
        }
        val kcalPeriodo = historico.filter { it.inicioMillis >= inicioPeriodo }.mapNotNull { caloriasDaSessao(it, medidas, dados.catalogo.exercicios, perfil) }
        if (kcalPeriodo.isNotEmpty()) {
            item {
                Text(
                    textoCalorias(kcalPeriodo.sum()) + " no período (estimativa pela duração e pelo peso)",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item { PesoCorporal(medidas, aoAbrirMedidas) }
            item { MedidasCorporais(medidas, aoAbrirMedidas) }
        item { app.lrfit.android.ui.ciclo.CartaoCiclosEvolucao(dados, medidas) }
        item { app.lrfit.android.ui.suplementos.CartaoSuplementosEvolucao(dados, medidas, aoSuplementos) }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Volume por semana", style = MaterialTheme.typography.titleLarge)
                if (musculosOpcoes.size > 1) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = musculoFiltro == null, onClick = { musculoFiltro = null }, label = { Text("Todos") })
                        musculosOpcoes.forEach { m ->
                            FilterChip(
                                selected = musculoFiltro == m,
                                onClick = { musculoFiltro = if (musculoFiltro == m) null else m },
                                label = { Text(dados.catalogo.nomeMusculo(m)) },
                            )
                        }
                    }
                }
                val s = semanasFiltradas.getOrNull(semanaEscolhida)
                if (s != null) {
                    Text(
                        "Semana de ${Datas.formatar(s.inicioSemanaMillis, "dd/MM")}: ${Formatos.kg(s.volumeKg)}" +
                            (musculoFiltro?.let { " de " + dados.catalogo.nomeMusculo(it) } ?: "") + " · " +
                            if (s.treinos == 1) "1 treino" else "${s.treinos} treinos",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                BarrasSemanais(
                    valores = semanasFiltradas.map { it.volumeKg },
                    rotulosX = Datas.formatar(semanas.first().inicioSemanaMillis, "dd/MM") to "Esta semana",
                    selecionado = semanaEscolhida,
                    aoSelecionar = { semanaEscolhida = it },
                    descricao = "Volume nas últimas 8 semanas" + (musculoFiltro?.let { " de " + dados.catalogo.nomeMusculo(it) } ?: "") +
                        ": " + semanasFiltradas.joinToString { Formatos.kg(it.volumeKg) },
                )
            }
        }

        // RF14 — Visao semanal dos musculos, na semana escolhida no grafico acima.
        semanas.getOrNull(semanaEscolhida)?.let { s ->
            item(key = "musculos-semana") {
                val fim = Datas.inicio(Datas.dia(s.inicioSemanaMillis).plusWeeks(1))
                val cargas = remember(historico, s.inicioSemanaMillis) {
                    MapaMuscular.periodo(historico, s.inicioSemanaMillis, fim, dados.catalogo.exercicios)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Músculos na semana", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Semana de ${Datas.formatar(s.inicioSemanaMillis, "dd/MM")}; escolha outra no gráfico acima. " +
                            "Ajuda a ver músculos esquecidos e desequilíbrios.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (cargas.isEmpty()) {
                        Text("Nenhuma série nesta semana.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        SecaoMapaMuscular(cargas, dados.catalogo, mostrarNaoTrabalhados = true)
                    }
                }
            }
        }

        // Cardio (pedal, corrida, esteira...) a parte do volume da academia: tempo, km e mapa pelo tempo.
        if (semanasCardio.any { it.segundos > 0 }) {
            item(key = "cardio") { SecaoCardio(historico, semanasCardio, dados) }
        }

        if (recentes.isNotEmpty()) {
            item { Text("Recordes recentes", style = MaterialTheme.typography.titleLarge) }
            items(recentes, key = { "rec-${it.serie.id ?: (it.sessaoId + it.serie.exercicioId + it.serie.numero)}" }) { r ->
                ListItem(
                    leadingContent = {
                        Icon(painterResource(R.drawable.ic_trofeu), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    supportingContent = {
                        Text("${Formatos.serie(r.serie)} · ${Datas.formatar(r.dataMillis, "dd/MM/yyyy")}")
                    },
                    modifier = Modifier.clickable { aoAbrirExercicio(r.serie.exercicioId) },
                ) {
                    Text(dados.catalogo.nomeExercicio(r.serie.exercicioId))
                }
            }
        }

        item { Text("Exercícios", style = MaterialTheme.typography.titleLarge) }
        items(feitos, key = { it.exercicioId }) { f ->
            ListItem(
                supportingContent = {
                    Text("${if (f.sessoes == 1) "1 treino" else "${f.sessoes} treinos"} · último em ${Datas.formatar(f.ultimaMillis, "dd/MM")}")
                },
                trailingContent = { Icon(painterResource(R.drawable.ic_proximo), contentDescription = null) },
                modifier = Modifier.clickable { aoAbrirExercicio(f.exercicioId) },
            ) {
                Text(dados.catalogo.nomeExercicio(f.exercicioId))
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun DoExercicio(
    dados: DadosTreino,
    exercicioId: String,
    metrica: Evolucao.Metrica,
    aoMudarMetrica: (Evolucao.Metrica) -> Unit,
    periodo: Periodo,
    aoMudarPeriodo: (Periodo) -> Unit,
    aoAbrirSessao: (String) -> Unit,
    modifier: Modifier,
) {
    val historico = dados.historico
    // Cardio: minutos por treino. Funcional sem carga: melhor serie (reps ou segundos). Sem recordes de carga.
    val medida = Funcional.medida(dados.catalogo.exercicios[exercicioId])
    val cardio = medida != TipoMedida.CARGA_REPS
    val pontos = remember(historico, exercicioId, metrica, periodo, medida) {
        when (medida) {
            TipoMedida.TEMPO_DISTANCIA -> Evolucao.minutosCardio(historico, exercicioId, periodo.desdeMillis())
            TipoMedida.TEMPO, TipoMedida.REPS -> Evolucao.melhorSerieSemCarga(historico, exercicioId, medida, periodo.desdeMillis())
            TipoMedida.CARGA_REPS -> Evolucao.pontos(historico, exercicioId, metrica, periodo.desdeMillis())
        }
    }
    var escolhido by rememberSaveable(exercicioId, metrica, periodo) { mutableStateOf(pontos.lastIndex.takeIf { it >= 0 }) }
    val recordes = remember(historico, exercicioId, cardio) { if (cardio) null else Evolucao.recordes(historico, exercicioId) }
    val sessoesDoExercicio = remember(historico, exercicioId) {
        historico.filter { s -> s.series.any { it.exercicioId == exercicioId } }
    }
    fun formatar(v: Double) = if (medida == TipoMedida.TEMPO) Formatos.segundos(Math.round(v).toInt())
        else if (medida == TipoMedida.REPS) "${Math.round(v)} reps"
        else if (cardio) "${Math.round(v)} min" else if (metrica == Evolucao.Metrica.VOLUME) Formatos.kg(Math.round(v).toDouble()) else Formatos.kg(Math.round(v * 10) / 10.0)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!cardio) item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Evolucao.Metrica.entries.forEach { m ->
                    FilterChip(selected = m == metrica, onClick = { aoMudarMetrica(m) }, label = { Text(m.rotulo()) })
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Periodo.entries.forEach { p ->
                    FilterChip(selected = p == periodo, onClick = { aoMudarPeriodo(p) }, label = { Text(p.rotulo) })
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val explicacao = when (medida) {
                    TipoMedida.TEMPO_DISTANCIA -> "Minutos de cardio em cada treino."
                    TipoMedida.TEMPO -> "Maior tempo numa série, em cada treino."
                    TipoMedida.REPS -> "Mais repetições numa série, em cada treino."
                    TipoMedida.CARGA_REPS -> metrica.explicacao()
                }
                Text(explicacao, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val p = escolhido?.let { pontos.getOrNull(it) }
                if (pontos.isEmpty()) {
                    Text(
                        "Nenhum treino com este exercício no período.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p?.let { formatar(it.valor) } ?: "", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                p?.let { Datas.formatar(it.dataMillis, "EEE, dd/MM/yyyy") } ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (p != null) TextButton(onClick = { aoAbrirSessao(p.sessaoId) }) { Text("Ver treino") }
                    }
                    GraficoLinha(
                        valores = pontos.map { it.valor },
                        rotulosX = Datas.formatar(pontos.first().dataMillis, "dd/MM") to Datas.formatar(pontos.last().dataMillis, "dd/MM"),
                        formatarY = { Formatos.numero(Math.round(it * 10) / 10.0) },
                        selecionado = escolhido,
                        aoSelecionar = { escolhido = it },
                        descricao = when (medida) {
                            TipoMedida.TEMPO_DISTANCIA -> "Minutos"
                            TipoMedida.TEMPO -> "Maior tempo"
                            TipoMedida.REPS -> "Mais repetições"
                            TipoMedida.CARGA_REPS -> metrica.rotulo()
                        } + " por treino: " +
                            pontos.joinToString { "${Datas.formatar(it.dataMillis, "dd/MM")} ${formatar(it.valor)}" },
                    )
                }
            }
        }

        if (recordes != null) {
            item { Text("Recordes pessoais", style = MaterialTheme.typography.titleLarge) }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinhaRecorde("Maior carga", Formatos.kg(recordes.maiorCarga.valor), recordes.maiorCarga, aoAbrirSessao)
                        LinhaRecorde("Maior volume numa série", Formatos.kg(recordes.maiorVolumeSerie.valor), recordes.maiorVolumeSerie, aoAbrirSessao)
                        LinhaRecorde(
                            "1RM estimado",
                            Formatos.kg(Math.round(Recordes.umRmEpley(recordes.maiorUmRm.pesoKg, recordes.maiorUmRm.reps) * 10) / 10.0),
                            recordes.maiorUmRm,
                            aoAbrirSessao,
                        )
                    }
                }
            }
        }

        item { Text("Treinos", style = MaterialTheme.typography.titleLarge) }
        items(sessoesDoExercicio, key = { it.id }) { s ->
            val series = s.series.filter { it.exercicioId == exercicioId }
            val melhor = series.maxWith(compareBy({ it.pesoKg }, { it.reps }, { it.duracaoS ?: 0 }))
            ListItem(
                supportingContent = {
                    Text(series.joinToString("  ") { Formatos.serie(it) }, maxLines = 2)
                },
                trailingContent = {
                    if (series.any { it.recorde }) {
                        Icon(painterResource(R.drawable.ic_trofeu), contentDescription = "Recorde", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                },
                modifier = Modifier.clickable { aoAbrirSessao(s.id) },
            ) {
                Text("${Datas.formatar(s.inicioMillis, "dd/MM/yyyy")} · melhor ${Formatos.serie(melhor)}")
            }
            HorizontalDivider()
        }
    }
}

/** Cardio da semana escolhida no proprio grafico: tempo, km, cada atividade e o mapa pelo tempo. */
@Composable
private fun SecaoCardio(historico: List<app.lrfit.shared.domain.Sessao>, semanas: List<MapaCardio.Semana>, dados: DadosTreino) {
    var escolhida by rememberSaveable { mutableStateOf(semanas.lastIndex) }
    val s = semanas.getOrNull(escolhida) ?: return
    val fim = Datas.inicio(Datas.dia(s.inicioSemanaMillis).plusWeeks(1))
    val atividades = remember(historico, s.inicioSemanaMillis) {
        MapaCardio.porAtividade(historico, s.inicioSemanaMillis, fim, dados.catalogo.exercicios)
    }
    val cargas = remember(historico, s.inicioSemanaMillis) {
        MapaCardio.periodo(historico, s.inicioSemanaMillis, fim, dados.catalogo.exercicios)
    }
    fun tempo(segundos: Int) = Formatos.duracao(segundos * 1000L)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cardio", style = MaterialTheme.typography.titleLarge)
        Text(
            "Pedal, corrida, esteira e outras atividades, separados da academia.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Semana de ${Datas.formatar(s.inicioSemanaMillis, "dd/MM")}: " +
                (if (s.segundos > 0) tempo(s.segundos) else "sem cardio") +
                (if (s.km > 0) " · ${Formatos.numero(s.km)} km" else "") +
                (if (s.atividades > 0) " · " + if (s.atividades == 1) "1 treino" else "${s.atividades} treinos" else ""),
            style = MaterialTheme.typography.bodyMedium,
        )
        BarrasSemanais(
            valores = semanas.map { it.segundos / 60.0 },
            rotulosX = Datas.formatar(semanas.first().inicioSemanaMillis, "dd/MM") to "Esta semana",
            selecionado = escolhida,
            aoSelecionar = { escolhida = it },
            descricao = "Minutos de cardio nas últimas 8 semanas: " + semanas.joinToString { "${it.segundos / 60} min" },
        )
        atividades.forEach { a ->
            ListItem(
                supportingContent = {
                    Text(
                        listOfNotNull(
                            if (a.vezes == 1) "1 vez" else "${a.vezes} vezes",
                            tempo(a.segundos),
                            a.km?.let { "${Formatos.numero(it)} km" },
                            a.velocidadeKmH?.let { "${Formatos.numero(it)} km/h" },
                            a.fcMedia?.let { "FC $it bpm" },
                        ).joinToString(" · "),
                    )
                },
            ) { Text(dados.catalogo.nomeExercicio(a.exercicioId)) }
        }
        if (cargas.isNotEmpty()) {
            Text("Músculos no cardio", style = MaterialTheme.typography.titleMedium)
            SecaoMapaCardio(cargas, dados.catalogo)
        }
    }
}

@Composable
private fun LinhaRecorde(rotulo: String, valor: String, marca: Evolucao.Marca, aoAbrirSessao: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { aoAbrirSessao(marca.sessaoId) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valor, style = MaterialTheme.typography.titleLarge)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Formatos.cargaReps(marca.pesoKg, marca.reps), style = MaterialTheme.typography.bodyMedium)
            Text(Datas.formatar(marca.dataMillis, "dd/MM/yyyy"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * RF15 — Cada medida em cm do primeiro registro ao ultimo ("Braço 32 → 33,5 cm (+1,5 cm)").
 * Some quando nao ha nenhuma medida alem do peso e da gordura.
 */
@Composable
private fun MedidasCorporais(medidas: List<Medida>, aoAbrirMedidas: () -> Unit) {
    val linhas = CampoMedida.entries.filter { it != CampoMedida.PESO }.mapNotNull { c -> Corpo.comparacao(medidas, c)?.let { c to it } }
    if (linhas.isEmpty()) return
    val doisLados = CampoMedida.usaDoisLados(medidas)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Medidas", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = aoAbrirMedidas) { Text("Ver tudo") }
        }
        Card(onClick = aoAbrirMedidas, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((campo, par) in linhas) {
                    val (primeiro, ultimo) = par
                    val mudou = primeiro.first != ultimo.first
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(campo.rotulo(doisLados), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (mudou) {
                                    Datas.formatar(LocalDate.parse(primeiro.first), "dd/MM/yy") + " → " +
                                        Datas.formatar(LocalDate.parse(ultimo.first), "dd/MM/yy")
                                } else {
                                    Datas.formatar(LocalDate.parse(ultimo.first), "dd/MM/yy")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (mudou) Formatos.numero(primeiro.second) + " → " + formatarMedida(campo, ultimo.second) else formatarMedida(campo, ultimo.second),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (mudou) {
                                Text(
                                    formatarVariacao(campo, ultimo.second - primeiro.second),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Text(
                    "Do primeiro registro ao último. Registre em Perfil › Medidas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** RF07 / RF15 — Peso corporal dos ultimos 6 meses, com a variacao no mes. */
@Composable
private fun PesoCorporal(medidas: List<Medida>, aoAbrirMedidas: () -> Unit) {
    val hoje = LocalDate.now()
    val pontos = Corpo.serie(medidas, CampoMedida.PESO, hoje.minusMonths(6).toString())
    val atual = Corpo.atual(medidas, CampoMedida.PESO)
    var escolhido by rememberSaveable(pontos.size) { mutableStateOf(pontos.lastIndex.takeIf { it >= 0 }) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Peso corporal", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = aoAbrirMedidas) { Text(if (medidas.isEmpty()) "Registrar" else "Ver tudo") }
        }
        if (atual == null) {
            Text(
                "Registre seu peso no Perfil para acompanhar aqui.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        val variacaoMes = Corpo.variacao(medidas, CampoMedida.PESO, hoje.minusDays(30).toString())
        val p = escolhido?.let { pontos.getOrNull(it) }
        Text(
            listOfNotNull(
                formatarMedida(CampoMedida.PESO, (p ?: (atual.first to atual.second)).second) +
                    " em " + Datas.formatar(LocalDate.parse((p ?: atual).first), "dd/MM/yyyy"),
                variacaoMes?.let { "${formatarVariacao(CampoMedida.PESO, it)} em 30 dias" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (pontos.size >= 2) {
            GraficoLinha(
                valores = pontos.map { it.second },
                rotulosX = Datas.formatar(LocalDate.parse(pontos.first().first), "dd/MM") to Datas.formatar(LocalDate.parse(pontos.last().first), "dd/MM"),
                formatarY = { Formatos.numero(Math.round(it * 10) / 10.0) },
                selecionado = escolhido,
                aoSelecionar = { escolhido = it },
                descricao = "Peso corporal: " + pontos.joinToString { "${it.first} ${Formatos.kg(it.second)}" },
            )
        }
    }
}

/** RF15 — Numero do topo com a variacao sobre o mesmo ponto do periodo anterior ("↑ 12%"). */
@Composable
private fun NumeroComVariacao(rotulo: String, valor: String, variacao: Double?, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valor, style = MaterialTheme.typography.titleLarge)
            variacao?.let { v ->
                val inteiro = Math.round(v)
                Text(
                    when {
                        inteiro > 0 -> "↑ $inteiro%"
                        inteiro < 0 -> "↓ ${-inteiro}%"
                        else -> "= igual"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
