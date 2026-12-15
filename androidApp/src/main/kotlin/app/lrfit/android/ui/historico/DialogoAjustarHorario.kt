package app.lrfit.android.ui.historico

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.lrfit.shared.domain.AjusteSessao
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * RF08 — Data, hora de inicio e duracao de um treino ja feito (ex.: o de ontem, registrado hoje).
 * [aoSalvar] recebe inicio e fim em millis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoAjustarHorario(
    inicioMillis: Long,
    duracaoMillis: Long,
    salvando: Boolean,
    erro: String?,
    aoSalvar: (inicio: Long, fim: Long) -> Unit,
    aoCancelar: () -> Unit,
) {
    val zona = ZoneId.systemDefault()
    val inicio = Instant.ofEpochMilli(inicioMillis).atZone(zona)
    var data by rememberSaveable { mutableStateOf(inicio.toLocalDate().toEpochDay()) }
    var escolhendoData by rememberSaveable { mutableStateOf(false) }
    val hora = rememberTimePickerState(initialHour = inicio.hour, initialMinute = inicio.minute, is24Hour = true)
    var duracao by rememberSaveable { mutableStateOf(((duracaoMillis + 30_000) / 60_000).coerceAtLeast(1).toString()) }
    var erroLocal by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!salvando) aoCancelar() },
        title = { Text("Data e duração do treino") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Use para registrar um treino feito em outro dia. As séries continuam no treino.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { escolhendoData = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Dia: " + LocalDate.ofEpochDay(data).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                }
                Text("Começou às", style = MaterialTheme.typography.labelLarge)
                TimeInput(state = hora)
                OutlinedTextField(
                    value = duracao,
                    onValueChange = { t -> if (t.length <= 3 && t.all { it.isDigit() }) duracao = t },
                    label = { Text("Duração (minutos)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                (erroLocal ?: erro)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            if (salvando) {
                CircularProgressIndicator()
            } else {
                TextButton(onClick = {
                    val novoInicio = LocalDate.ofEpochDay(data).atTime(LocalTime.of(hora.hour, hora.minute))
                        .atZone(zona).toInstant().toEpochMilli()
                    val minutos = duracao.toIntOrNull()
                    erroLocal = AjusteSessao.validar(novoInicio, minutos, System.currentTimeMillis())
                    if (erroLocal == null) aoSalvar(novoInicio, AjusteSessao.fim(novoInicio, minutos!!))
                }) { Text("Salvar") }
            }
        },
        dismissButton = { TextButton(onClick = aoCancelar, enabled = !salvando) { Text("Cancelar") } },
    )

    if (escolhendoData) {
        // O DatePicker trabalha em UTC: meia-noite UTC do dia escolhido.
        val hoje = LocalDate.now(zona)
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(data).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(hoje)
            },
        )
        DatePickerDialog(
            onDismissRequest = { escolhendoData = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let {
                        data = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        erroLocal = null
                    }
                    escolhendoData = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { escolhendoData = false }) { Text("Cancelar") } },
        ) { DatePicker(state = estado) }
    }
}
