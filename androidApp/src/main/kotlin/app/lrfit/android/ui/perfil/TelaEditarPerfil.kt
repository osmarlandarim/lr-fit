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
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import app.lrfit.android.ui.AvisoRascunho
import app.lrfit.android.ui.GuardarRascunho
import app.lrfit.android.ui.Rascunhos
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
    val contexto = LocalContext.current
    // Campos como texto, para comparar com o salvo e guardar o rascunho.
    val inicial = remember(perfil) {
        mapOf(
            "nome" to perfil.nome.orEmpty(),
            "nascimento" to perfil.nascimento.orEmpty(),
            "sexo" to perfil.sexo?.name.orEmpty(),
            "altura" to perfil.alturaCm?.let(Formatos::numero).orEmpty(),
            "objetivos" to perfil.objetivos.joinToString(",") { it.name },
            "descanso" to perfil.descansoPadraoS.toString(),
            "meta" to perfil.metaTreinosSemana?.toString().orEmpty(),
        )
    }
    val rascunho = remember(perfil) {
        Rascunhos.ler(contexto, CHAVE_RASCUNHO)?.let(Rascunhos::lerMapa)?.takeIf { it.keys == inicial.keys && it != inicial }
    }
    var recuperado by remember(perfil) { mutableStateOf(rascunho != null) }
    val origem = rascunho ?: inicial
    var nome by rememberSaveable { mutableStateOf(origem.getValue("nome")) }
    var nascimento by rememberSaveable { mutableStateOf(origem.getValue("nascimento").ifEmpty { null }) }
    var sexo by rememberSaveable { mutableStateOf(origem.getValue("sexo").ifEmpty { null }?.let { n -> Sexo.entries.firstOrNull { it.name == n } }) }
    var altura by rememberSaveable { mutableStateOf(origem.getValue("altura")) }
    // Nomes separados por virgula, na ordem em que foram marcados (salvavel no Bundle)
    var objetivos by rememberSaveable { mutableStateOf(origem.getValue("objetivos")) }
    val objetivosLista = objetivos.split(",").filter { it.isNotEmpty() }.mapNotNull { n -> Objetivo.entries.firstOrNull { it.name == n } }
    var descanso by rememberSaveable { mutableStateOf(origem.getValue("descanso")) }
    var meta by rememberSaveable { mutableStateOf(origem.getValue("meta")) }
    var confirmarSaida by rememberSaveable { mutableStateOf(false) }

    val atual = mapOf(
        "nome" to nome, "nascimento" to nascimento.orEmpty(), "sexo" to sexo?.name.orEmpty(), "altura" to altura,
        "objetivos" to objetivos, "descanso" to descanso, "meta" to meta,
    )
    val alterado = atual != inicial
    GuardarRascunho(CHAVE_RASCUNHO, if (alterado) Rascunhos.mapa(atual) else null)
    fun voltarAoSalvo() {
        nome = inicial.getValue("nome")
        nascimento = perfil.nascimento
        sexo = perfil.sexo
        altura = inicial.getValue("altura")
        objetivos = inicial.getValue("objetivos")
        descanso = inicial.getValue("descanso")
        meta = inicial.getValue("meta")
        recuperado = false
    }
    val sair = { if (alterado) confirmarSaida = true else aoVoltar() }
    BackHandler(onBack = sair)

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
                    IconButton(onClick = sair) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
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
            if (recuperado) AvisoRascunho("Descartar e voltar ao salvo", ::voltarAoSalvo)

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
    if (confirmarSaida) {
        AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Descartar as alterações?") },
            text = { Text("As mudanças no perfil não foram salvas.") },
            confirmButton = { TextButton(onClick = { confirmarSaida = false; aoVoltar() }) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { confirmarSaida = false }) { Text("Continuar editando") } },
        )
    }
}

private const val CHAVE_RASCUNHO = "perfil"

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
