package app.lrfit.shared.treino

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.lrfit.shared.db.BancoLrFit
import kotlin.test.Test
import kotlin.test.assertEquals

/** O banco que ja esta no celular (versao 2) precisa abrir na versao nova sem perder series. */
class MigracaoBancoTest {

    @Test
    fun `versao 2 ganha as colunas de cardio e mantem as series`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        // serie_local como era na versao 2 (antes do cardio)
        driver.execute(
            null,
            """
            CREATE TABLE serie_local (
              id TEXT NOT NULL PRIMARY KEY, sessao_id TEXT NOT NULL, exercicio_id TEXT NOT NULL,
              exercicio_previsto_id TEXT, numero INTEGER NOT NULL, peso_kg REAL NOT NULL, reps INTEGER NOT NULL,
              feita_em INTEGER NOT NULL, recorde INTEGER NOT NULL DEFAULT 0,
              removida INTEGER NOT NULL DEFAULT 0, enviada INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
            0,
        )
        driver.execute(null, "INSERT INTO serie_local (id, sessao_id, exercicio_id, numero, peso_kg, reps, feita_em) VALUES ('s1', 'x', 'supino', 1, 40.0, 10, 5)", 0)

        assertEquals(3L, BancoLrFit.Schema.version)
        BancoLrFit.Schema.migrate(driver, 2, 3)

        val q = BancoLrFit(driver).treinoQueries
        val antiga = q.seriePorId("s1").executeAsOne()
        assertEquals(40.0, antiga.peso_kg)
        assertEquals(null, antiga.duracao_s)

        q.inserirSerie("s2", "x", "esteira", null, 1, 0.0, 0, 6, 0, 1200, 2.5)
        val cardio = q.seriePorId("s2").executeAsOne()
        assertEquals(1200L, cardio.duracao_s)
        assertEquals(2.5, cardio.distancia_km)
    }
}
