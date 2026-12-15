package app.lrfit.android.descanso

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** RF05 — Descanso em andamento. */
data class Descanso(val fimMillis: Long, val totalS: Int, val proximo: String?)

data class TreinoAtivo(
    val treinoNome: String,
    val inicioMillis: Long,
    val descanso: Descanso? = null,
)

/**
 * Estado do treino em andamento e do descanso, unico no app: a tela do treino e a notificacao
 * ([TreinoService]) leem e mudam o mesmo estado, entao +15s ou Pular na notificacao aparece na tela.
 */
class CronometroTreino(private val agora: () -> Long = System::currentTimeMillis) {

    private val _estado = MutableStateFlow<TreinoAtivo?>(null)
    val estado: StateFlow<TreinoAtivo?> = _estado.asStateFlow()

    fun iniciarTreino(treinoNome: String, inicioMillis: Long) {
        _estado.value = TreinoAtivo(treinoNome, inicioMillis)
    }

    fun encerrarTreino() {
        _estado.value = null
    }

    fun iniciarDescanso(segundos: Int, proximo: String?) = _estado.update { t ->
        if (t == null || segundos <= 0) t
        else t.copy(descanso = Descanso(agora() + segundos * 1000L, segundos, proximo))
    }

    /** +15 s / -15 s. Nunca termina no passado. */
    fun ajustarDescanso(deltaS: Int) = _estado.update { t ->
        val d = t?.descanso ?: return@update t
        t.copy(
            descanso = d.copy(
                fimMillis = maxOf(agora(), d.fimMillis + deltaS * 1000L),
                totalS = maxOf(1, d.totalS + deltaS),
            ),
        )
    }

    fun encerrarDescanso() = _estado.update { it?.copy(descanso = null) }
}
