package app.lrfit.android.ui.perfil

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.shared.domain.Objetivo
import app.lrfit.shared.domain.Perfil
import app.lrfit.shared.domain.Sexo

/** RF09 — Edicao dos dados pessoais e das preferencias. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaEditarPerfil(
    perfil: Perfil,
    salvando: Boolean,
    erro: String?,
    aoSalvar: (Perfil) -> Unit,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    var nome by rememberSaveable { mutableStateOf(perfil.nome.orEmpty()) }
    var nascimento by rememberSaveable { mutableStateOf(perfil.nascimento) }
    var sexo by rememberSaveable { mutableStateOf(perfil.sexo) }
    var altura by rememberSaveable { mutableStateOf(perfil.alturaCm?.let(Formatos::numero).orEmpty()) }
    // Nomes separados por virgula, na ordem em que foram marcados (salvavel no Bundle)
    var objetivos by rememberSaveable { mutableStateOf(perfil.objetivos.joinToString(",") { it.name }) }
    val objetivosLista = objetivos.split(",").filter { it.isNotEmpty() }.map { Objetivo.valueOf(it) }
    var descanso by rememberSaveable { mutableStateOf(perfil.descansoPadraoS.toString()) }
    var meta by rememberSaveable { mutableStateOf(perfil.metaTreinosSemana?.toString().orEmpty()) }

    fun montar() = perfil.copy(
        nome = nome.trim().takeIf { it.isNotEmpty() },
        nascimento = nascimento,
        sexo = sexo,
        alturaCm = Formatos.lerNumero(altura),
        objetivos = objetivosLista,
        descansoPadraoS = descanso.toIntOrNull() ?: perfil.descansoPadraoS,
        metaTreinosSemana = meta.toIntOrNull(),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Editar perfil") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
                actions = {
                    if (salvando) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp))
                    } else {
                        TextButton(onClick = { aoSalvar(montar()) }) { Text("Salvar") }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (erro != null) Mensagem(erro, erro = true)

            Text("Dados pessoais", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = nome,
                onValueChange = { if (it.length <= 80) nome = it },
                label = { Text("Nome") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            CampoData("Data de nascimento", nascimento, { nascimento = it }, Modifier.fillMaxWidth(), permitirVazio = true)
            CampoDecimal("Altura", altura, { altura = it }, Modifier.fillMaxWidth(), sufixo = "cm")

            Text("Sexo", style = MaterialTheme.typography.labelLarge)
            Escolha(Sexo.entries, sexo, { it.rotulo }, "Prefiro não informar") { sexo = it }

            Text("Objetivos", style = MaterialTheme.typography.labelLarge)
            Text(
                "Marque um ou mais. O primeiro marcado é o principal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Objetivo.entries.forEach { o ->
                    val marcado = o in objetivosLista
                    FilterChip(
                        selected = marcado,
                        onClick = {
                            val nova = if (marcado) objetivosLista - o else objetivosLista + o
                            objetivos = nova.joinToString(",") { it.name }
                        },
                        label = { Text(o.rotulo) },
                    )
                }
            }

            Text(
                "Preferências",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CampoDecimal("Descanso padrão", descanso, { descanso = it }, Modifier.weight(1f), sufixo = "s", decimal = false)
                CampoDecimal("Meta por semana", meta, { meta = it }, Modifier.weight(1f), sufixo = "treinos", decimal = false)
            }
            Text(
                "O descanso padrão vale para os exercícios sem descanso definido na ficha. " +
                    "A meta é usada nas semanas seguidas do histórico; deixe vazio para contar qualquer semana com treino.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Chips de escolha unica com a opcao de deixar sem valor. */
@Composable
private fun <T> Escolha(opcoes: List<T>, atual: T?, rotulo: (T) -> String, rotuloVazio: String, aoEscolher: (T?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opcoes.forEach { o ->
            FilterChip(selected = atual == o, onClick = { aoEscolher(o) }, label = { Text(rotulo(o)) })
        }
        FilterChip(selected = atual == null, onClick = { aoEscolher(null) }, label = { Text(rotuloVazio) })
    }
}
