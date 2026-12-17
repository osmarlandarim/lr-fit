package app.lrfit.android.ui.ficha

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.auth.BotaoPrincipal
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.exercicios.CampoFotoAparelho
import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.treino.Catalogo

/** Cardio (tempo e distancia) fica para os exercicios do catalogo. */
internal val NOMES_MEDIDA = linkedMapOf(
    TipoMedida.CARGA_REPS to "Carga e repetições",
    TipoMedida.REPS to "Só repetições",
    TipoMedida.TEMPO to "Tempo (segundos)",
)

internal val NOMES_EQUIPAMENTO = linkedMapOf(
    Equipamento.HALTER to "Halter",
    Equipamento.BARRA to "Barra",
    Equipamento.MAQUINA to "Máquina",
    Equipamento.CABO to "Cabo / polia",
    Equipamento.PESO_CORPORAL to "Peso do corpo",
    Equipamento.KETTLEBELL to "Kettlebell",
    Equipamento.OUTRO to "Outro",
)

/** RF01 — Cadastro de um exercicio que nao esta no catalogo. Fica so na conta da usuaria. */
@Composable
fun TelaNovoExercicio(
    ui: NovoExercicioUi,
    catalogo: Catalogo,
    vm: EditorFichaViewModel,
    aoSalvar: () -> Unit,
    textoSalvar: String = "Salvar e adicionar ao treino",
) = FormularioExercicio(
    titulo = "Novo exercício",
    ui = ui,
    catalogo = catalogo,
    aoMudar = vm::editarNovoExercicio,
    textoSalvar = textoSalvar,
    aoSalvar = aoSalvar,
    aoVoltar = vm::fecharNovoExercicio,
)

/** Formulario de exercicio proprio, usado no cadastro e na edicao ([rodape]: acoes extras). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioExercicio(
    titulo: String,
    ui: NovoExercicioUi,
    catalogo: Catalogo,
    aoMudar: ((NovoExercicioUi) -> NovoExercicioUi) -> Unit,
    textoSalvar: String,
    aoSalvar: () -> Unit,
    aoVoltar: () -> Unit,
    rodape: @Composable () -> Unit = {},
) {
    BackHandler(onBack = aoVoltar)
    val musculos = catalogo.musculos.values.sortedBy { it.nome }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) {
                        Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ui.erro != null) Mensagem(ui.erro, erro = true)

            OutlinedTextField(
                value = ui.nome,
                onValueChange = { t -> aoMudar { it.copy(nome = t.take(80)) } },
                label = { Text("Nome do exercício") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Músculo principal", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                musculos.forEach { m ->
                    FilterChip(
                        selected = ui.musculoPrincipal == m.id,
                        onClick = {
                            aoMudar { it.copy(musculoPrincipal = m.id, secundarios = it.secundarios - m.id) }
                        },
                        label = { Text(m.nome) },
                    )
                }
            }

            Text("Músculos secundários (opcional)", style = MaterialTheme.typography.titleSmall)
            Text(
                "Ajudam a mostrar os músculos trabalhados no resumo do treino.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                musculos.filter { it.id != ui.musculoPrincipal }.forEach { m ->
                    FilterChip(
                        selected = m.id in ui.secundarios,
                        onClick = {
                            aoMudar {
                                it.copy(secundarios = if (m.id in it.secundarios) it.secundarios - m.id else it.secundarios + m.id)
                            }
                        },
                        label = { Text(m.nome) },
                    )
                }
            }

            Text("Equipamento", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOMES_EQUIPAMENTO.forEach { (eq, nome) ->
                    FilterChip(selected = ui.equipamento == eq, onClick = { aoMudar { it.comEquipamento(eq) } }, label = { Text(nome) })
                }
            }

            Text("Como anotar as séries", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOMES_MEDIDA.forEach { (m, nome) ->
                    FilterChip(selected = ui.medida == m, onClick = { aoMudar { it.copy(medida = m) } }, label = { Text(nome) })
                }
            }
            FilterChip(
                selected = ui.funcional,
                onClick = { aoMudar { it.copy(funcional = !it.funcional) } },
                label = { Text("Exercício funcional") },
            )

            if (ui.medida == TipoMedida.CARGA_REPS) OutlinedTextField(
                value = ui.incrementoTexto,
                onValueChange = { t ->
                    if (t.length <= 5 && t.all { it.isDigit() || it == ',' || it == '.' }) {
                        aoMudar { it.copy(incrementoTexto = t) }
                    }
                },
                label = { Text("Incremento de peso (kg)") },
                supportingText = { Text("Quanto os botões − e + mudam o peso durante o treino.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = ui.descricao,
                onValueChange = { t -> aoMudar { it.copy(descricao = t.take(600)) } },
                label = { Text("Como fazer (opcional)") },
                supportingText = { Text("Posição, movimento e cuidados. Aparece no ícone ⓘ do exercício.") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            CampoFotoAparelho(ui, aoMudar)

            BotaoPrincipal(texto = textoSalvar, carregando = ui.salvando, aoClicar = aoSalvar)
            rodape()
        }
    }
}
