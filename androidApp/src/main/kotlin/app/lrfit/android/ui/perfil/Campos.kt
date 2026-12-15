package app.lrfit.android.ui.perfil

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.lrfit.android.ui.historico.Datas
import java.time.LocalDate

private const val DIA_MS = 86_400_000L

/** Campo numerico com virgula ou ponto; [sufixo] mostra a unidade. */
@Composable
fun CampoDecimal(
    rotulo: String,
    texto: String,
    aoMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    sufixo: String? = null,
    decimal: Boolean = true,
) {
    OutlinedTextField(
        value = texto,
        onValueChange = { t ->
            val ok = t.length <= 6 && t.all { it.isDigit() || (decimal && (it == ',' || it == '.')) }
            if (ok) aoMudar(t)
        },
        label = { Text(rotulo) },
        suffix = sufixo?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

/** Campo de data (ISO "yyyy-MM-dd") que abre o calendario ao tocar. Datas futuras ficam bloqueadas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoData(
    rotulo: String,
    data: String?,
    aoMudar: (String?) -> Unit,
    modifier: Modifier = Modifier,
    permitirVazio: Boolean = false,
) {
    var aberto by rememberSaveable { mutableStateOf(false) }
    val toque = remember { MutableInteractionSource() }
    LaunchedEffect(toque) {
        toque.interactions.collect { if (it is PressInteraction.Release) aberto = true }
    }
    OutlinedTextField(
        value = data?.let { Datas.formatar(LocalDate.parse(it), "dd/MM/yyyy") } ?: "",
        onValueChange = {},
        readOnly = true,
        label = { Text(rotulo) },
        placeholder = { Text("Toque para escolher") },
        singleLine = true,
        interactionSource = toque,
        modifier = modifier,
    )
    if (aberto) {
        val hojeMs = LocalDate.now().toEpochDay() * DIA_MS
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = data?.let { LocalDate.parse(it).toEpochDay() * DIA_MS },
            initialDisplayedMonthMillis = data?.let { LocalDate.parse(it).toEpochDay() * DIA_MS } ?: hojeMs,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= hojeMs
                override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
            },
        )
        DatePickerDialog(
            onDismissRequest = { aberto = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { aoMudar(LocalDate.ofEpochDay(it / DIA_MS).toString()) }
                    aberto = false
                }) { Text("OK") }
            },
            dismissButton = {
                if (permitirVazio && data != null) {
                    TextButton(onClick = { aoMudar(null); aberto = false }) { Text("Limpar") }
                } else {
                    TextButton(onClick = { aberto = false }) { Text("Cancelar") }
                }
            },
        ) {
            DatePicker(state = estado)
        }
    }
}
