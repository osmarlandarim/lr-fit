package app.lrfit.shared.relogio

import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.domain.TipoMedida
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Relogio (Wear OS) — o celular e a fonte da verdade: publica o treino em andamento
 * ([EstadoRelogio]) e o relogio devolve acoes ([ComandoRelogio]) pela Wearable Data Layer.
 * Os dois lados usam estas classes, entao o formato e um so.
 */
@Serializable
data class EstadoRelogio(
    val ativo: Boolean = false,
    val treinoNome: String = "",
    val inicioMillis: Long = 0,
    val exercicios: List<ExercicioRelogio> = emptyList(),
    /** Descanso em andamento (relogio de parede, igual nos dois aparelhos). */
    val descansoFimMillis: Long? = null,
    val descansoTotalS: Int? = null,
    val proximo: String? = null,
    /** Mensagem de erro da ultima acao (ex.: serie com valor invalido). */
    val aviso: String? = null,
)

@Serializable
data class ExercicioRelogio(
    val nome: String,
    val medida: TipoMedida = TipoMedida.CARGA_REPS,
    /** Passo dos botoes +/- do primeiro campo (kg, segundos ou minutos). */
    val passo: Double = 2.5,
    val series: List<SerieRelogio> = emptyList(),
) {
    val concluido: Boolean get() = series.isNotEmpty() && series.all { it.feita }
}

/**
 * Uma serie como na tela do celular: [valor1] e o peso (ou minutos no cardio, ou segundos no
 * funcional por tempo) e [valor2] as repeticoes (ou km no cardio), com virgula decimal.
 */
@Serializable
data class SerieRelogio(
    val numero: Int,
    val valor1: String,
    val valor2: String,
    val feita: Boolean = false,
    val ultima: String? = null,
)

@Serializable
sealed interface ComandoRelogio {
    /** Marca a serie [serie] do exercicio [exercicio] (indices) com os valores do relogio. */
    @Serializable
    @SerialName("marcar")
    data class Marcar(val exercicio: Int, val serie: Int, val valor1: String, val valor2: String) : ComandoRelogio

    @Serializable
    @SerialName("desmarcar")
    data class Desmarcar(val exercicio: Int, val serie: Int) : ComandoRelogio

    @Serializable
    @SerialName("ajustar_descanso")
    data class AjustarDescanso(val deltaS: Int) : ComandoRelogio

    @Serializable
    @SerialName("pular_descanso")
    data object PularDescanso : ComandoRelogio
}

/** RF13 — Batimentos lidos no relogio durante o treino que comecou em [inicioSessaoMillis]. */
@Serializable
data class LoteFc(val inicioSessaoMillis: Long, val amostras: List<AmostraFc>)

object ProtocoloRelogio {
    /** DataItem com o [EstadoRelogio] (celular -> relogio). */
    const val CAMINHO_ESTADO = "/lrfit/treino"
    /** Mensagem com um [ComandoRelogio] (relogio -> celular). */
    const val CAMINHO_COMANDO = "/lrfit/comando"
    const val CHAVE_JSON = "json"
    /** Mensagem com um [LoteFc] (relogio -> celular). */
    const val CAMINHO_FC = "/lrfit/fc"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun codificar(estado: EstadoRelogio): String = json.encodeToString(EstadoRelogio.serializer(), estado)
    fun estado(texto: String): EstadoRelogio =
        runCatching { json.decodeFromString(EstadoRelogio.serializer(), texto) }.getOrDefault(EstadoRelogio())

    fun codificar(comando: ComandoRelogio): ByteArray =
        json.encodeToString(ComandoRelogio.serializer(), comando).encodeToByteArray()
    fun comando(bytes: ByteArray): ComandoRelogio? =
        runCatching { json.decodeFromString(ComandoRelogio.serializer(), bytes.decodeToString()) }.getOrNull()

    fun codificar(lote: LoteFc): ByteArray = json.encodeToString(LoteFc.serializer(), lote).encodeToByteArray()
    fun lote(bytes: ByteArray): LoteFc? =
        runCatching { json.decodeFromString(LoteFc.serializer(), bytes.decodeToString()) }.getOrNull()

    /** Exercicio que o relogio abre: o primeiro com serie por fazer (ou o ultimo). */
    fun exercicioAtual(estado: EstadoRelogio): Int =
        estado.exercicios.indexOfFirst { !it.concluido }.takeIf { it >= 0 } ?: estado.exercicios.lastIndex.coerceAtLeast(0)
}
