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

    @Test
    fun medidasDoComecoEDoFimDoCiclo() {
        val inicio = CicloTreino.diaDe("2026-11-01")!!
        val ciclo = CicloTreino.Ciclo("f", "Ciclo", inicio, CicloTreino.diaDe("2026-11-30"), 4)
        val medidas = listOf(
            Medida("1", "2026-10-10", pesoKg = 70.0),
            Medida("2", "2026-10-25", pesoKg = 65.0, cinturaCm = 80.0),
            Medida("3", "2026-11-15", pesoKg = 64.0),
            Medida("4", "2026-11-28", pesoKg = 63.5),
            Medida("5", "2026-12-10", pesoKg = 60.0),
        )
        val r = CicloTreino.medidas(ciclo, medidas, inicio + 100)
        // Peso: 25/10 (ate 14 dias antes) -> 28/11 (ultimo dentro). Cintura: so um registro, fica de fora.
        assertEquals(listOf(CicloTreino.MedidaCiclo(CampoMedida.PESO, 65.0, 63.5, "2026-10-25", "2026-11-28")), r)
    }

    @Test
    fun cargasDoPrimeiroEDoUltimoTreinoDoCiclo() {
        val ciclo = CicloTreino.Ciclo("f", "Ciclo", 10, 40, null)
        fun s(id: String, dia: Long, vararg series: Serie) = Sessao(id, dia, series = series.toList())
        fun serie(ex: String, kg: Double) = Serie(ex, 1, kg, 10, 0)
        val historico = listOf(
            s("a", 12, serie("supino", 30.0), serie("supino", 32.0), serie("rosca", 10.0)),
            s("b", 20, serie("supino", 34.0)),
            s("c", 30, serie("supino", 35.0), serie("rosca", 12.0), serie("prancha", 0.0)),
            s("fora", 50, serie("supino", 50.0)),
        )
        val r = CicloTreino.cargas(ciclo, historico, 100, { it })
        assertEquals(
            listOf(CicloTreino.CargaCiclo("supino", 32.0, 35.0, 3), CicloTreino.CargaCiclo("rosca", 10.0, 12.0, 2)),
            r,
        )
    }
}
