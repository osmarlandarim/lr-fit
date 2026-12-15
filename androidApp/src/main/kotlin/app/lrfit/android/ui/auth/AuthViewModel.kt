package app.lrfit.android.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.lrfit.shared.auth.AuthRepositorio
import app.lrfit.shared.auth.EstadoSessao
import app.lrfit.shared.auth.ResultadoAuth
import app.lrfit.shared.auth.SupabaseAuthRepositorio
import app.lrfit.shared.domain.ValidacaoConta
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TelaAuth { LOGIN, CADASTRO, RECUPERAR, NOVA_SENHA }

data class AuthUiState(
    val tela: TelaAuth = TelaAuth.LOGIN,
    val nome: String = "",
    val email: String = "",
    val senha: String = "",
    val confirmacao: String = "",
    val erroNome: String? = null,
    val erroEmail: String? = null,
    val erroSenha: String? = null,
    val erroConfirmacao: String? = null,
    /** Erro vindo do servidor ou da rede. */
    val erroGeral: String? = null,
    /** Mensagem de sucesso (ex.: e-mail enviado). */
    val aviso: String? = null,
    val carregando: Boolean = false,
)

/** LGPD — Exportar dados e excluir conta, no Perfil. */
data class ContaUi(
    val exportando: Boolean = false,
    val excluindo: Boolean = false,
    val erro: String? = null,
)

class AuthViewModel(
    private val repositorio: AuthRepositorio,
    /** Apaga o que o aparelho guarda da pessoa (banco local, fotos, cache). */
    private val apagarDadosLocais: suspend (usuarioId: String) -> Unit = {},
) : ViewModel() {

    private val _conta = MutableStateFlow(ContaUi())
    val conta: StateFlow<ContaUi> = _conta.asStateFlow()

    fun limparErroConta() = _conta.update { it.copy(erro = null) }

    /** Gera o JSON com todos os dados; [aoGerar] recebe o texto para salvar e compartilhar. */
    fun exportarDados(aoGerar: (String) -> Unit) {
        if (_conta.value.exportando || _conta.value.excluindo) return
        _conta.value = ContaUi(exportando = true)
        viewModelScope.launch {
            repositorio.exportarDados()
                .onSuccess { json ->
                    _conta.value = ContaUi()
                    aoGerar(json)
                }
                .onFailure { e ->
                    _conta.value = ContaUi(erro = "Não foi possível exportar. " + SupabaseAuthRepositorio.traduzirErro(e).mensagem)
                }
        }
    }

    /** Apaga a conta no Supabase e os dados do aparelho; a sessao termina e o app volta ao login. */
    fun excluirConta(antesDeSair: () -> Unit) {
        if (_conta.value.excluindo) return
        val uid = (sessao.value as? EstadoSessao.Logado)?.usuarioId ?: return
        _conta.value = ContaUi(excluindo = true)
        viewModelScope.launch {
            when (val r = repositorio.excluirConta()) {
                ResultadoAuth.Sucesso, ResultadoAuth.ConfirmarEmail -> {
                    apagarDadosLocais(uid)
                    antesDeSair()
                    _conta.value = ContaUi()
                    _ui.value = AuthUiState(aviso = "Sua conta e todos os seus dados foram excluídos.")
                }
                is ResultadoAuth.Falha -> _conta.value = ContaUi(erro = "Não foi possível excluir a conta. " + r.erro.mensagem)
            }
        }
    }

    val sessao: StateFlow<EstadoSessao> = repositorio.estado

    private val _ui = MutableStateFlow(AuthUiState())
    val ui: StateFlow<AuthUiState> = _ui.asStateFlow()

    fun alterarNome(v: String) = _ui.update { it.copy(nome = v, erroNome = null, erroGeral = null) }
    fun alterarEmail(v: String) = _ui.update { it.copy(email = v, erroEmail = null, erroGeral = null) }
    fun alterarSenha(v: String) = _ui.update { it.copy(senha = v, erroSenha = null, erroGeral = null) }
    fun alterarConfirmacao(v: String) = _ui.update { it.copy(confirmacao = v, erroConfirmacao = null, erroGeral = null) }

    /** Troca de tela mantendo o e-mail digitado e limpando senhas e mensagens. */
    fun irPara(tela: TelaAuth) = _ui.update {
        AuthUiState(tela = tela, email = it.email, aviso = if (tela == TelaAuth.LOGIN) it.aviso else null)
    }

    /** Chamado quando o link de "esqueci a senha" abre o app. */
    fun abrirNovaSenha() = _ui.update { AuthUiState(tela = TelaAuth.NOVA_SENHA) }

    fun entrar() {
        val s = _ui.value
        val erroEmail = ValidacaoConta.erroEmail(s.email)
        val erroSenha = ValidacaoConta.erroSenhaLogin(s.senha)
        if (erroEmail != null || erroSenha != null) {
            _ui.update { it.copy(erroEmail = erroEmail, erroSenha = erroSenha) }
            return
        }
        executar { repositorio.entrar(s.email, s.senha) }
    }

    /** Token ja obtido pela folha do Google (LoginGoogle); falta trocar por uma sessao no Supabase. */
    fun entrarComGoogle(idToken: String, nonce: String) = executar { repositorio.entrarComGoogle(idToken, nonce) }

    /** Erro antes do Supabase (folha do Google). */
    fun mostrarErro(mensagem: String) = _ui.update { it.copy(erroGeral = mensagem, aviso = null) }

    fun cadastrar() {
        val s = _ui.value
        val erros = s.copy(
            erroNome = ValidacaoConta.erroNome(s.nome),
            erroEmail = ValidacaoConta.erroEmail(s.email),
            erroSenha = ValidacaoConta.erroSenhaNova(s.senha),
            erroConfirmacao = ValidacaoConta.erroConfirmacao(s.senha, s.confirmacao),
        )
        if (listOf(erros.erroNome, erros.erroEmail, erros.erroSenha, erros.erroConfirmacao).any { it != null }) {
            _ui.value = erros
            return
        }
        executar(
            aoConfirmarEmail = {
                AuthUiState(
                    tela = TelaAuth.LOGIN,
                    email = s.email,
                    aviso = "Conta criada. Enviamos um link de confirmação para ${s.email.trim()}. " +
                        "Abra o e-mail neste celular, confirme e depois entre.",
                )
            },
        ) { repositorio.cadastrar(s.nome, s.email, s.senha) }
    }

    fun enviarRecuperacao() {
        val s = _ui.value
        val erroEmail = ValidacaoConta.erroEmail(s.email)
        if (erroEmail != null) {
            _ui.update { it.copy(erroEmail = erroEmail) }
            return
        }
        executar(
            aoSucesso = {
                AuthUiState(
                    tela = TelaAuth.LOGIN,
                    email = s.email,
                    // Mesmo texto exista ou nao a conta, para nao revelar quais e-mails estao cadastrados.
                    aviso = "Se houver uma conta com ${s.email.trim()}, enviamos um link para criar uma nova senha. " +
                        "Abra o e-mail neste celular.",
                )
            },
        ) { repositorio.enviarRecuperacaoSenha(s.email) }
    }

    fun salvarNovaSenha() {
        val s = _ui.value
        val erroSenha = ValidacaoConta.erroSenhaNova(s.senha)
        val erroConfirmacao = ValidacaoConta.erroConfirmacao(s.senha, s.confirmacao)
        if (erroSenha != null || erroConfirmacao != null) {
            _ui.update { it.copy(erroSenha = erroSenha, erroConfirmacao = erroConfirmacao) }
            return
        }
        executar(aoSucesso = { AuthUiState(tela = TelaAuth.LOGIN, aviso = "Senha alterada.") }) {
            repositorio.definirNovaSenha(s.senha)
        }
    }

    fun sair() {
        viewModelScope.launch {
            repositorio.sair()
            _ui.value = AuthUiState()
        }
    }

    private fun executar(
        aoSucesso: () -> AuthUiState = { AuthUiState() },
        aoConfirmarEmail: () -> AuthUiState = aoSucesso,
        acao: suspend () -> ResultadoAuth,
    ) {
        if (_ui.value.carregando) return
        _ui.update { it.copy(carregando = true, erroGeral = null, aviso = null) }
        viewModelScope.launch {
            when (val r = acao()) {
                ResultadoAuth.Sucesso -> _ui.value = aoSucesso()
                ResultadoAuth.ConfirmarEmail -> _ui.value = aoConfirmarEmail()
                is ResultadoAuth.Falha -> _ui.update { it.copy(carregando = false, erroGeral = r.erro.mensagem) }
            }
        }
    }

    companion object {
        fun fabrica(repositorio: AuthRepositorio, apagarDadosLocais: suspend (String) -> Unit): ViewModelProvider.Factory = viewModelFactory {
            initializer { AuthViewModel(repositorio, apagarDadosLocais) }
        }
    }
}
