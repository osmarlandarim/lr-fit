package app.lrfit.android.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.lrfit.android.R
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import app.lrfit.android.ui.LrFitTheme
import app.lrfit.shared.domain.ValidacaoConta

/** Acoes que as telas de conta disparam no [AuthViewModel]. */
internal class AcoesAuth(
    val alterarNome: (String) -> Unit = {},
    val alterarEmail: (String) -> Unit = {},
    val alterarSenha: (String) -> Unit = {},
    val alterarConfirmacao: (String) -> Unit = {},
    val irPara: (TelaAuth) -> Unit = {},
    val entrar: () -> Unit = {},
    val cadastrar: () -> Unit = {},
    val enviarRecuperacao: () -> Unit = {},
    val salvarNovaSenha: () -> Unit = {},
    val entrarComGoogle: (idToken: String, nonce: String) -> Unit = { _, _ -> },
    val mostrarErro: (String) -> Unit = {},
)

internal fun AuthViewModel.acoes() = AcoesAuth(
    alterarNome = ::alterarNome,
    alterarEmail = ::alterarEmail,
    alterarSenha = ::alterarSenha,
    alterarConfirmacao = ::alterarConfirmacao,
    irPara = ::irPara,
    entrar = ::entrar,
    cadastrar = ::cadastrar,
    enviarRecuperacao = ::enviarRecuperacao,
    salvarNovaSenha = ::salvarNovaSenha,
    entrarComGoogle = ::entrarComGoogle,
    mostrarErro = ::mostrarErro,
)

@Composable
internal fun TelasAuth(ui: AuthUiState, acoes: AcoesAuth) {
    if (ui.tela == TelaAuth.CADASTRO || ui.tela == TelaAuth.RECUPERAR) {
        BackHandler(enabled = !ui.carregando) { acoes.irPara(TelaAuth.LOGIN) }
    }
    when (ui.tela) {
        TelaAuth.LOGIN -> TelaLogin(ui, acoes)
        TelaAuth.CADASTRO -> TelaCadastro(ui, acoes)
        TelaAuth.RECUPERAR -> TelaRecuperar(ui, acoes)
        TelaAuth.NOVA_SENHA -> TelaNovaSenha(ui, acoes)
    }
}

@Composable
private fun MensagensDaTela(ui: AuthUiState) {
    ui.aviso?.let { Mensagem(it, erro = false) }
    ui.erroGeral?.let { Mensagem(it, erro = true) }
}

@Composable
private fun TelaLogin(ui: AuthUiState, acoes: AcoesAuth) {
    LayoutAuth(titulo = "Entrar", subtitulo = "Use o e-mail e a senha da sua conta.") {
        MensagensDaTela(ui)
        CampoTexto(
            valor = ui.email, aoMudar = acoes.alterarEmail, rotulo = "E-mail", erro = ui.erroEmail,
            tipoTeclado = KeyboardType.Email, acaoTeclado = ImeAction.Next,
            tipoConteudo = ContentType.EmailAddress + ContentType.Username, habilitado = !ui.carregando,
        )
        CampoSenha(
            valor = ui.senha, aoMudar = acoes.alterarSenha, rotulo = "Senha", erro = ui.erroSenha,
            acaoTeclado = ImeAction.Done, tipoConteudo = ContentType.Password, habilitado = !ui.carregando,
            aoConfirmar = acoes.entrar,
        )
        BotaoPrincipal("Entrar", ui.carregando, acoes.entrar)
        TextButton(onClick = { acoes.irPara(TelaAuth.RECUPERAR) }, enabled = !ui.carregando) {
            Text("Esqueci minha senha")
        }
        BotaoGoogle("Entrar com Google", ui, acoes)
        OutlinedButton(
            onClick = { acoes.irPara(TelaAuth.CADASTRO) },
            enabled = !ui.carregando,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Criar conta") }
    }
}

@Composable
private fun TelaCadastro(ui: AuthUiState, acoes: AcoesAuth) {
    LayoutAuth(titulo = "Criar conta", subtitulo = "Seus treinos ficam salvos na nuvem e não se perdem ao trocar de celular.") {
        MensagensDaTela(ui)
        CampoTexto(
            valor = ui.nome, aoMudar = acoes.alterarNome, rotulo = "Nome", erro = ui.erroNome,
            tipoTeclado = KeyboardType.Text, acaoTeclado = ImeAction.Next,
            tipoConteudo = ContentType.PersonFullName, habilitado = !ui.carregando,
        )
        CampoTexto(
            valor = ui.email, aoMudar = acoes.alterarEmail, rotulo = "E-mail", erro = ui.erroEmail,
            tipoTeclado = KeyboardType.Email, acaoTeclado = ImeAction.Next,
            tipoConteudo = ContentType.EmailAddress + ContentType.NewUsername, habilitado = !ui.carregando,
        )
        CampoSenha(
            valor = ui.senha, aoMudar = acoes.alterarSenha, rotulo = "Senha", erro = ui.erroSenha,
            acaoTeclado = ImeAction.Next, tipoConteudo = ContentType.NewPassword, habilitado = !ui.carregando,
            ajuda = "Mínimo de ${ValidacaoConta.SENHA_MINIMO} caracteres, com letras e números.",
        )
        CampoSenha(
            valor = ui.confirmacao, aoMudar = acoes.alterarConfirmacao, rotulo = "Confirmar senha",
            erro = ui.erroConfirmacao, acaoTeclado = ImeAction.Done, tipoConteudo = ContentType.NewPassword,
            habilitado = !ui.carregando, aoConfirmar = acoes.cadastrar,
        )
        BotaoPrincipal("Criar conta", ui.carregando, acoes.cadastrar)
        BotaoGoogle("Criar conta com Google", ui, acoes)
        TextButton(onClick = { acoes.irPara(TelaAuth.LOGIN) }, enabled = !ui.carregando) {
            Text("Já tenho conta")
        }
    }
}

@Composable
private fun TelaRecuperar(ui: AuthUiState, acoes: AcoesAuth) {
    LayoutAuth(
        titulo = "Recuperar senha",
        subtitulo = "Informe o e-mail da conta. Enviaremos um link para criar uma nova senha.",
    ) {
        MensagensDaTela(ui)
        CampoTexto(
            valor = ui.email, aoMudar = acoes.alterarEmail, rotulo = "E-mail", erro = ui.erroEmail,
            tipoTeclado = KeyboardType.Email, acaoTeclado = ImeAction.Done,
            tipoConteudo = ContentType.EmailAddress, habilitado = !ui.carregando,
            aoConfirmar = acoes.enviarRecuperacao,
        )
        BotaoPrincipal("Enviar link", ui.carregando, acoes.enviarRecuperacao)
        TextButton(onClick = { acoes.irPara(TelaAuth.LOGIN) }, enabled = !ui.carregando) {
            Text("Voltar para o login")
        }
    }
}

/** RF10 — Abre a folha de contas Google do Android e troca o token por uma sessao no Supabase. */
@Composable
private fun BotaoGoogle(texto: String, ui: AuthUiState, acoes: AcoesAuth) {
    if (!LoginGoogle.disponivel) return
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var abrindo by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = {
            abrindo = true
            escopo.launch {
                when (val r = LoginGoogle.entrar(contexto)) {
                    is LoginGoogle.Resultado.Token -> acoes.entrarComGoogle(r.idToken, r.nonce)
                    is LoginGoogle.Resultado.Falha -> acoes.mostrarErro(r.mensagem)
                    LoginGoogle.Resultado.Cancelado -> Unit
                }
                abrindo = false
            }
        },
        enabled = !ui.carregando && !abrindo,
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) {
        Icon(painterResource(R.drawable.ic_google), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(texto)
    }
}

@Composable
private fun TelaNovaSenha(ui: AuthUiState, acoes: AcoesAuth) {
    LayoutAuth(titulo = "Nova senha", subtitulo = "Crie a nova senha da sua conta.") {
        MensagensDaTela(ui)
        CampoSenha(
            valor = ui.senha, aoMudar = acoes.alterarSenha, rotulo = "Nova senha", erro = ui.erroSenha,
            acaoTeclado = ImeAction.Next, tipoConteudo = ContentType.NewPassword, habilitado = !ui.carregando,
            ajuda = "Mínimo de ${ValidacaoConta.SENHA_MINIMO} caracteres, com letras e números.",
        )
        CampoSenha(
            valor = ui.confirmacao, aoMudar = acoes.alterarConfirmacao, rotulo = "Confirmar nova senha",
            erro = ui.erroConfirmacao, acaoTeclado = ImeAction.Done, tipoConteudo = ContentType.NewPassword,
            habilitado = !ui.carregando, aoConfirmar = acoes.salvarNovaSenha,
        )
        BotaoPrincipal("Salvar nova senha", ui.carregando, acoes.salvarNovaSenha)
    }
}

@Preview(showBackground = true)
@Composable
private fun TelaLoginPreview() {
    LrFitTheme { TelasAuth(AuthUiState(email = "ana@exemplo.com", erroGeral = "E-mail ou senha incorretos."), AcoesAuth()) }
}

@Preview(showBackground = true)
@Composable
private fun TelaCadastroPreview() {
    LrFitTheme { TelasAuth(AuthUiState(tela = TelaAuth.CADASTRO, erroSenha = "A senha precisa ter pelo menos 8 caracteres."), AcoesAuth()) }
}
