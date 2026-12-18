package app.lrfit.android.ui.exercicios

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.ficha.FormularioExercicio
import app.lrfit.android.ui.ficha.NovoExercicioUi
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.treino.Catalogo

internal fun Equipamento.rotulo() = when (this) {
    Equipamento.HALTER -> "Halter"
    Equipamento.BARRA -> "Barra"
    Equipamento.MAQUINA -> "Máquina"
    Equipamento.CABO -> "Cabo / polia"
    Equipamento.PESO_CORPORAL -> "Peso do corpo"
    Equipamento.KETTLEBELL -> "Kettlebell"
    Equipamento.OUTRO -> "Outro"
}

/** Exercicios criados pela usuaria e ainda na lista de escolha. */
fun Catalogo.proprios(): List<Exercicio> =
    exercicios.values.filter { it.proprio && !it.arquivado }.sortedBy { it.nome.lowercase() }

/** RF01 — Lista dos exercicios criados pela usuaria. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaMeusExercicios(
    catalogo: Catalogo,
    aviso: String?,
    offline: Boolean,
    aoAbrir: (Exercicio) -> Unit,
    aoVoltar: () -> Unit,
) {
    BackHandler(onBack = aoVoltar)
    val lista = catalogo.proprios()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Meus exercícios") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (aviso != null) item { Box16 { Mensagem(aviso, erro = false) } }
            if (offline) {
                item {
                    Box16 {
                        Text(
                            "Sem internet: para editar ou excluir, conecte-se.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (lista.isEmpty()) {
                item {
                    Box16 {
                        Text(
                            "Você ainda não criou exercícios. Ao montar a ficha, quando não encontrar um exercício " +
                                "na lista, use \"Criar exercício\"; ele aparece aqui para editar ou excluir.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(lista, key = { it.id }) { e ->
                ListItem(
                    supportingContent = { Text("${catalogo.nomeMusculo(e.musculoPrincipal)} · ${e.equipamento.rotulo()}") },
                    trailingContent = { Icon(painterResource(R.drawable.ic_proximo), contentDescription = null) },
                    modifier = Modifier.clickable(enabled = !offline) { aoAbrir(e) },
                ) {
                    Text(e.nome)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun Box16(conteudo: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { conteudo() }
}

/** RF01 — Edicao de um exercicio proprio, com a opcao de excluir. */
@Composable
fun TelaEditarExercicio(
    exercicio: Exercicio,
    form: NovoExercicioUi,
    catalogo: Catalogo,
    aoMudar: ((NovoExercicioUi) -> NovoExercicioUi) -> Unit,
    aoSalvar: () -> Unit,
    aoExcluir: () -> Unit,
    aoVoltar: () -> Unit,
) {
    var confirmar by rememberSaveable { mutableStateOf(false) }
    FormularioExercicio(
        titulo = "Editar exercício",
        ui = form,
        catalogo = catalogo,
        aoMudar = aoMudar,
        textoSalvar = "Salvar",
        aoSalvar = aoSalvar,
        aoVoltar = aoVoltar,
        chaveRascunho = "exercicio:" + exercicio.id,
        rodape = {
            Text(
                "A mudança vale para a ficha e para todos os treinos já registrados com este exercício.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { confirmar = true }, enabled = !form.salvando, modifier = Modifier.fillMaxWidth()) {
                Text("Excluir exercício", color = MaterialTheme.colorScheme.error)
            }
        },
    )
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("Excluir \"${exercicio.nome}\"?") },
            text = {
                Text(
                    "Se ele nunca foi usado, será apagado. Se já está na ficha ou em algum treino, ele sai das listas " +
                        "de escolha, mas o histórico, os gráficos e os recordes continuam com ele.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmar = false; aoExcluir() }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } },
        )
    }
}
