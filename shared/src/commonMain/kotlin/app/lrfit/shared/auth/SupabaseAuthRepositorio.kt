package app.lrfit.shared.auth

import app.lrfit.shared.domain.ValidacaoConta
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.HttpRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Implementacao de [AuthRepositorio] com o Supabase Auth (e-mail e senha).
 *
 * @param redirecionamento URL que os links de e-mail abrem no app
 *   (ex.: "lrfit://auth"). Precisa estar na lista "Redirect URLs" do Supabase.
 */
class SupabaseAuthRepositorio(
    private val supabase: SupabaseClient,
    escopo: CoroutineScope,
    private val redirecionamento: String,
) : AuthRepositorio {

    override val estado: StateFlow<EstadoSessao> = supabase.auth.sessionStatus
        .map { status ->
            when (status) {
                is SessionStatus.Initializing -> EstadoSessao.Carregando
                is SessionStatus.NotAuthenticated -> EstadoSessao.Deslogado
                is SessionStatus.Authenticated -> {
                    status.session.user?.logado() ?: EstadoSessao.Logado("", null)
                }
                // Sem rede para renovar o token: mantem o usuario logado (o app funciona offline).
                is SessionStatus.RefreshFailure -> {
                    val usuario = supabase.auth.currentUserOrNull()
                    usuario?.logado() ?: EstadoSessao.Deslogado
                }
            }
        }
        .stateIn(escopo, SharingStarted.Eagerly, EstadoSessao.Carregando)

    override suspend fun entrar(email: String, senha: String): ResultadoAuth = executar {
        supabase.auth.signInWith(Email) {
            this.email = ValidacaoConta.normalizarEmail(email)
            password = senha
        }
        ResultadoAuth.Sucesso
    }

    override suspend fun entrarComGoogle(idToken: String, nonce: String): ResultadoAuth = executar {
        supabase.auth.signInWith(IDToken) {
            this.idToken = idToken
            provider = Google
            this.nonce = nonce
        }
        ResultadoAuth.Sucesso
    }

    override suspend fun cadastrar(nome: String, email: String, senha: String): ResultadoAuth = executar {
        supabase.auth.signUpWith(Email, redirectUrl = "$redirecionamento/confirmar") {
            this.email = ValidacaoConta.normalizarEmail(email)
            password = senha
            // Lido pelo trigger do banco que cria o perfil (public.usuario.nome).
            data = buildJsonObject { put("full_name", nome.trim()) }
        }
        // Com "Confirm email" ativo no Supabase, nao ha sessao ate o usuario clicar no link.
        if (supabase.auth.currentSessionOrNull() != null) ResultadoAuth.Sucesso else ResultadoAuth.ConfirmarEmail
    }

    override suspend fun enviarRecuperacaoSenha(email: String): ResultadoAuth = executar {
        supabase.auth.resetPasswordForEmail(
            email = ValidacaoConta.normalizarEmail(email),
            redirectUrl = "$redirecionamento/recuperar",
        )
        ResultadoAuth.Sucesso
    }

    override suspend fun definirNovaSenha(senha: String): ResultadoAuth = executar {
        supabase.auth.updateUser { password = senha }
        ResultadoAuth.Sucesso
    }

    override suspend fun sair() {
        try {
            supabase.auth.signOut()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem rede: a sessao local ja foi apagada pelo signOut; nada a fazer.
        }
    }

    override suspend fun exportarDados(): Result<String> =
        try {
            val dados = supabase.postgrest.rpc("exportar_meus_dados").decodeAs<JsonElement>()
            Result.success(jsonFormatado.encodeToString(JsonElement.serializer(), dados))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    override suspend fun excluirConta(): ResultadoAuth = executar {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@executar ResultadoAuth.Falha(ErroAuth.DESCONHECIDO)
        // Primeiro os arquivos: o Storage so apaga pela API e, sem a conta, o RLS nao deixaria mais.
        for (bucket in BUCKETS) apagarPasta(bucket, uid)
        supabase.postgrest.rpc("excluir_minha_conta")
        supabase.auth.clearSession()
        ResultadoAuth.Sucesso
    }

    /** Apaga tudo dentro de "<uid>/" (inclusive subpastas), em lotes de ate 100. */
    private suspend fun apagarPasta(bucket: String, pasta: String) {
        val arquivos = supabase.storage.from(bucket)
        repeat(50) {
            val itens = arquivos.list(pasta)
            if (itens.isEmpty()) return
            val (subpastas, soltos) = itens.partition { it.id == null }
            subpastas.forEach { apagarPasta(bucket, "$pasta/${it.name}") }
            if (soltos.isEmpty()) return
            arquivos.delete(soltos.map { "$pasta/${it.name}" })
        }
    }

    private suspend fun executar(bloco: suspend () -> ResultadoAuth): ResultadoAuth =
        try {
            bloco()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultadoAuth.Falha(traduzirErro(e))
        }

    companion object {
        private val BUCKETS = listOf("fotos-exercicio", "fotos-progresso", "fichas-pdf")
        private val jsonFormatado = Json { prettyPrint = true }
        /** Dados da sessao: a foto vem dos metadados do Google; os provedores, do app_metadata. */
        internal fun UserInfo.logado(): EstadoSessao.Logado {
            fun texto(chave: String) = (userMetadata?.get(chave) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val provedores = (appMetadata?.get("providers") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?: identities?.map { it.provider }.orEmpty()
            return EstadoSessao.Logado(id, email, texto("avatar_url") ?: texto("picture"), provedores.distinct())
        }

        /** Converte as excecoes do Supabase/Ktor em erros com mensagem para o usuario. */
        fun traduzirErro(e: Throwable): ErroAuth = when (e) {
            is AuthWeakPasswordException -> ErroAuth.SENHA_FRACA
            is AuthRestException -> when (e.errorCode) {
                AuthErrorCode.InvalidCredentials -> ErroAuth.CREDENCIAIS_INVALIDAS
                AuthErrorCode.EmailNotConfirmed -> ErroAuth.EMAIL_NAO_CONFIRMADO
                AuthErrorCode.UserAlreadyExists, AuthErrorCode.EmailExists -> ErroAuth.EMAIL_JA_CADASTRADO
                AuthErrorCode.WeakPassword -> ErroAuth.SENHA_FRACA
                AuthErrorCode.SamePassword -> ErroAuth.SENHA_IGUAL
                AuthErrorCode.EmailAddressInvalid -> ErroAuth.EMAIL_INVALIDO
                AuthErrorCode.OverEmailSendRateLimit, AuthErrorCode.OverRequestRateLimit -> ErroAuth.MUITAS_TENTATIVAS
                else -> ErroAuth.DESCONHECIDO
            }
            is HttpRequestException, is HttpRequestTimeoutException -> ErroAuth.SEM_CONEXAO
            else -> ErroAuth.DESCONHECIDO
        }
    }
}
