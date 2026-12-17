package app.lrfit.wear

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import app.lrfit.shared.relogio.EstadoRelogio
import app.lrfit.shared.relogio.ProtocoloRelogio
import app.lrfit.shared.relogio.TreinoDoDiaRelogio
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/**
 * Tile do LR-FIT: com treino em andamento no celular, o exercicio e a serie atuais; sem treino,
 * o treino do dia da ficha (o mesmo do Inicio do celular). O toque abre o app do relogio.
 * Atualiza quando o celular publica algo novo ([OuvinteTreino] pede a atualizacao).
 */
class TileTreino : TileService() {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        escopo.future {
            val (estado, doDia) = lerDados()
            val layout = materialScope(this@TileTreino, requestParams.deviceConfiguration) {
                when {
                    estado.ativo -> emAndamento(estado)
                    doDia != null -> treinoDoDia(doDia)
                    else -> semTreino()
                }
            }
            TileBuilders.Tile.Builder()
                .setResourcesVersion(VERSAO_RECURSOS)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .build()
        }

    @Deprecated("Mantido para Wear OS 4 e anteriores")
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        escopo.future { ResourceBuilders.Resources.Builder().setVersion(VERSAO_RECURSOS).build() }

    override fun onDestroy() {
        escopo.cancel()
        super.onDestroy()
    }

    /** Ultimos DataItems publicados pelo celular (ficam guardados no relogio). */
    private suspend fun lerDados(): Pair<EstadoRelogio, TreinoDoDiaRelogio?> {
        var estado = EstadoRelogio()
        var doDia: TreinoDoDiaRelogio? = null
        runCatching {
            val itens = Wearable.getDataClient(this).dataItems.await()
            try {
                itens.forEach { item ->
                    val json = DataMapItem.fromDataItem(item).dataMap.getString(ProtocoloRelogio.CHAVE_JSON)
                    when (item.uri.path) {
                        ProtocoloRelogio.CAMINHO_ESTADO -> json?.let { estado = ProtocoloRelogio.estado(it) }
                        ProtocoloRelogio.CAMINHO_DO_DIA -> doDia = ProtocoloRelogio.doDia(json)
                    }
                }
            } finally {
                itens.release()
            }
        }
        return estado to doDia
    }

    // --- Layouts ---------------------------------------------------------------------------

    private fun MaterialScope.emAndamento(estado: EstadoRelogio): LayoutElementBuilders.LayoutElement {
        val indice = ProtocoloRelogio.exercicioAtual(estado)
        val exercicio = estado.exercicios.getOrNull(indice)
        val serie = exercicio?.series?.firstOrNull { !it.feita }
        val linhaSerie = when {
            exercicio == null -> ""
            serie == null -> "Exercício concluído"
            else -> "Série ${serie.numero} de ${exercicio.series.size}"
        }
        return primaryLayout(
            titleSlot = { text(estado.treinoNome.ifBlank { "Treino" }.layoutString) },
            mainSlot = {
                coluna(
                    text(
                        (exercicio?.nome ?: "Treino em andamento").layoutString,
                        typography = Typography.TITLE_MEDIUM,
                        maxLines = 2,
                    ),
                    text(linhaSerie.layoutString, typography = Typography.BODY_MEDIUM, color = colorScheme.onSurfaceVariant),
                )
            },
            bottomSlot = { botaoAbrir("Abrir") },
        )
    }

    private fun MaterialScope.treinoDoDia(doDia: TreinoDoDiaRelogio): LayoutElementBuilders.LayoutElement {
        // Calculado em outro dia: "marcado para hoje" ja nao vale.
        val motivo = if (doDia.diaEpoch == LocalDate.now().toEpochDay()) doDia.motivo else "Próximo treino"
        val quantidade = doDia.exercicios.size
        return primaryLayout(
            titleSlot = { text(motivo.layoutString) },
            mainSlot = {
                coluna(
                    text("Treino ${doDia.nome}".layoutString, typography = Typography.TITLE_MEDIUM, maxLines = 2),
                    text(
                        "$quantidade ${if (quantidade == 1) "exercício" else "exercícios"} · inicie no celular".layoutString,
                        typography = Typography.BODY_SMALL,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    ),
                )
            },
            bottomSlot = { botaoAbrir("Ver") },
        )
    }

    private fun MaterialScope.semTreino(): LayoutElementBuilders.LayoutElement =
        primaryLayout(
            titleSlot = { text("LR-FIT".layoutString) },
            mainSlot = {
                text(
                    "Inicie o treino no celular para acompanhar aqui.".layoutString,
                    typography = Typography.BODY_MEDIUM,
                    maxLines = 3,
                )
            },
            bottomSlot = { botaoAbrir("Abrir") },
        )

    private fun MaterialScope.botaoAbrir(rotulo: String): LayoutElementBuilders.LayoutElement =
        textEdgeButton(onClick = abrirApp(context), labelContent = { text(rotulo.layoutString) })

    private fun coluna(vararg itens: LayoutElementBuilders.LayoutElement): LayoutElementBuilders.LayoutElement =
        LayoutElementBuilders.Column.Builder()
            .setWidth(DimensionBuilders.expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .apply { itens.forEach { addContent(it) } }
            .build()

    companion object {
        private const val VERSAO_RECURSOS = "1"

        /** Pede ao sistema para redesenhar o Tile (dados novos do celular). */
        fun atualizar(context: Context) {
            runCatching { getUpdater(context).requestUpdate(TileTreino::class.java) }
        }

        private fun abrirApp(context: Context): ModifiersBuilders.Clickable =
            ModifiersBuilders.Clickable.Builder()
                .setId("abrir")
                .setOnClick(
                    ActionBuilders.LaunchAction.Builder()
                        .setAndroidActivity(
                            ActionBuilders.AndroidActivity.Builder()
                                .setPackageName(context.packageName)
                                .setClassName(MainActivity::class.java.name)
                                .build(),
                        )
                        .build(),
                )
                .build()
    }
}
