package app.lrfit.android.ui.ciclo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrfit.android.LrFitApp
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.CicloTreino
import app.lrfit.shared.domain.Evolucao
import app.lrfit.shared.domain.FichaResumo
import app.lrfit.shared.domain.Medida
import app.lrfit.android.ui.perfil.formatarMedida
import app.lrfit.android.ui.perfil.formatarVariacao
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Ciclo de treino no app: datas no fuso do aparelho. */
object CiclosApp {
    private val zona: ZoneId get() = ZoneId.systemDefault()
    private val ptBr = Locale.forLanguageTag("pt-BR")

    fun hoje(): Long = LocalDate.now(zona).toEpochDay()

    /** Dia local (epoch day) do inicio de uma sessao. */
    fun diaDe(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(zona).toLocalDate().toEpochDay()

    /** criada_em e um instante: o dia e o do fuso do aparelho (importar as 22h conta no proprio dia). */
    fun diaDaCriacao(texto: String): Long? =
        runCatching { OffsetDateTime.parse(texto).atZoneSameInstant(zona).toLocalDate().toEpochDay() }
            .getOrElse { CicloTreino.diaDe(texto) }

    /** "2026-12-18" (data) ou instante -> "2026-12-18" no fuso do aparelho. */
    fun dataIso(texto: String): String? =
        (if (texto.length > 10) diaDaCriacao(texto) else CicloTreino.diaDe(texto))?.let { LocalDate.ofEpochDay(it).toString() }

    fun data(dia: Long): String = DateTimeFormatter.ofPattern("dd/MM", ptBr).format(LocalDate.ofEpochDay(dia))

    /** Fichas para os ciclos; sem a lista (copia antiga), ao menos a ficha ativa. */
    private fun fichas(dados: DadosTreino): List<FichaResumo> {
        if (dados.fichas.isNotEmpty()) return dados.fichas
        val f = dados.ficha ?: return emptyList()
        val criada = f.criadaEm ?: return emptyList()
        return listOf(FichaResumo(f.id ?: "", f.nome, criada, f.inicio, f.semanas, ativa = true))
    }

    /** Ciclo da ficha ativa (nulo sem ficha). */
    fun atual(dados: DadosTreino): CicloTreino.Ciclo? {
        val id = dados.ficha?.id ?: return null
        return CicloTreino.ciclos(fichas(dados), ::diaDaCriacao).lastOrNull { it.fichaId == id }
    }

    fun comparacao(dados: DadosTreino): List<CicloTreino.Resumo> =
        CicloTreino.comparacao(fichas(dados), dados.historico, hoje(), ::diaDe, ::diaDaCriacao)
}

/** Inicio — semana do ciclo da ficha ativa, com aviso de fim. */
@Composable
fun CartaoCicloInicio(dados: DadosTreino, aoEditarFicha: () -> Unit, aoImportarPdf: () -> Unit) {
    val ciclo = CiclosApp.atual(dados) ?: return
    val p = CicloTreino.posicao(ciclo, CiclosApp.hoje())
    val acabando = p.situacao == CicloTreino.Situacao.ULTIMA_SEMANA || p.situacao == CicloTreino.Situacao.PASSOU
    val cores = if (acabando) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else CardDefaults.cardColors()
    Card(Modifier.fillMaxWidth(), colors = cores) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                ciclo.nome + " · " + if (p.total != null) "semana ${p.semana} de ${p.total}" else "semana ${p.semana}",
                style = MaterialTheme.typography.titleMedium,
            )
            if (p.total != null) {
                LinearProgressIndicator(
                    progress = { (p.semana.toFloat() / p.total!!).coerceAtMost(1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                when (p.situacao) {
                    CicloTreino.Situacao.SEM_DURACAO -> "Ciclo desde ${CiclosApp.data(ciclo.inicioDia)}. Defina quantas semanas ele dura para o app avisar quando estiver acabando."
                    CicloTreino.Situacao.EM_ANDAMENTO -> "Ciclo desde ${CiclosApp.data(ciclo.inicioDia)}."
                    CicloTreino.Situacao.ULTIMA_SEMANA -> "Última semana do ciclo: hora de pedir a ficha nova à treinadora."
                    CicloTreino.Situacao.PASSOU ->
                        "O ciclo de ${p.total} semanas terminou há ${p.diasAlem} " + (if (p.diasAlem == 1) "dia" else "dias") +
                            ". Importe a ficha nova ou ajuste a duração."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (acabando) OutlinedButton(onClick = aoImportarPdf) { Text("Importar ficha nova") }
                TextButton(onClick = aoEditarFicha) { Text(if (p.total == null) "Definir duração" else "Ajustar ciclo") }
            }
        }
    }
}

/** Evolucao — ciclo atual comparado com os anteriores (por semana, para duracoes diferentes). */
@Composable
fun CartaoCiclosEvolucao(dados: DadosTreino, medidas: List<Medida> = emptyList()) {
    val resumos = CiclosApp.comparacao(dados)
    if (resumos.isEmpty()) return
    val suplementos by (LocalContext.current.applicationContext as LrFitApp).suplementos.dados.collectAsStateWithLifecycle()
    val diasTreino = remember(dados) { app.lrfit.android.ui.suplementos.SuplementosApp.diasTreino(dados) }
    val linhaSuplementos = { r: CicloTreino.Resumo ->
        app.lrfit.android.ui.suplementos.textoSuplementosCiclo(
            suplementos.suplementos, suplementos.tomados, diasTreino, r.ciclo.inicioDia, r.ciclo.fimDia ?: CiclosApp.hoje(),
        )
    }
    val atual = resumos.first()
    val anterior = resumos.getOrNull(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ciclos de treino", style = MaterialTheme.typography.titleLarge)
        Text(
            "Cada ficha é um ciclo, do início dela até a ficha seguinte. Por semana, para comparar ciclos de durações diferentes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                resumos.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider()
                    LinhaCiclo(
                        r,
                        if (i == 0) anterior else null,
                        linhaSuplementos(r),
                        textoMedidasCiclo(r.ciclo, medidas),
                        textoCargasCiclo(r.ciclo, dados),
                    )
                }
            }
        }
        if (anterior == null) {
            Text(
                "A comparação aparece quando houver um ciclo anterior (a próxima ficha importada começa um ciclo novo).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (atual.dias < 7) {
            Text(
                "O ciclo atual tem menos de uma semana: os números por semana ainda variam bastante.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LinhaCiclo(
    r: CicloTreino.Resumo,
    anterior: CicloTreino.Resumo?,
    suplementos: String?,
    medidas: String?,
    cargas: String?,
) {
    val c = r.ciclo
    val periodo = CiclosApp.data(c.inicioDia) + " a " + (c.fimDia?.let(CiclosApp::data) ?: "hoje")
    val semanas = (r.dias / 7.0).let { if (it < 1) "${r.dias} " + (if (r.dias == 1) "dia" else "dias") else "${it.roundToInt()} " + if (it.roundToInt() == 1) "semana" else "semanas" }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text((if (c.fimDia == null) "Atual · " else "") + c.nome, style = MaterialTheme.typography.titleSmall)
        Text("$periodo · $semanas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            listOf(
                "${r.treinos} " + (if (r.treinos == 1) "treino" else "treinos") +
                    " (" + Formatos.numero(arredondar(r.treinosPorSemana)) + "/semana" + variacao(r.treinosPorSemana, anterior?.treinosPorSemana) + ")",
                Formatos.kg(r.volumePorSemana) + "/semana" + variacao(r.volumePorSemana, anterior?.volumePorSemana),
                "${r.recordes} " + if (r.recordes == 1) "recorde" else "recordes",
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (medidas != null) {
            Text("Medidas: $medidas", style = MaterialTheme.typography.bodySmall)
        }
        if (cargas != null) {
            Text("Cargas: $cargas", style = MaterialTheme.typography.bodySmall)
        }
        if (suplementos != null) {
            Text("Suplementos: $suplementos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun arredondar(v: Double) = (v * 10).roundToInt() / 10.0

/** "Peso 65 → 63,5 kg (−1,5 kg) · Cintura 80 → 78 cm (−2 cm)"; nulo sem dois registros no ciclo. */
fun textoMedidasCiclo(ciclo: CicloTreino.Ciclo, medidas: List<Medida>): String? =
    CicloTreino.medidas(ciclo, medidas, CiclosApp.hoje())
        .filter { !it.campo.ladoEsquerdo }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ") { m ->
            m.campo.rotulo + " " + Formatos.numero(m.inicio) + " → " + formatarMedida(m.campo, m.fim) +
                " (" + formatarVariacao(m.campo, m.diferenca) + ")"
        }

/** "Supino 32 → 35 kg · Rosca 10 → 12 kg" (primeiro e ultimo treino do ciclo); nulo sem repeticao. */
fun textoCargasCiclo(ciclo: CicloTreino.Ciclo, dados: DadosTreino, limite: Int = 3): String? =
    CicloTreino.cargas(ciclo, dados.historico, CiclosApp.hoje(), CiclosApp::diaDe, limite)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ") { c ->
            dados.catalogo.nomeExercicio(c.exercicioId) + " " + Formatos.numero(c.inicioKg) + " → " + Formatos.kg(c.fimKg)
        }

/** " ↑12%" contra o ciclo anterior; vazio sem base. */
private fun variacao(atual: Double, anterior: Double?): String {
    val pct = anterior?.let { Evolucao.variacaoPct(atual, it) } ?: return ""
    val r = pct.roundToInt()
    return when {
        r > 0 -> " ↑$r%"
        r < 0 -> " ↓${-r}%"
        else -> " ="
    }
}
