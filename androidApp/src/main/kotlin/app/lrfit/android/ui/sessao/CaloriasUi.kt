package app.lrfit.android.ui.sessao

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.lrfit.android.ui.historico.Datas
import app.lrfit.shared.domain.Calorias
import app.lrfit.shared.domain.Cardio
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Medida
import app.lrfit.shared.domain.Sessao

/** Peso da usuaria no dia do treino (ultima medida ate esse dia). */
fun pesoNoDia(medidas: List<Medida>, dataMillis: Long): Double? =
    Calorias.pesoEm(medidas, Datas.formatar(dataMillis, "yyyy-MM-dd"))

/** Estimativa de calorias de uma sessao do historico. */
fun caloriasDaSessao(sessao: Sessao, medidas: List<Medida>, catalogo: Map<String, Exercicio>): Int? {
    val fim = sessao.fimMillis ?: sessao.series.maxOfOrNull { it.feitaEmMillis } ?: return null
    return Calorias.estimar(fim - sessao.inicioMillis, pesoNoDia(medidas, sessao.inicioMillis), Cardio.tempoMillis(sessao.series, catalogo))
}

fun textoCalorias(kcal: Int): String = "≈ " + "%,d".format(kcal).replace(',', '.') + " kcal"

/** Explica de onde vem o numero, ou como passar a ver. */
@Composable
fun NotaCalorias(kcal: Int?, modifier: Modifier = Modifier) {
    Text(
        if (kcal != null) {
            "Calorias: estimativa pela duração do treino (com o cardio contando mais) e pelo seu peso."
        } else {
            "Registre seu peso em Perfil › Medidas para ver a estimativa de calorias."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
