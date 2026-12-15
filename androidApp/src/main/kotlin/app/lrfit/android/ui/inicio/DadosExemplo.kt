package app.lrfit.android.ui.inicio

import app.lrfit.shared.domain.Equipamento
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.Serie
import app.lrfit.shared.domain.Sessao

/** Dados de exemplo enquanto o banco local e a importacao de PDF nao existem. */
internal object DadosExemplo {

    private const val DIA = 86_400_000L

    val catalogo: Map<String, Exercicio> = listOf(
        Exercicio("puxada-alta-aberta", "Puxada alta pegada aberta", "dorsais", listOf("biceps", "deltoides"), Equipamento.MAQUINA),
        Exercicio("remada-curvada", "Remada curvada com barra", "dorsais", listOf("trapezio", "biceps", "lombar"), Equipamento.BARRA),
        Exercicio("remada-baixa", "Remada baixa no cabo", "dorsais", listOf("trapezio", "biceps"), Equipamento.CABO),
        Exercicio("rosca-direta", "Rosca direta com barra", "biceps", listOf("antebracos"), Equipamento.BARRA),
        Exercicio("rosca-martelo", "Rosca martelo", "biceps", listOf("antebracos"), Equipamento.HALTER, incrementoKg = 1.0),
    ).associateBy { it.id }

    val treinoDeHoje: List<Exercicio> = catalogo.values.toList()

    private val nomes = mapOf(
        "dorsais" to "Dorsais",
        "biceps" to "Bíceps",
        "trapezio" to "Trapézio",
        "lombar" to "Lombar",
        "antebracos" to "Antebraços",
        "deltoides" to "Deltoides",
    )

    fun nomeMusculo(id: String): String = nomes[id] ?: id

    private fun s(ex: String, n: Int, kg: Double, reps: Int) = Serie(ex, n, kg, reps, 0)

    val historico: List<Sessao> = listOf(
        Sessao(
            id = "exemplo-1",
            inicioMillis = 1 * DIA,
            series = listOf(
                s("puxada-alta-aberta", 1, 40.0, 12), s("puxada-alta-aberta", 2, 45.0, 10), s("puxada-alta-aberta", 3, 45.0, 10),
                s("remada-curvada", 1, 30.0, 10), s("remada-curvada", 2, 30.0, 10), s("remada-curvada", 3, 30.0, 9),
                s("rosca-direta", 1, 20.0, 12), s("rosca-direta", 2, 20.0, 10), s("rosca-direta", 3, 20.0, 10),
                s("rosca-martelo", 1, 10.0, 12), s("rosca-martelo", 2, 10.0, 12),
            ),
        ),
    )
}
