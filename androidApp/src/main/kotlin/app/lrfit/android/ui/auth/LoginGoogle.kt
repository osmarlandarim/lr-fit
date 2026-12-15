package app.lrfit.android.ui.auth

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import app.lrfit.android.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.cancellation.CancellationException

/** RF10 — Folha "Entrar com Google" do Android (Credential Manager), que devolve o ID token. */
object LoginGoogle {

    sealed interface Resultado {
        /** [nonce] bruto: o Google recebe o hash SHA-256 e o Supabase confere os dois. */
        data class Token(val idToken: String, val nonce: String) : Resultado
        data object Cancelado : Resultado
        data class Falha(val mensagem: String) : Resultado
    }

    val disponivel: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /** [contexto] precisa ser a Activity: a folha do Google abre por cima dela. */
    suspend fun entrar(contexto: Context): Resultado {
        val nonce = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val opcao = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setNonce(sha256(nonce))
            .build()
        val pedido = GetCredentialRequest.Builder().addCredentialOption(opcao).build()
        return try {
            val credencial = CredentialManager.create(contexto).getCredential(contexto, pedido).credential
            if (credencial is CustomCredential && credencial.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                Resultado.Token(GoogleIdTokenCredential.createFrom(credencial.data).idToken, nonce)
            } else {
                Resultado.Falha("O Google não devolveu a conta. Tente de novo.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            Resultado.Cancelado
        } catch (_: NoCredentialException) {
            Resultado.Falha("Nenhuma conta Google neste celular. Adicione uma nas configurações ou entre com e-mail.")
        } catch (e: GetCredentialException) {
            Log.w("LoginGoogle", "Falha no Credential Manager", e)
            Resultado.Falha("Não foi possível entrar com o Google. Tente de novo ou entre com e-mail.")
        }
    }

    private fun sha256(texto: String): String =
        MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).joinToString("") { "%02x".format(it) }
}
