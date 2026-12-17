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

        BancoLrFit.Schema.migrate(driver, 2, 3)

        driver.execute(null, "INSERT INTO serie_local (id, sessao_id, exercicio_id, numero, peso_kg, reps, feita_em, duracao_s) VALUES ('s2', 'x', 'esteira', 1, 0.0, 0, 6, 1200)", 0)
        val antiga = driver.executeQuery(null, "SELECT peso_kg, duracao_s FROM serie_local WHERE id = 's1'", { c ->
            c.next()
            app.cash.sqldelight.db.QueryResult.Value(c.getDouble(0) to c.getLong(1))
        }, 0).value
        assertEquals(40.0 to null, antiga)
    }

    @Test
    fun `versao 3 ganha os batimentos e mantem sessoes e series`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        // Tabelas como eram na versao 3 (antes da frequencia cardiaca)
        driver.execute(
            null,
            """
            CREATE TABLE sessao_local (
              id TEXT NOT NULL PRIMARY KEY, usuario_id TEXT NOT NULL, treino_id TEXT, inicio INTEGER NOT NULL,
              fim INTEGER, descartada INTEGER NOT NULL DEFAULT 0, versao INTEGER NOT NULL DEFAULT 1,
              versao_enviada INTEGER NOT NULL DEFAULT 0, tipo_dia_id TEXT, plano TEXT
            )
            """.trimIndent(),
            0,
        )
        driver.execute(null, "INSERT INTO sessao_local (id, usuario_id, inicio) VALUES ('x', 'u', 1000)", 0)

        assertEquals(4L, BancoLrFit.Schema.version)
        BancoLrFit.Schema.migrate(driver, 3, 4)

        val q = BancoLrFit(driver).treinoQueries
        val sessao = q.sessaoPorId("x").executeAsOne()
        assertEquals(1000L, sessao.inicio)
        assertEquals(null, sessao.fc_media)

        q.inserirAmostraFc("x", 2000, 110)
        q.inserirAmostraFc("x", 2000, 999) // mesmo momento: ignorada
        q.inserirAmostraFc("x", 3000, 130)
        assertEquals(listOf(110L, 130L), q.amostrasFcDaSessao("x").executeAsList().map { it.bpm })
        q.atualizarFcSessao("galaxy_watch", 120, 130, "x")
        assertEquals(120L, q.sessaoPorId("x").executeAsOne().fc_media)
    }
}
