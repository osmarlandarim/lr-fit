package app.lrfit.android.ui.sessao

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Arrastar para mudar a ordem dos cartoes de uma LazyColumn (sem biblioteca). O cartao segue o
 * dedo ([deslocamento]); ao passar do meio do vizinho na direcao do movimento, troca de lugar
 * com ele ([aoMover]); perto da borda da tela, a lista rola sozinha.
 */
@Stable
class Arraste(
    private val lista: LazyListState,
    private val escopo: CoroutineScope,
    private val aoComecar: () -> Unit,
    private val aoMover: (de: String, para: String) -> Unit,
) {
    /** Cartao sendo arrastado. */
    var chave by mutableStateOf<String?>(null)
        private set

    /** Quanto o cartao esta deslocado do lugar dele na lista, em px. */
    var deslocamento by mutableFloatStateOf(0f)
        private set

    /** Chaves dos cartoes que podem trocar de lugar (atualizar a cada composicao). */
    var chaves: Set<String> = emptySet()

    /** Indice esperado do cartao depois da ultima troca (ate a lista se redesenhar). */
    private var indiceEsperado: Int? = null
    private var direcao = 0f
    private var rolagem: Job? = null

    class Gesto(val aposSegurar: Modifier, val direto: Modifier)

    fun gesto(chave: String) = Gesto(
        aposSegurar = Modifier.pointerInput(chave) {
            detectDragGesturesAfterLongPress(
                onDragStart = { comecar(chave) },
                onDragEnd = ::terminar,
                onDragCancel = ::terminar,
            ) { mudanca, d -> mudanca.consume(); mover(d.y) }
        },
        direto = Modifier.pointerInput(chave) {
            detectDragGestures(
                onDragStart = { comecar(chave) },
                onDragEnd = ::terminar,
                onDragCancel = ::terminar,
            ) { mudanca, d -> mudanca.consume(); mover(d.y) }
        },
    )

    private fun comecar(c: String) {
        chave = c
        deslocamento = 0f
        indiceEsperado = null
        aoComecar()
    }

    private fun terminar() {
        rolagem?.cancel()
        rolagem = null
        chave = null
        deslocamento = 0f
        indiceEsperado = null
    }

    private fun mover(dy: Float) {
        if (chave == null) return
        deslocamento += dy
        if (dy != 0f) direcao = dy
        trocarSePreciso()
        rolarNaBorda()
    }

    private fun atual(): LazyListItemInfo? = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == chave }

    private fun trocarSePreciso() {
        val c = chave ?: return
        val atual = atual() ?: return
        // Depois de uma troca, espera a lista se redesenhar antes de comparar de novo.
        indiceEsperado?.let { if (atual.index != it) return }
        indiceEsperado = null
        val centro = atual.offset + deslocamento + atual.size / 2f
        val alvo = lista.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            item.key != c && item.key in chaves &&
                (if (direcao > 0) item.index > atual.index else item.index < atual.index) &&
                centro >= item.offset && centro <= item.offset + item.size
        } ?: return
        // Onde o cartao vai ficar depois da troca, para ele continuar embaixo do dedo.
        val novoOffset = if (alvo.index > atual.index) alvo.offset + alvo.size - atual.size else alvo.offset
        deslocamento += (atual.offset - novoOffset).toFloat()
        indiceEsperado = alvo.index
        aoMover(c, alvo.key as String)
    }

    private fun passoDaBorda(): Float {
        val atual = atual() ?: return 0f
        val info = lista.layoutInfo
        val topo = atual.offset + deslocamento
        val base = topo + atual.size
        val margem = 160
        return when {
            direcao > 0 && base > info.viewportEndOffset - margem -> 24f
            direcao < 0 && topo < info.viewportStartOffset + margem -> -24f
            else -> 0f
        }
    }

    private fun rolarNaBorda() {
        if (rolagem?.isActive == true || passoDaBorda() == 0f) return
        rolagem = escopo.launch {
            while (isActive && chave != null) {
                val passo = passoDaBorda()
                if (passo == 0f) break
                val rolou = lista.scrollBy(passo)
                if (rolou == 0f) break
                deslocamento += rolou
                trocarSePreciso()
                delay(16)
            }
        }
    }
}
