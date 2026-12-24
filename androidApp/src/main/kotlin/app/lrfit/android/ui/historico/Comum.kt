package app.lrfit.android.ui.historico

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.shared.domain.Sessao
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Datas no fuso do aparelho, em portugues. */
object Datas {
    private val ptBr = Locale.forLanguageTag("pt-BR")
    val zona: ZoneId get() = ZoneId.systemDefault()

    fun dia(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zona).toLocalDate()
    fun formatar(millis: Long, padrao: String): String = DateTimeFormatter.ofPattern(padrao, ptBr).format(Instant.ofEpochMilli(millis).atZone(zona))
    fun formatar(data: LocalDate, padrao: String): String = DateTimeFormatter.ofPattern(padrao, ptBr).format(data)
    fun inicio(data: LocalDate): Long = data.atStartOfDay(zona).toInstant().toEpochMilli()

    /** Segunda-feira 00:00 da semana do instante. */
    val inicioDaSemana: (Long) -> Long = { millis -> inicio(dia(millis).with(DayOfWeek.MONDAY)) }
}

/**
 * Cor de cada treino da ficha, na ordem A, B, C... (paleta categorica validada para daltonismo,
 * com a letra sempre junto da cor). Treino fora da ficha atual = cinza.
 */
object CoresTreino {
    private val claro = listOf(0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647)
    private val escuro = listOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263)
    private const val AMARELO = 3

    @Composable
    fun cor(dados: DadosTreino, treinoId: String?): Color {
        val i = indice(dados, treinoId) ?: return MaterialTheme.colorScheme.outline
        val paleta = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) escuro else claro
        return Color(paleta[i % paleta.size])
    }

    /** Texto em cima da cor: preto no amarelo, branco nas demais. */
    @Composable
    fun texto(dados: DadosTreino, treinoId: String?): Color {
        val i = indice(dados, treinoId)
        val escuroTema = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        return if (i != null && i % 8 == AMARELO && !escuroTema) Color(0xFF0B0B0B) else Color.White
    }

    private fun indice(dados: DadosTreino, treinoId: String?): Int? =
        dados.ficha?.treinos?.indexOfFirst { it.id == treinoId }?.takeIf { treinoId != null && it >= 0 }
}

fun DadosTreino.nomeTreino(treinoId: String?): String =
    ficha?.treinos?.firstOrNull { it.id == treinoId }?.let { "Treino ${it.nome}" } ?: "Treino"

/** Nome da sessao: treino da ficha, tipo de dia (RF02), a atividade (pedal importado...) ou "Treino livre". */
fun DadosTreino.nomeSessao(sessao: Sessao): String =
    if (sessao.treinoId != null) nomeTreino(sessao.treinoId)
    else sessao.tipoDia?.let { id -> catalogo.tiposDia.firstOrNull { it.id == id }?.nome } ?: atividadeUnica(sessao) ?: "Treino livre"

/** Treino de um exercicio de cardio so (pedal ou corrida importados do .FIT, por exemplo): o nome dele. */
private fun DadosTreino.atividadeUnica(sessao: Sessao): String? {
    val id = sessao.series.map { it.exercicioId }.distinct().singleOrNull() ?: return null
    return catalogo.exercicios[id]?.takeIf { it.cardio }?.nome
}

/** Treino so de cardio (pedal, corrida...): mostra distancia em vez de series e volume. */
fun DadosTreino.soCardio(sessao: Sessao): Boolean =
    sessao.series.isNotEmpty() && sessao.series.all { catalogo.exercicios[it.exercicioId]?.cardio == true }

fun DadosTreino.letraTreino(treinoId: String?): String =
    ficha?.treinos?.firstOrNull { it.id == treinoId }?.nome ?: "•"

/** Fim usado para a duracao: o registrado ou, se faltar, a ultima serie. */
fun Sessao.fimOuUltimaSerie(): Long = fimMillis ?: series.maxOfOrNull { it.feitaEmMillis } ?: inicioMillis

@Composable
fun Bolinha(cor: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).background(cor, CircleShape))
}

/** Cartao de uma sessao no historico (lista e dia com mais de um treino). */
@Composable
fun CartaoSessao(sessao: Sessao, dados: DadosTreino, aoAbrir: () -> Unit) {
    Card(onClick = aoAbrir, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(36.dp).background(CoresTreino.cor(dados, sessao.treinoId), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(dados.letraTreino(sessao.treinoId), color = CoresTreino.texto(dados, sessao.treinoId), style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "${dados.nomeSessao(sessao)} · ${Datas.formatar(sessao.inicioMillis, "EEE, dd/MM")}",
                    style = MaterialTheme.typography.titleSmall,
                )
                val recordes = sessao.series.count { it.recorde }
                val cardio = dados.soCardio(sessao)
                val km = sessao.series.sumOf { it.distanciaKm ?: 0.0 }
                Text(
                    listOfNotNull(
                        Formatos.duracao(sessao.fimOuUltimaSerie() - sessao.inicioMillis),
                        when {
                            sessao.series.isEmpty() -> "só tempo"
                            cardio -> null
                            else -> "${sessao.series.size} séries"
                        },
                        "${Formatos.numero(km)} km".takeIf { cardio && km > 0 },
                        Formatos.kg(sessao.volumeTotalKg).takeIf { sessao.series.isNotEmpty() && !cardio },
                        recordes.takeIf { it > 0 }?.let { if (it == 1) "1 recorde" else "$it recordes" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (sessao.series.any { it.recorde }) {
                Icon(painterResource(R.drawable.ic_trofeu), contentDescription = "Bateu recorde", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
