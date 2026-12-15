package app.lrfit.shared.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AjusteSessaoTest {

    private val hora = 3_600_000L
    private val agora = 1_000 * hora

    @Test
    fun `aceita treino de ontem e recusa duracao invalida ou no futuro`() {
        assertNull(AjusteSessao.validar(agora - 24 * hora, 60, agora))
        assertNotNull(AjusteSessao.validar(agora - 24 * hora, null, agora))
        assertNotNull(AjusteSessao.validar(agora - 24 * hora, 0, agora))
        assertNotNull(AjusteSessao.validar(agora - 24 * hora, 301, agora))
        assertNotNull(AjusteSessao.validar(agora - hora / 2, 60, agora))
    }

    @Test
    fun `series andam junto com o inicio`() {
        val sessao = Sessao(
            id = "s",
            inicioMillis = agora,
            fimMillis = agora + hora,
            series = listOf(Serie("supino", 1, 20.0, 10, agora + 10 * 60_000L)),
        )
        val ontem = agora - 24 * hora
        val ajustada = AjusteSessao.deslocar(sessao, ontem, AjusteSessao.fim(ontem, 50))
        assertEquals(ontem + 50 * 60_000L, ajustada.fimMillis)
        assertEquals(ontem + 10 * 60_000L, ajustada.series.single().feitaEmMillis)
    }
}
