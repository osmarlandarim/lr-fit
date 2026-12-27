package app.lrfit.android.ui.perfil

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import app.lrfit.android.ui.Formatos
import app.lrfit.android.ui.auth.ContaUi
import app.lrfit.android.ui.auth.Mensagem
import app.lrfit.android.ui.historico.Datas
import app.lrfit.android.ui.sessao.Numero
import app.lrfit.shared.domain.CampoMedida
import app.lrfit.shared.domain.Corpo
import app.lrfit.shared.auth.EstadoSessao
import app.lrfit.shared.perfil.PerfilRepositorio
import java.time.LocalDate
import app.lrfit.android.ui.musica.OpcaoMiniPlayer

class AcoesPerfil(
    val aoEditar: () -> Unit,
    val aoRegistrarMedida: () -> Unit,
    val aoVerMedidas: () -> Unit,
    val aoMeusExercicios: () -> Unit,
    val aoRecarregar: () -> Unit,
    val aoSair: () -> Unit,
    val aoExportar: () -> Unit = {},
    val aoExcluirConta: () -> Unit = {},
    val aoFecharErroConta: () -> Unit = {},
    val aoPainelAdmin: () -> Unit = {},
    val aoSuplementos: () -> Unit = {},
)

/** RF09 — Aba Perfil: dados pessoais, corpo, preferencias e conta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaPerfil(conta: EstadoSessao.Logado, ui: PerfilUi, contaUi: ContaUi, exerciciosProprios: Int, acoes: AcoesPerfil, admin: Boolean = false) {
    var confirmarSaida by rememberSaveable { mutableStateOf(false) }
    var confirmarExclusao by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = { TopAppBar(title = { Text("Perfil") }) }) { padding ->
        val dados = ui.dados
        when {
            ui.carregando && dados == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            dados == null -> Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Mensagem(ui.erro ?: "Não foi possível carregar.", erro = true)
                Button(onClick = acoes.aoRecarregar) { Text("Tentar de novo") }
                TextButton(onClick = { confirmarSaida = true }) { Text("Sair da conta") }
            }
            else -> Conteudo(
                conta, dados, contaUi, exerciciosProprios, acoes,
                aoSair = { confirmarSaida = true },
                aoExcluir = { confirmarExclusao = true },
                Modifier.padding(padding),
                admin = admin,
            )
        }
    }
    if (confirmarExclusao || contaUi.excluindo) {
        DialogoExcluirConta(
            excluindo = contaUi.excluindo,
            aoConfirmar = acoes.aoExcluirConta,
            aoCancelar = { confirmarExclusao = false },
        )
    }
    contaUi.erro?.let { erro ->
        AlertDialog(
            onDismissRequest = acoes.aoFecharErroConta,
            text = { Text(erro) },
            confirmButton = { TextButton(onClick = acoes.aoFecharErroConta) { Text("OK") } },
        )
    }
    if (confirmarSaida) {
        AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Sair da conta?") },
            text = { Text("Treinos ainda não sincronizados continuam salvos no aparelho.") },
            confirmButton = { TextButton(onClick = { confirmarSaida = false; acoes.aoSair() }) { Text("Sair") } },
            dismissButton = { TextButton(onClick = { confirmarSaida = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Conteudo(
    conta: EstadoSessao.Logado,
    dados: PerfilRepositorio.Dados,
    contaUi: ContaUi,
    exerciciosProprios: Int,
    acoes: AcoesPerfil,
    aoSair: () -> Unit,
    aoExcluir: () -> Unit,
    modifier: Modifier,
    admin: Boolean = false,
) {
    val p = dados.perfil
    val peso = Corpo.atual(dados.medidas, CampoMedida.PESO)
    val imc = Corpo.imc(peso?.second, p.alturaCm)
    val hoje = LocalDate.now().toString()
    val email = conta.email

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp)) {
        if (dados.offline) {
            item {
                Text(
                    "Sem internet: mostrando a cópia salva" +
                        (dados.copiaDeMillis?.let { " em ${Datas.formatar(it, "dd/MM 'às' HH:mm")}" } ?: "") + ". Para alterar, conecte-se.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        // Cabecalho com avatar
        item {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = acoes.aoEditar).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val inicial = (p.nome?.trim()?.firstOrNull() ?: email?.firstOrNull() ?: '?').uppercaseChar()
                val foto = fotoDaConta(conta.fotoUrl)
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (foto != null) {
                        Image(foto, contentDescription = "Foto do perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Text(inicial.toString(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(p.nome?.takeIf { it.isNotBlank() } ?: "Adicione seu nome", style = MaterialTheme.typography.titleLarge)
                    if (email != null) {
                        Text(email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(painterResource(R.drawable.ic_proximo), contentDescription = "Editar perfil")
            }
        }
        // Corpo
        item {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Corpo", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Numero("Peso", peso?.let { Formatos.kg(it.second) } ?: "—", Modifier.weight(1f))
                        Numero("IMC", imc?.let { Formatos.numero(Math.round(it * 10) / 10.0) } ?: "—", Modifier.weight(1f))
                        Numero("Altura", p.alturaCm?.let { "${Formatos.numero(it)} cm" } ?: "—", Modifier.weight(1f))
                    }
                    val legenda = listOfNotNull(
                        peso?.let { "Peso de ${Datas.formatar(LocalDate.parse(it.first), "dd/MM/yyyy")}" },
                        imc?.let { Corpo.classeImc(it).rotulo },
                        "Informe a altura para calcular o IMC".takeIf { p.alturaCm == null && peso != null },
                    )
                    if (legenda.isNotEmpty()) {
                        Text(legenda.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = acoes.aoRegistrarMedida, enabled = !dados.offline, modifier = Modifier.weight(1f)) { Text("Registrar") }
                        OutlinedButton(onClick = acoes.aoVerMedidas, modifier = Modifier.weight(1f)) { Text("Histórico") }
                    }
                }
            }
        }

        item { Secao("Dados pessoais") }
        item { Linha("Nome", p.nome?.takeIf { it.isNotBlank() }, acoes.aoEditar) }
        item {
            val nasc = p.nascimento?.let { n ->
                val idade = Corpo.idade(n, hoje)
                Datas.formatar(LocalDate.parse(n), "dd/MM/yyyy") + (idade?.let { " · $it anos" } ?: "")
            }
            Linha("Data de nascimento", nasc, acoes.aoEditar)
        }
        item { Linha("Sexo", p.sexo?.rotulo, acoes.aoEditar) }
        item { Linha("Altura", p.alturaCm?.let { "${Formatos.numero(it)} cm" }, acoes.aoEditar) }
        item { Linha("Objetivos", juntar(p.objetivos.map { it.rotulo }), acoes.aoEditar) }

        item { Secao("Treino") }
        item {
            Linha(
                "Meus exercícios",
                when (exerciciosProprios) { 0 -> "Nenhum criado"; 1 -> "1 exercício criado"; else -> "$exerciciosProprios exercícios criados" },
                acoes.aoMeusExercicios,
            )
        }
        item { app.lrfit.android.ui.suplementos.ItemPerfilSuplementos(acoes.aoSuplementos) }

        item { Secao("Atividades de fora") }
        item { ItensAtividadesFit() }

        item { Secao("Preferências") }
        item { OpcaoAparencia() }
        item { Linha("Descanso padrão", Formatos.cronometro(p.descansoPadraoS.toLong()), acoes.aoEditar) }
        item { OpcaoAvisos() }
        item { OpcaoTelaLigada() }
        item { OpcaoRolagemInteligente() }
        item { OpcaoRecordeAoVivo() }
        item { OpcaoTravaFotos() }
        item {
            Linha(
                "Meta de treinos por semana",
                p.metaTreinosSemana?.let { if (it == 1) "1 treino" else "$it treinos" },
                acoes.aoEditar,
            )
        }
        item { Linha("Unidade de peso", "Quilos (kg)", null) }
        item { OpcaoMiniPlayer() }

        item { Secao("Conta") }
        item { Linha("E-mail", email, null) }
        item { Linha("Formas de entrar", formasDeEntrar(conta.provedores), null) }
        item {
            Linha(
                "Exportar meus dados",
                if (contaUi.exportando) "Gerando o arquivo…" else "Arquivo com treinos, ficha, exercícios e medidas",
                acoes.aoExportar.takeIf { !contaUi.exportando },
            )
        }
        if (admin) {
            item { Secao("Administração") }
            item { Linha("Painel do app", "Usuários, treinos e versões em uso", acoes.aoPainelAdmin) }
        }
        item { Secao("Sobre") }
        item { Linha("Versão do app", textoVersao(), null) }
        item {
            TextButton(onClick = aoSair, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("Sair da conta", color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = aoExcluir, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("Excluir conta", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Exclusao definitiva: pede que a pessoa digite EXCLUIR para confirmar. */
@Composable
private fun DialogoExcluirConta(excluindo: Boolean, aoConfirmar: () -> Unit, aoCancelar: () -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    val confirmado = texto.trim().equals("EXCLUIR", ignoreCase = true)
    AlertDialog(
        onDismissRequest = { if (!excluindo) aoCancelar() },
        title = { Text("Excluir conta?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Apaga para sempre sua conta, ficha, histórico de treinos, medidas, exercícios criados e fotos, " +
                        "na nuvem e neste celular. Não dá para desfazer.",
                )
                Text("Se quiser guardar uma cópia, use antes \"Exportar meus dados\".", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("Digite EXCLUIR para confirmar") },
                    singleLine = true,
                    enabled = !excluindo,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = aoConfirmar, enabled = confirmado && !excluindo) {
                if (excluindo) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Excluir", color = if (confirmado) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = aoCancelar, enabled = !excluindo) { Text("Cancelar") } },
    )
}

/** Nomes das formas de entrar ligadas a conta (Supabase: "email", "google"). */
private fun formasDeEntrar(provedores: List<String>): String? =
    provedores.map {
        when (it) {
            "email" -> "E-mail e senha"
            "google" -> "Google"
            else -> it.replaceFirstChar(Char::uppercase)
        }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

@Composable
private fun Secao(titulo: String) {
    Column {
        HorizontalDivider(Modifier.padding(top = 16.dp))
        Text(
            titulo,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
        )
    }
}

/** Item de configuracao: rotulo em cima, valor embaixo (ou "Não informado"). */
@Composable
private fun Linha(rotulo: String, valor: String?, aoTocar: (() -> Unit)?) {
    ListItem(
        supportingContent = {
            Text(
                valor ?: "Não informado",
                color = if (valor == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = if (aoTocar != null) Modifier.clickable(onClick = aoTocar) else Modifier,
    ) {
        Text(rotulo)
    }
}

/** "A", "A e B", "A, B e C"; nulo se vazio. */
private fun juntar(itens: List<String>): String? = when (itens.size) {
    0 -> null
    1 -> itens[0]
    else -> itens.dropLast(1).joinToString(", ") + " e " + itens.last()
}

/** "0.2.0 · 17/12/2026 · 251e563" (+ "· teste" no app de teste): versao, data e commit do build. */
/** "0.2.0 · 251e563" (+ "· teste"): o que o app grava como versao para o painel do administrador. */
internal fun versaoCurta(): String = listOfNotNull(
    app.lrfit.android.BuildConfig.VERSION_NAME,
    app.lrfit.android.BuildConfig.COMMIT.ifBlank { null },
    "teste".takeIf { app.lrfit.android.BuildConfig.DEBUG },
).joinToString(" · ")

private fun textoVersao(): String {
    val data = app.lrfit.android.BuildConfig.DATA_COMMIT.split("-").takeIf { it.size == 3 }?.let { (a, m, d) -> "$d/$m/$a" }
    return listOfNotNull(
        app.lrfit.android.BuildConfig.VERSION_NAME,
        data,
        app.lrfit.android.BuildConfig.COMMIT.ifBlank { null },
        "teste".takeIf { app.lrfit.android.BuildConfig.DEBUG },
    ).joinToString(" · ")
}
