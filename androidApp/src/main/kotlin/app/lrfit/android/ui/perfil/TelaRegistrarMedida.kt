package app.lrfit.android.ui.perfil

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.shared.domain.CampoMedida
import app.lrfit.shared.domain.Medida
import java.time.LocalDate

/** RF09 / RF15 — Novo registro de peso e medidas, ou edicao de um existente ([existente]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaRegistrarMedida(
    existente: Medida?,
    novoId: () -> String,
    salvando: Boolean,
    erro: String?,
    aoSalvar: (Medida) -> Unit,
    aoApagar: (String) -> Unit,
    aoVoltar: () -> Unit,
    /** RF15 — Ja mede os dois lados (preferencia salva ou registros com o lado esquerdo). */
    doisLadosInicial: Boolean = false,
) {
    BackHandler(onBack = aoVoltar)
    val contexto = LocalContext.current
    var doisLados by rememberSaveable {
        mutableStateOf(doisLadosInicial || (existente != null && CampoMedida.usaDoisLados(listOf(existente))))
    }
    val id by rememberSaveable { mutableStateOf(existente?.id ?: novoId()) }
    var data by rememberSaveable { mutableStateOf(existente?.data ?: LocalDate.now().toString()) }
    // Texto de cada campo, na ordem de CampoMedida
    var textos by rememberSaveable {
        mutableStateOf(CampoMedida.entries.map { c -> existente?.let { c.valor(it) }?.let(Formatos::numero).orEmpty() })
    }
    var confirmarApagar by rememberSaveable { mutableStateOf(false) }

    // Sem os dois lados, o lado esquerdo nao e gravado.
    fun montar(): Medida = CampoMedida.entries.foldIndexed(Medida(id, data)) { i, m, c ->
        c.com(m, if (c.ladoEsquerdo && !doisLados) null else Formatos.lerNumero(textos[i]))
    }
    val aoMudar: (CampoMedida, String) -> Unit = { c, t -> textos = textos.toMutableList().also { it[c.ordinal] = t } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existente == null) "Registrar medidas" else "Editar registro") },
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
            CampoData("Data", data, { if (it != null) data = it }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CampoDe(CampoMedida.PESO, textos, aoMudar, Modifier.weight(1f))
                CampoDe(CampoMedida.GORDURA, textos, aoMudar, Modifier.weight(1f))
            }
            Text("Medidas", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
            Text(
                if (doisLados) "Preencha só o que mediu. Braço, antebraço, coxa e panturrilha têm o lado direito e o esquerdo."
                else "Preencha só o que mediu. Meça sempre do mesmo jeito e no mesmo lado do corpo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Medir esquerdo e direito", modifier = Modifier.weight(1f))
                Switch(checked = doisLados, onCheckedChange = {
                    doisLados = it
                    PreferenciaMedidas.salvarDoisLados(contexto, it)
                })
            }
            // Do pescoco a panturrilha, dois por linha; com os dois lados, direito e esquerdo juntos.
            linhasDeMedidas(doisLados).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    linha.forEach { CampoDe(it, textos, aoMudar, Modifier.weight(1f), doisLados) }
                    if (linha.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Button(onClick = { aoSalvar(montar()) }, enabled = !salvando, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Salvar")
            }
            if (existente != null) {
                TextButton(onClick = { confirmarApagar = true }, enabled = !salvando, modifier = Modifier.fillMaxWidth()) {
                    Text("Apagar registro", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmarApagar && existente != null) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Apagar este registro?") },
            text = { Text("O peso e as medidas desta data serão apagados.") },
            confirmButton = { TextButton(onClick = { confirmarApagar = false; aoApagar(existente.id) }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { confirmarApagar = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun CampoDe(c: CampoMedida, textos: List<String>, aoMudar: (CampoMedida, String) -> Unit, modifier: Modifier, doisLados: Boolean = false) {
    CampoDecimal(c.rotulo(doisLados), textos[c.ordinal], { aoMudar(c, it) }, modifier, sufixo = c.unidade)
}

/** Linhas do formulario: dois campos por linha; com os dois lados, cada par direito/esquerdo numa linha. */
private fun linhasDeMedidas(doisLados: Boolean): List<List<CampoMedida>> {
    val linhas = mutableListOf<List<CampoMedida>>()
    val soltos = mutableListOf<CampoMedida>()
    fun descarregar() { linhas += soltos.chunked(2); soltos.clear() }
    CampoMedida.entries.filter { it.unidade == "cm" && !it.ladoEsquerdo }.forEach { c ->
        val esq = c.esquerdo
        if (doisLados && esq != null) { descarregar(); linhas += listOf(c, esq) } else soltos += c
    }
    descarregar()
    return linhas
}

/** RF15 — Preferencia de medir os dois lados (fica no aparelho). */
object PreferenciaMedidas {
    private fun prefs(c: Context) = c.getSharedPreferences("medidas", Context.MODE_PRIVATE)

    /** Nulo se a usuaria nunca escolheu. */
    fun doisLados(c: Context): Boolean? = prefs(c).takeIf { it.contains("dois_lados") }?.getBoolean("dois_lados", false)

    fun salvarDoisLados(c: Context, valor: Boolean) = prefs(c).edit().putBoolean("dois_lados", valor).apply()
}
