package app.lrfit.android.ui.sessao

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.lrfit.android.ui.historico.Datas
import app.lrfit.shared.domain.Batimentos
import app.lrfit.shared.domain.Calorias
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.domain.Perfil
import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.Sessao

/** Peso da usuaria no dia do treino (ultima medida ate esse dia). */
fun pesoNoDia(medidas: List<Medida>, dataMillis: Long): Double? =
    Calorias.pesoEm(medidas, Datas.formatar(dataMillis, "yyyy-MM-dd"))

/** Calorias do treino e se vieram dos batimentos (RF13) ou da estimativa por duracao e peso. */
data class CaloriasTreino(val kcal: Int?, val pelosBatimentos: Boolean = false)

/**
 * Com frequencia cardiaca media e sexo e nascimento no perfil, calcula pelos batimentos;
 * senao, estima pela duracao e pelo peso.
 */
fun caloriasDoTreino(
    duracaoMillis: Long,
    cardioMillis: Long,
    inicioMillis: Long,
    fcMedia: Int?,
    medidas: List<Medida>,
    perfil: Perfil?,
): CaloriasTreino {
    val peso = pesoNoDia(medidas, inicioMillis)
    val idade = perfil?.nascimento?.let { Corpo.idade(it, Datas.formatar(inicioMillis, "yyyy-MM-dd")) }
    Batimentos.calorias(duracaoMillis, fcMedia, peso, idade, perfil?.sexo)?.let { return CaloriasTreino(it, pelosBatimentos = true) }
    return CaloriasTreino(Calorias.estimar(duracaoMillis, peso, cardioMillis))
}

/** Calorias de uma sessao do historico. */
fun caloriasDaSessaoUi(sessao: Sessao, medidas: List<Medida>, catalogo: Map<String, Exercicio>, perfil: Perfil?): CaloriasTreino {
    val fim = sessao.fimMillis ?: sessao.series.maxOfOrNull { it.feitaEmMillis } ?: return CaloriasTreino(null)
    return caloriasDoTreino(fim - sessao.inicioMillis, Cardio.tempoMillis(sessao.series, catalogo), sessao.inicioMillis, sessao.fcMedia, medidas, perfil)
}

fun caloriasDaSessao(sessao: Sessao, medidas: List<Medida>, catalogo: Map<String, Exercicio>, perfil: Perfil? = null): Int? =
    caloriasDaSessaoUi(sessao, medidas, catalogo, perfil).kcal

/** RF13 — "Frequência cardíaca: média 120 · máxima 158 bpm". */
fun textoFrequencia(media: Int, maxima: Int?): String =
    "Frequência cardíaca: média $media" + (maxima?.let { " · máxima $it" } ?: "") + " bpm"

fun textoCalorias(kcal: Int): String = "≈ " + "%,d".format(kcal).replace(',', '.') + " kcal"

/** Explica de onde vem o numero, ou como passar a ver. */
@Composable
fun NotaCalorias(kcal: Int?, modifier: Modifier = Modifier, pelosBatimentos: Boolean = false) {
    Text(
        if (kcal != null && pelosBatimentos) {
            "Calorias: pelos batimentos do relógio, com seu peso, idade e sexo."
        } else if (kcal != null) {
            "Calorias: estimativa pela duração do treino (com o cardio contando mais) e pelo seu peso."
        } else {
            "Registre seu peso em Perfil › Medidas para ver a estimativa de calorias."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
