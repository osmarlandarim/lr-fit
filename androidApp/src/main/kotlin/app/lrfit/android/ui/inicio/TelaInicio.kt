package app.lrfit.android.ui.inicio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.historico.nomeSessao
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.treino.DadosTreino
import app.lrfit.android.ui.treino.TreinoUiState
import app.lrfit.shared.domain.Agenda
import app.lrfit.shared.domain.DiasSemana
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.domain.UltimaCarga
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class AcoesInicio(
    val aoRecarregar: () -> Unit,
    val aoEditarFicha: () -> Unit,
    /** RF01 — Escolher o PDF da ficha da treinadora. */
    val aoImportarPdf: () -> Unit,
    val aoIniciar: (Treino) -> Unit,
    /** Ver o treino sem iniciar (toque no cartao). */
    val aoVerTreino: (Treino) -> Unit,
    val aoContinuar: () -> Unit,
    /** RF02 — Treino pelo tipo do dia, sem usar a ficha. */
    val aoMontarTreino: () -> Unit,
    /** Treino funcional montado pelo app (exercicios funcionais variados). */
    val aoTreinoFuncional: () -> Unit,
    /** Perfil › Suplementos. */
    val aoSuplementos: () -> Unit = {},
)

/** RF15 — Cartao "Hora de registrar suas medidas" (lembrete vencido). */
class LembreteInicio(val texto: String, val aoRegistrar: () -> Unit, val aoAdiar: () -> Unit)

/** Inicio do app logado: treino de hoje, demais treinos da ficha e treino em andamento. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaInicio(
    /** Saudacao com o nome, quando informado no perfil. */
    subtitulo: String?,
    estado: TreinoUiState,
    lembreteMedidas: LembreteInicio?,
    iniciando: Boolean,
    erroAoIniciar: String?,
    acoes: AcoesInicio,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("LR-FIT")
                        if (subtitulo != null) {
                            Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
            )
        },
    ) { padding ->
        val dados = estado.dados
        when {
            estado.carregando && dados == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            dados == null -> Column(
                Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Mensagem(estado.erro ?: "Não foi possível carregar.", erro = true)
                Button(onClick = acoes.aoRecarregar) { Text("Tentar de novo") }
            }
            else -> Conteudo(dados, estado.pendentes, lembreteMedidas, iniciando, erroAoIniciar ?: estado.erro, acoes, Modifier.padding(padding))
        }
    }
}

@Composable
private fun Conteudo(dados: DadosTreino, pendentes: Long, lembrete: LembreteInicio?, iniciando: Boolean, erro: String?, acoes: AcoesInicio, modifier: Modifier) {
    val ficha = dados.ficha
    val sugestao = dados.treinoDoDia
    val aberta = dados.sessaoAberta
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (erro != null) item { Mensagem(erro, erro = true) }
        if (dados.offline || pendentes > 0) item { AvisoSincronizacao(dados, pendentes, acoes.aoRecarregar) }

        if (aberta != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Treino em andamento", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${dados.nomeSessao(aberta)} · começou às ${hora(aberta.inicioMillis)} · " +
                                "${aberta.series.size} séries feitas",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = acoes.aoContinuar) { Text("Continuar treino") }
                    }
                }
            }
        }

        if (lembrete != null && aberta == null) item { CartaoLembreteMedidas(lembrete) }
        if (ficha != null && aberta == null) {
            item { app.lrfit.android.ui.ciclo.CartaoCicloInicio(dados, acoes.aoEditarFicha, acoes.aoImportarPdf) }
        }
        if (aberta == null) item { app.lrfit.android.ui.suplementos.CartaoSuplementosHoje(dados, acoes.aoSuplementos) }

        if (ficha == null) {
            if (aberta == null) item { CartaoTipoDoDia(acoes) }
            if (aberta == null) item { CartaoFuncional(acoes) }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Monte sua ficha", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Importe o PDF da ficha da sua treinadora ou cadastre os treinos (A, B, C…) " +
                                "com os exercícios, séries e repetições.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = acoes.aoImportarPdf) { Text("Importar do PDF") }
                            OutlinedButton(onClick = acoes.aoEditarFicha) { Text("Criar manualmente") }
                        }
                    }
                }
            }
        } else {
            if (sugestao != null && aberta == null) {
                item {
                    Column {
                        Text("Treino de hoje", style = MaterialTheme.typography.titleLarge)
                        Text(
                            when (sugestao.motivo) {
                                Agenda.Motivo.AGENDADO -> "Marcado para hoje"
                                Agenda.Motivo.PROXIMO_DA_SEQUENCIA -> "Próximo da sequência"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item { CartaoTreinoDoDia(sugestao.treino, dados, iniciando, acoes) }
            }

            val outros = if (aberta != null) ficha.treinos else ficha.treinos.filter { it.id != sugestao?.treino?.id }
            if (outros.isNotEmpty()) {
                item { Text(if (aberta != null) "Treinos da ficha" else "Outros treinos", style = MaterialTheme.typography.titleLarge) }
                items(outros, key = { it.id ?: it.nome }) { treino ->
                    Card(onClick = { acoes.aoVerTreino(treino) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Treino " + treino.nome, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOf("${treino.itens.size} exercícios", DiasSemana.resumo(treino.diasSemana))
                                        .filter { it.isNotEmpty() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (aberta == null) {
                                OutlinedButton(onClick = { acoes.aoIniciar(treino) }, enabled = !iniciando) { Text("Iniciar") }
                            }
                        }
                    }
                }
            }

            if (aberta == null) item { CartaoTipoDoDia(acoes) }
            if (aberta == null) item { CartaoFuncional(acoes) }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = acoes.aoEditarFicha, modifier = Modifier.fillMaxWidth()) {
                        Text("Editar ficha (${ficha.nome})")
                    }
                    // RF01 — A cada ciclo a treinadora manda um PDF novo.
                    OutlinedButton(onClick = acoes.aoImportarPdf, modifier = Modifier.fillMaxWidth()) {
                        Text("Importar nova ficha do PDF")
                    }
                }
            }

            dados.historico.firstOrNull()?.let { ultima ->
                item {
                    Text(
                        "Último treino: ${dados.nomeSessao(ultima)} em ${data(ultima.inicioMillis)} · " +
                            (if (ultima.series.isEmpty()) "só tempo, ${Formatos.duracao((ultima.fimMillis ?: ultima.inicioMillis) - ultima.inicioMillis)}" else "${ultima.series.size} séries · ${Formatos.kg(ultima.volumeTotalKg)}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CartaoTreinoDoDia(treino: Treino, dados: DadosTreino, iniciando: Boolean, acoes: AcoesInicio) {
    Card(
        onClick = { acoes.aoVerTreino(treino) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Treino " + treino.nome, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_proximo), contentDescription = "Ver treino")
            }
            treino.itens.forEach { item ->
                val ultima = UltimaCarga.buscar(dados.historico, item.exercicioId)?.series?.firstOrNull()
                Row(Modifier.fillMaxWidth()) {
                    Text(dados.catalogo.nomeItem(item), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        ultima?.let { "Última: " + Formatos.serie(it) } ?: "${item.series} × ${item.repsAlvo ?: "—"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Button(
                onClick = { acoes.aoIniciar(treino) },
                enabled = !iniciando,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(if (iniciando) "Iniciando…" else "Iniciar treino")
            }
        }
    }
}

/** RF02 — Atalho para montar o treino pelo tipo do dia. */
@Composable
private fun CartaoTipoDoDia(acoes: AcoesInicio) {
    Card(onClick = acoes.aoMontarTreino, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Treinar por tipo de dia", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Costas e bíceps, pernas, superiores… o app monta o treino com os seus exercícios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(painterResource(R.drawable.ic_proximo), contentDescription = null)
        }
    }
}

@Composable
private fun CartaoFuncional(acoes: AcoesInicio) {
    Card(onClick = acoes.aoTreinoFuncional, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Treino funcional", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Burpee, prancha, kettlebell… o app monta um treino funcional variado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(painterResource(R.drawable.ic_proximo), contentDescription = null)
        }
    }
}

/** Sem internet e/ou treino ainda nao enviado ao Supabase. */
@Composable
private fun AvisoSincronizacao(dados: DadosTreino, pendentes: Long, aoRecarregar: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (dados.offline) {
                Text("Sem internet", style = MaterialTheme.typography.titleSmall)
                Text(
                    "O treino funciona normalmente e fica salvo no aparelho." +
                        (dados.copiaDeMillis?.let { " Ficha e histórico de ${data(it)} às ${hora(it)}." } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (pendentes > 0) {
                Text(
                    "Treino salvo no aparelho, aguardando internet para sincronizar.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (dados.offline) TextButton(onClick = aoRecarregar) { Text("Tentar de novo") }
        }
    }
}

private val ptBr = Locale.forLanguageTag("pt-BR")
private fun hora(millis: Long) = DateTimeFormatter.ofPattern("HH:mm", ptBr).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
private fun data(millis: Long) = DateTimeFormatter.ofPattern("dd/MM", ptBr).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
private fun CartaoLembreteMedidas(l: LembreteInicio) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Hora de registrar suas medidas", style = MaterialTheme.typography.titleMedium)
            Text(l.texto, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = l.aoRegistrar) { Text("Registrar") }
                TextButton(onClick = l.aoAdiar) { Text("Depois") }
            }
        }
    }
}
