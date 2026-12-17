package app.lrfit.android.ui.treino

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import app.lrfit.android.R
import androidx.compose.ui.unit.dp
import app.lrfit.android.ui.exercicios.DetalheExercicio
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.treino.Catalogo
import java.text.Normalizer

/**
 * Lista de exercicios para escolher um: usada ao montar a ficha (catalogo inteiro, com busca e
 * filtro por musculo) e na troca durante o treino (RF03, so as alternativas).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaEscolherExercicio(
    titulo: String,
    exercicios: List<Exercicio>,
    catalogo: Catalogo,
    aoEscolher: (Exercicio) -> Unit,
    aoVoltar: () -> Unit,
    subtitulo: String? = null,
    filtrarPorMusculo: Boolean = true,
    /** Texto extra por exercicio, ex.: carga da ultima vez. */
    detalhe: (Exercicio) -> String? = { null },
    /** Quando informado, mostra "Criar exercício" com o texto buscado e o músculo filtrado. */
    aoCriar: ((busca: String, musculo: String?) -> Unit)? = null,
    /** Conteudo extra logo abaixo da busca e dos filtros (ex.: "Incluir também na ficha"). */
    cabecalho: (@Composable () -> Unit)? = null,
) {
    BackHandler(onBack = aoVoltar)
    var busca by rememberSaveable { mutableStateOf("") }
    var musculo by rememberSaveable { mutableStateOf<String?>(null) }
    var info by rememberSaveable { mutableStateOf<String?>(null) }

    val musculos = remember(exercicios) {
        exercicios.map { it.musculoPrincipal }.distinct().sortedBy { catalogo.nomeMusculo(it) }
    }
    val temFuncional = remember(exercicios) { exercicios.any { it.funcional } }
    val termo = normalizar(busca)
    val filtrados = exercicios.filter { e ->
        val doFiltro = when (musculo) {
            null -> true
            FILTRO_FUNCIONAL -> e.funcional
            else -> e.musculoPrincipal == musculo
        }
        // A busca tambem acha pelos outros nomes ("abdominal" acha a prancha, "kb" o kettlebell).
        doFiltro && (termo.isEmpty() || normalizar(e.nome).contains(termo) || e.sinonimos.any { normalizar(it).contains(termo) })
    }

    info?.let { id -> catalogo.exercicios[id]?.let { DetalheExercicio(it, catalogo) { info = null } } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(titulo)
                        if (subtitulo != null) {
                            Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = busca,
                onValueChange = { busca = it },
                label = { Text("Buscar exercício") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (filtrarPorMusculo && musculos.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(selected = musculo == null, onClick = { musculo = null }, label = { Text("Todos") })
                    }
                    if (temFuncional) {
                        item {
                            FilterChip(
                                selected = musculo == FILTRO_FUNCIONAL,
                                onClick = { musculo = if (musculo == FILTRO_FUNCIONAL) null else FILTRO_FUNCIONAL },
                                label = { Text("Funcional") },
                            )
                        }
                    }
                    items(musculos) { id ->
                        FilterChip(
                            selected = musculo == id,
                            onClick = { musculo = if (musculo == id) null else id },
                            label = { Text(catalogo.nomeMusculo(id)) },
                        )
                    }
                }
            }
            cabecalho?.invoke()
            if (filtrados.isEmpty()) {
                Text(
                    "Nenhum exercício encontrado.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (aoCriar != null) {
                    Button(
                        onClick = { aoCriar(busca, musculo.takeIf { it != FILTRO_FUNCIONAL }) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Text(if (busca.isBlank()) "Criar exercício" else "Criar exercício \"${busca.trim()}\"")
                    }
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(filtrados, key = { it.id }) { e ->
                    val extra = detalhe(e)
                    ListItem(
                        supportingContent = {
                            Text(listOfNotNull(catalogo.nomeMusculo(e.musculoPrincipal), extra).joinToString(" · "))
                        },
                        trailingContent = {
                            IconButton(onClick = { info = e.id }) {
                                Icon(painterResource(R.drawable.ic_info), contentDescription = "Como fazer ${e.nome}")
                            }
                        },
                        modifier = Modifier.clickable { aoEscolher(e) },
                    ) {
                        Text(e.nome)
                    }
                    HorizontalDivider()
                }
                if (aoCriar != null && filtrados.isNotEmpty()) {
                    item {
                        TextButton(
                            onClick = { aoCriar(busca, musculo.takeIf { it != FILTRO_FUNCIONAL }) },
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        ) {
                            Text("Não encontrou? Criar exercício")
                        }
                    }
                }
            }
        }
    }
}

private fun normalizar(texto: String): String =
    Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Valor do filtro que mostra os exercicios funcionais (de varios musculos). */
private const val FILTRO_FUNCIONAL = "_funcional"
