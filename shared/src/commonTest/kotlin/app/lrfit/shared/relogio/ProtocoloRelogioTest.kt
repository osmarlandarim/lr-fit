package app.lrfit.shared.relogio

import app.lrfit.shared.domain.Agenda
import app.lrfit.shared.domain.Exercicio
import app.lrfit.shared.domain.ItemTreino
import app.lrfit.shared.domain.TipoMedida
import app.lrfit.shared.domain.Treino
import app.lrfit.shared.treino.Catalogo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProtocoloRelogioTest {

    private val estado = EstadoRelogio(
        ativo = true,
        treinoNome = "Treino A",
        inicioMillis = 1000,
        exercicios = listOf(
            ExercicioRelogio("Supino", series = listOf(SerieRelogio(1, "20", "10", feita = true), SerieRelogio(2, "20", "10"))),
            ExercicioRelogio("Prancha", TipoMedida.TEMPO, 5.0, listOf(SerieRelogio(1, "30", ""))),
        ),
        descansoFimMillis = 5000,
        descansoTotalS = 60,
        proximo = "Prancha",
    )

    @Test
    fun estadoIdaEVolta() {
        assertEquals(estado, ProtocoloRelogio.estado(ProtocoloRelogio.codificar(estado)))
    }

    @Test
    fun loteDeBatimentosIdaEVolta() {
        val lote = LoteFc(1000, listOf(app.lrfit.shared.domain.AmostraFc(2000, 110), app.lrfit.shared.domain.AmostraFc(3000, 120)))
        assertEquals(lote, ProtocoloRelogio.lote(ProtocoloRelogio.codificar(lote)))
        assertNull(ProtocoloRelogio.lote("x".encodeToByteArray()))
    }

    @Test
    fun textoInvalidoViraSemTreino() {
        assertEquals(EstadoRelogio(), ProtocoloRelogio.estado("lixo"))
    }

    @Test
    fun comandosIdaEVolta() {
        val comandos = listOf(
            ComandoRelogio.Marcar(0, 1, "22,5", "10"),
            ComandoRelogio.Desmarcar(1, 0),
            ComandoRelogio.AjustarDescanso(15),
            ComandoRelogio.PularDescanso,
        )
        comandos.forEach { assertEquals(it, ProtocoloRelogio.comando(ProtocoloRelogio.codificar(it))) }
        assertNull(ProtocoloRelogio.comando("{}".encodeToByteArray()))
    }

    @Test
    fun ajustesDoRelogioPorMedida() {
        assertEquals("22,5", AjusteRelogio.ajustar(TipoMedida.CARGA_REPS, 1, "20", 2.5, 1))
        assertEquals("0", AjusteRelogio.ajustar(TipoMedida.CARGA_REPS, 1, "1", 2.5, -1))
        assertEquals("11", AjusteRelogio.ajustar(TipoMedida.CARGA_REPS, 2, "10", 2.5, 1))
        assertEquals("35", AjusteRelogio.ajustar(TipoMedida.TEMPO, 1, "30", 5.0, 1))
        assertEquals("21", AjusteRelogio.ajustar(TipoMedida.TEMPO_DISTANCIA, 1, "20", 1.0, 1))
        assertEquals("2,6", AjusteRelogio.ajustar(TipoMedida.TEMPO_DISTANCIA, 2, "2,5", 1.0, 1))
        assertEquals("0,1", AjusteRelogio.ajustar(TipoMedida.TEMPO_DISTANCIA, 2, "", 1.0, 1))
        assertEquals("16", AjusteRelogio.ajustar(TipoMedida.REPS, 2, "15", 0.0, 1))
        assertEquals("1,25", AjusteRelogio.formatar(1.25))
        assertEquals(listOf(2), AjusteRelogio.campos(TipoMedida.REPS).map { it.indice })
        assertEquals("20 kg × 10", AjusteRelogio.resumo(TipoMedida.CARGA_REPS, "20", "10"))
        assertEquals("20 min", AjusteRelogio.resumo(TipoMedida.TEMPO_DISTANCIA, "20", ""))
    }

    @Test
    fun exercicioAtualEOPrimeiroComSeriePorFazer() {
        assertEquals(0, ProtocoloRelogio.exercicioAtual(estado))
        val tudoFeito = estado.copy(exercicios = estado.exercicios.map { e -> e.copy(series = e.series.map { it.copy(feita = true) }) })
        assertEquals(1, ProtocoloRelogio.exercicioAtual(tudoFeito))
        assertEquals(0, ProtocoloRelogio.exercicioAtual(EstadoRelogio()))
    }

    @Test
    fun treinoDoDiaComNomesDosExercicios() {
        val catalogo = Catalogo(
            exercicios = mapOf("ex1" to Exercicio("ex1", "Hack squat", "quadriceps")),
            musculos = emptyMap(),
        )
        val treino = Treino(id = "t1", nome = "A · Quadríceps", itens = listOf(ItemTreino("ex1"), ItemTreino("ex1", nomeExibicao = "Hack unilateral"), ItemTreino("sumiu")))
        val doDia = ProtocoloRelogio.doDia(Agenda.Sugestao(treino, Agenda.Motivo.PROXIMO_DA_SEQUENCIA), catalogo, 20_000)!!
        assertEquals("A · Quadríceps", doDia.nome)
        assertEquals("Próximo da sequência", doDia.motivo)
        // Como no Inicio do celular: o nome escrito na ficha, quando houver.
        assertEquals(listOf("Hack squat", "Hack unilateral", "Exercício"), doDia.exercicios)
        assertEquals(doDia, ProtocoloRelogio.doDia(ProtocoloRelogio.codificar(doDia)))
    }

    @Test
    fun semFichaNaoHaTreinoDoDia() {
        val catalogo = Catalogo(exercicios = emptyMap(), musculos = emptyMap())
        assertNull(ProtocoloRelogio.doDia(null, catalogo, 0))
        assertEquals("", ProtocoloRelogio.codificar(null as TreinoDoDiaRelogio?))
        assertNull(ProtocoloRelogio.doDia(""))
        assertNull(ProtocoloRelogio.doDia("lixo"))
    }

    @Test
    fun musicaEComandosDeMusicaIdaEVolta() {
        val estado = EstadoRelogio(ativo = true, treinoNome = "A", musica = MusicaRelogio(titulo = "Song", artista = "Banda", tocando = true))
        assertEquals(estado, ProtocoloRelogio.estado(ProtocoloRelogio.codificar(estado)))
        listOf(ComandoRelogio.MusicaTocarPausar, ComandoRelogio.MusicaProxima, ComandoRelogio.MusicaAnterior).forEach {
            assertEquals(it, ProtocoloRelogio.comando(ProtocoloRelogio.codificar(it)))
        }
        // Celular sem o recurso (versao antiga): o relogio recebe musica nula e mostra o aviso.
        assertNull(ProtocoloRelogio.estado("""{"ativo":true}""").musica)
    }
}
