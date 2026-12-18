package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CicloTreinoTest {
    private fun dia(s: String) = CicloTreino.diaDe(s)!!

    @Test
    fun diaDeConverteDataEmEpochDay() {
        assertEquals(0L, CicloTreino.diaDe("1970-01-01"))
        assertEquals(20805L, CicloTreino.diaDe("2026-12-18"))
        assertEquals(20805L, CicloTreino.diaDe("2026-12-18T21:30:00+00:00"))
        assertNull(CicloTreino.diaDe("ontem"))
    }

    @Test
    fun cicloVaiAteAVesperaDaFichaSeguinteEReimportacaoNoMesmoDiaNaoConta() {
        val fichas = listOf(
            FichaResumo("a", "Ciclo 03", "2026-10-01T10:00:00+00:00"),
            FichaResumo("b", "Ciclo 04", "2026-11-12T10:00:00+00:00"),
            FichaResumo("b2", "Ciclo 04", "2026-11-12T11:00:00+00:00"),
            FichaResumo("c", "Ciclo 05", "2026-12-10T10:00:00+00:00", semanas = 6, ativa = true),
        )
        val ciclos = CicloTreino.ciclos(fichas)
        assertEquals(listOf("a", "b2", "c"), ciclos.map { it.fichaId })
        assertEquals(dia("2026-11-11"), ciclos[0].fimDia)
        assertEquals(dia("2026-12-09"), ciclos[1].fimDia)
        assertNull(ciclos[2].fimDia)
    }

    @Test
    fun inicioEscolhidoValeNoLugarDaCriacao() {
        val ciclos = CicloTreino.ciclos(listOf(FichaResumo("a", "A", "2026-12-18T10:00:00+00:00", inicio = "2026-12-14", ativa = true)))
        assertEquals(dia("2026-12-14"), ciclos.single().inicioDia)
    }

    @Test
    fun posicaoMostraSemanaUltimaSemanaEPassou() {
        val c = CicloTreino.Ciclo("c", "Ciclo 05", dia("2026-12-01"), null, semanas = 4)
        assertEquals(CicloTreino.Posicao(1, 4, CicloTreino.Situacao.EM_ANDAMENTO), CicloTreino.posicao(c, dia("2026-12-07")))
        assertEquals(CicloTreino.Posicao(2, 4, CicloTreino.Situacao.EM_ANDAMENTO), CicloTreino.posicao(c, dia("2026-12-08")))
        assertEquals(CicloTreino.Situacao.ULTIMA_SEMANA, CicloTreino.posicao(c, dia("2026-12-28")).situacao)
        assertEquals(CicloTreino.Posicao(5, 4, CicloTreino.Situacao.PASSOU, 4), CicloTreino.posicao(c, dia("2027-01-01")))
        assertEquals(CicloTreino.Situacao.SEM_DURACAO, CicloTreino.posicao(c.copy(semanas = null), dia("2026-12-08")).situacao)
    }

    @Test
    fun resumoContaSoOsTreinosDoCicloEPorSemana() {
        val c = CicloTreino.Ciclo("c", "Ciclo 05", dia("2026-12-01"), dia("2026-12-14"), semanas = 2)
        val diaMs = 86_400_000L
        fun sessao(d: String, kg: Double, recorde: Boolean = false) = Sessao(
            id = d, inicioMillis = dia(d) * diaMs + 3_600_000,
            series = listOf(Serie("supino", 1, kg, 10, 0, recorde = recorde)),
        )
        val historico = listOf(sessao("2026-11-30", 50.0), sessao("2026-12-01", 40.0, true), sessao("2026-12-14", 60.0), sessao("2026-12-15", 70.0))
        val r = CicloTreino.resumo(c, historico, dia("2026-12-20")) { it / diaMs }
        assertEquals(14, r.dias)
        assertEquals(2, r.treinos)
        assertEquals(1000.0, r.volumeKg)
        assertEquals(1, r.recordes)
        assertEquals(1.0, r.treinosPorSemana)
    }
}
