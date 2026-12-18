package app.lrfit.shared.admin

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Painel do administrador: numeros de uso do app. Nao traz peso, medidas, fotos, cargas nem fichas.
 * Quem e administrador fica so no banco (tabela administrador); a funcao recusa os demais.
 */
@Serializable
data class PainelAdmin(
    @SerialName("gerado_em") val geradoEm: String,
    val usuarios: Int,
    @SerialName("ativos_7d") val ativos7d: Int,
    @SerialName("ativos_30d") val ativos30d: Int,
    val treinos: Int,
    @SerialName("treinos_30d") val treinos30d: Int,
    @SerialName("treinos_com_fc") val treinosComFc: Int,
    @SerialName("treinos_abertos") val treinosAbertos: Int,
    @SerialName("por_semana") val porSemana: List<Semana> = emptyList(),
    val versoes: List<Versao> = emptyList(),
    val lista: List<Usuario> = emptyList(),
) {
    @Serializable
    data class Semana(val semana: String, val treinos: Int)

    @Serializable
    data class Versao(val versao: String, val usuarios: Int)

    @Serializable
    data class Usuario(
        val nome: String? = null,
        val email: String? = null,
        val cadastro: String? = null,
        @SerialName("ultimo_acesso") val ultimoAcesso: String? = null,
        val versao: String? = null,
        val treinos: Int = 0,
        @SerialName("ultimo_treino") val ultimoTreino: String? = null,
    )
}

class PainelAdminRepositorio(private val supabase: SupabaseClient) {

    private val _admin = MutableStateFlow(false)

    /** Se a conta logada e administradora (falso ate confirmar e sem rede). */
    val admin: StateFlow<Boolean> = _admin

    private val json = Json { ignoreUnknownKeys = true }

    /** Conta a que o valor de [admin] se refere (troca de conta zera). */
    private var conta: String? = null

    /** Ao entrar no app: grava versao e ultimo acesso e descobre se a conta e administradora. */
    suspend fun aoEntrar(usuarioId: String, versao: String) {
        if (conta != usuarioId) {
            conta = usuarioId
            _admin.value = false
        }
        tentar("registrar_acesso") { supabase.postgrest.rpc("registrar_acesso", buildJsonObject { put("p_versao", versao) }) }
        verificar()
    }

    /** Pergunta de novo ao banco (ao abrir o Perfil). Sem resposta, mantem o ultimo valor da mesma conta. */
    suspend fun verificar() {
        val usuarioId = conta ?: return
        tentar("sou_administrador") {
            val resposta = supabase.postgrest.rpc("sou_administrador").data.trim()
            if (conta == usuarioId) _admin.value = resposta == "true"
        }
    }

    fun aoSair() {
        conta = null
        _admin.value = false
    }

    suspend fun carregar(): Result<PainelAdmin> =
        try {
            val texto = supabase.postgrest.rpc("painel_admin").data
            Result.success(json.decodeFromString(PainelAdmin.serializer(), texto))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun tentar(nome: String, bloco: suspend () -> Unit) {
        try {
            bloco()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sem rede ou falha: tenta de novo na proxima abertura do app ou do Perfil.
            println("LrFitAdmin: falha em $nome: ${e::class.simpleName}: ${e.message?.take(200)}")
        }
    }
}
