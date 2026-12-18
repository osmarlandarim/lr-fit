package app.lrfit.android.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.shared.admin.PainelAdmin
import app.lrfit.shared.admin.PainelAdminRepositorio
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Painel do administrador: uso do app. So numeros de uso; nada de peso, medidas, fotos, cargas ou fichas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaPainelAdmin(repositorio: PainelAdminRepositorio, aoVoltar: () -> Unit) {
    BackHandler(onBack = aoVoltar)
    var pedido by remember { mutableIntStateOf(0) }
    var painel by remember { mutableStateOf<PainelAdmin?>(null) }
    var erro by remember { mutableStateOf(false) }
    var carregando by remember { mutableStateOf(true) }
    LaunchedEffect(pedido) {
        carregando = true
        repositorio.carregar()
            .onSuccess { painel = it; erro = false }
            .onFailure { erro = true }
        carregando = false
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Painel do app") },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Voltar") }
                },
                actions = { TextButton(onClick = { pedido++ }, enabled = !carregando) { Text("Atualizar") } },
            )
        },
    ) { padding ->
        val p = painel
        when {
            p == null && carregando -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            p == null -> Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Não foi possível carregar o painel. Confira a internet.")
                OutlinedButton(onClick = { pedido++ }) { Text("Tentar de novo") }
            }
            else -> Conteudo(p, erro, Modifier.padding(padding))
        }
    }
}

@Composable
private fun Conteudo(p: PainelAdmin, erro: Boolean, modifier: Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                (if (erro) "Sem conexão: mostrando os dados de " else "Atualizado em ") + dataHora(p.geradoEm),
                style = MaterialTheme.typography.bodySmall,
                color = if (erro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Numero("Usuários", p.usuarios.toString(), Modifier.weight(1f))
                Numero("Ativos 7 dias", p.ativos7d.toString(), Modifier.weight(1f))
                Numero("Ativos 30 dias", p.ativos30d.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Numero("Treinos", p.treinos.toString(), Modifier.weight(1f))
                Numero("Em 30 dias", p.treinos30d.toString(), Modifier.weight(1f))
                Numero("Com FC", p.treinosComFc.toString(), Modifier.weight(1f))
            }
        }
        if (p.treinosAbertos > 0) {
            item {
                Text(
                    "⚠ ${p.treinosAbertos} " + (if (p.treinosAbertos == 1) "treino aberto" else "treinos abertos") +
                        " há mais de 6 horas, sem finalizar.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (p.porSemana.isNotEmpty()) item { TreinosPorSemana(p.porSemana) }
        if (p.versoes.isNotEmpty()) {
            item { Titulo("Versões em uso") }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        p.versoes.forEach { v ->
                            Text(v.versao + " — " + (if (v.usuarios == 1) "1 usuário" else "${v.usuarios} usuários"))
                        }
                    }
                }
            }
        }
        item { Titulo("Usuários") }
        items(p.lista) { u -> LinhaUsuario(u) }
        item {
            Text(
                "Mostra só números de uso. Peso, medidas, fotos, cargas e fichas de cada pessoa não aparecem aqui.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Titulo(texto: String) =
    Text(texto, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Numero(rotulo: String, valor: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(valor, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(rotulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Uma barra por semana (ultimas 8), com o numero ao lado. */
@Composable
private fun TreinosPorSemana(semanas: List<PainelAdmin.Semana>) {
    val maximo = semanas.maxOf { it.treinos }.coerceAtLeast(1)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Treinos por semana", style = MaterialTheme.typography.titleSmall)
            semanas.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(diaMes(s.semana), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(44.dp))
                    Box(Modifier.weight(1f)) {
                        if (s.treinos > 0) {
                            Box(
                                Modifier.fillMaxWidth(s.treinos.toFloat() / maximo).height(12.dp)
                                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                    Text(s.treinos.toString(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(24.dp))
                }
            }
            Text("Semanas começando na segunda-feira.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LinhaUsuario(u: PainelAdmin.Usuario) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(u.nome?.takeIf { it.isNotBlank() } ?: "(sem nome)", style = MaterialTheme.typography.titleMedium)
        u.email?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(
            listOfNotNull(
                if (u.treinos == 1) "1 treino" else "${u.treinos} treinos",
                u.ultimoTreino?.let { "último em " + dataHora(it, "dd/MM/yy") },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            listOfNotNull(
                u.ultimoAcesso?.let { "Acesso " + dataHora(it) },
                "versão " + (u.versao ?: "?"),
                u.cadastro?.let { "desde " + dataHora(it, "dd/MM/yy") },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

private fun dataHora(iso: String, padrao: String = "dd/MM/yy HH:mm"): String =
    runCatching {
        OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(padrao))
    }.getOrDefault(iso)

private fun diaMes(dia: String): String =
    runCatching { LocalDate.parse(dia.take(10)).format(DateTimeFormatter.ofPattern("dd/MM")) }.getOrDefault(dia)
