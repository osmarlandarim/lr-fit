package app.lrfit.android.ui.historico

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** RF08 — Confirma a exclusao de um treino do historico. */
@Composable
fun DialogoExcluirSessao(
    series: Int,
    excluindo: Boolean,
    erro: String?,
    aoConfirmar: () -> Unit,
    aoCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!excluindo) aoCancelar() },
        title = { Text("Excluir este treino?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val oQue = when (series) {
                    0 -> "O tempo deste treino sai"
                    1 -> "O tempo e a série deste treino saem"
                    else -> "O tempo e as $series séries deste treino saem"
                }
                Text("$oQue do histórico, da evolução e dos recordes. Não dá para desfazer.")
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = aoConfirmar, enabled = !excluindo) {
                if (excluindo) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = aoCancelar, enabled = !excluindo) { Text("Cancelar") }
        },
    )
}
