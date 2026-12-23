package app.lrfit.shared.relogio

import app.lrfit.shared.domain.Agenda
import app.lrfit.shared.domain.AmostraFc
import app.lrfit.shared.domain.ConfigCircuito
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.treino.Catalogo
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
    /** Funcional, etapa 2 — circuito em andamento no celular. */
    val circuito: CircuitoRelogio? = null,
    /** RF17 — Musica que toca no celular; nulo = celular com versao sem esse recurso. */
    val musica: MusicaRelogio? = null,
)

/**
 * RF17 — Musica do celular para a tela de musica do relogio. Sem [titulo], [aviso] diz por que
 * (opcao desligada, sem acesso, nada tocando).
 */
@Serializable
data class MusicaRelogio(
    val titulo: String? = null,
    val artista: String? = null,
    val tocando: Boolean = false,
    val aviso: String? = null,
)

/**
 * Circuito (Tabata, EMOM, AMRAP): o relogio monta as fases com [Circuito.fases] e calcula a
 * posicao pelo relogio de parede. [inicioMillis] ja descontadas as pausas terminadas.
 */
@Serializable
data class CircuitoRelogio(
    val config: ConfigCircuito,
    /** Indices em [EstadoRelogio.exercicios], na ordem do circuito. */
    val participantes: List<Int>,
    val inicioMillis: Long,
    val pausadoEm: Long? = null,
    val voltas: Int = 0,
    val encerrado: Boolean = false,
) {
    fun decorridoMs(agora: Long): Long = ((pausadoEm ?: agora) - inicioMillis).coerceAtLeast(0)
}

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

    @Serializable
    @SerialName("pausar_circuito")
    data object PausarCircuito : ComandoRelogio

    @Serializable
    @SerialName("continuar_circuito")
    data object ContinuarCircuito : ComandoRelogio

    /** AMRAP: uma volta completa pela lista. */
    @Serializable
    @SerialName("volta_circuito")
    data object VoltaCircuito : ComandoRelogio

    @Serializable
    @SerialName("encerrar_circuito")
    data object EncerrarCircuito : ComandoRelogio

    /** RF17 — Controle da musica que toca no celular. */
    @Serializable
    @SerialName("musica_tocar_pausar")
    data object MusicaTocarPausar : ComandoRelogio

    @Serializable
    @SerialName("musica_proxima")
    data object MusicaProxima : ComandoRelogio

    @Serializable
    @SerialName("musica_anterior")
    data object MusicaAnterior : ComandoRelogio
}

/** RF13 — Batimentos lidos no relogio durante o treino que comecou em [inicioSessaoMillis]. */
@Serializable
data class LoteFc(val inicioSessaoMillis: Long, val amostras: List<AmostraFc>)

/**
 * Treino do dia na ficha (o mesmo do Inicio do celular), para o Tile e a tela do relogio sem
 * treino em andamento. [nome] como na ficha ("A · Quadriceps & gluteos").
 */
@Serializable
data class TreinoDoDiaRelogio(
    val nome: String,
    /** "Marcado para hoje" ou "Próximo da sequência". */
    val motivo: String,
    val exercicios: List<String> = emptyList(),
    /** Dia (epoch day) em que foi calculado: "hoje" muda a meia-noite. */
    val diaEpoch: Long = 0,
)

object ProtocoloRelogio {
    /** DataItem com o [EstadoRelogio] (celular -> relogio). */
    const val CAMINHO_ESTADO = "/lrfit/treino"
    /** Mensagem com um [ComandoRelogio] (relogio -> celular). */
    const val CAMINHO_COMANDO = "/lrfit/comando"
    const val CHAVE_JSON = "json"
    /** Mensagem com um [LoteFc] (relogio -> celular). */
    const val CAMINHO_FC = "/lrfit/fc"

    /** DataItem com o [TreinoDoDiaRelogio] (celular -> relogio); sem ficha, o JSON e vazio. */
    const val CAMINHO_DO_DIA = "/lrfit/dodia"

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

    fun codificar(doDia: TreinoDoDiaRelogio?): String =
        doDia?.let { json.encodeToString(TreinoDoDiaRelogio.serializer(), it) } ?: ""
    fun doDia(texto: String?): TreinoDoDiaRelogio? =
        texto?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString(TreinoDoDiaRelogio.serializer(), it) }.getOrNull() }

    /** O treino do dia do Inicio, com os nomes dos exercicios, para o relogio. */
    fun doDia(sugestao: Agenda.Sugestao?, catalogo: Catalogo, diaEpoch: Long): TreinoDoDiaRelogio? {
        val treino = sugestao?.treino ?: return null
        return TreinoDoDiaRelogio(
            nome = treino.nome,
            motivo = when (sugestao.motivo) {
                Agenda.Motivo.AGENDADO -> "Marcado para hoje"
                Agenda.Motivo.PROXIMO_DA_SEQUENCIA -> "Próximo da sequência"
            },
            exercicios = treino.itens.map { catalogo.nomeItem(it) },
            diaEpoch = diaEpoch,
        )
    }

    /** Exercicio que o relogio abre: o primeiro com serie por fazer (ou o ultimo). */
    fun exercicioAtual(estado: EstadoRelogio): Int =
        estado.exercicios.indexOfFirst { !it.concluido }.takeIf { it >= 0 } ?: estado.exercicios.lastIndex.coerceAtLeast(0)
}
