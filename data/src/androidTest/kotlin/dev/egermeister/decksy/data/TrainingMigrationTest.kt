package dev.egermeister.decksy.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainingMigrationTest {
    @Test
    fun versionOneMigrationPreservesSessionProgressAndUndoWithInitialAttempt() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-${UUID.randomUUID()}.db"
        createVersionOneDatabase(name)
        val database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        try {
            val slot = database.sessionDao().slots("session").single()
            assertEquals(0L, slot.attempt)
            assertEquals("null", slot.undoSnapshot)
            assertEquals("KNOWN", slot.answer)
            assertNotNull(database.sessionDao().session("session"))
            assertTrue(
                database
                    .trainingDao()
                    .progress("test")
                    .single()
                    .excluded,
            )
            assertEquals(
                1,
                database
                    .trainingDao()
                    .days()
                    .single()
                    .creditedCount,
            )
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun versionTwoMigrationPreservesAttemptsAndAddsUndoIndex() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-v2-${UUID.randomUUID()}.db"
        createVersionOneDatabase(name, 2)
        val database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        try {
            assertEquals(7L, database.sessionDao().slots("session").single().attempt)
            assertEquals(1, database.trainingDao().days().single().creditedCount)
            val details = mutableListOf<String>()
            database.openHelper.readableDatabase.query(
                "EXPLAIN QUERY PLAN UPDATE session_slots SET undoSnapshot = NULL WHERE undoSnapshot IS NOT NULL",
            ).use { cursor ->
                while (cursor.moveToNext()) details.add(cursor.getString(3))
            }
            assertTrue(details.any { it.contains("index_session_slots_undoSnapshot") })
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    private fun createVersionOneDatabase(name: String, version: Int = 1) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val schema =
            instrumentation.context.assets
                .open("dev.egermeister.decksy.data.local.database.DecksyDatabase/$version.json")
                .bufferedReader()
                .use { JSONObject(it.readText()).getJSONObject("database") }
        context.openOrCreateDatabase(name, 0, null).use { sqlite ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: JSONArray()
                for (ordinal in 0 until indices.length()) {
                    val sql = indices.getJSONObject(ordinal).getString("createSql")
                    sqlite.execSQL(sql.replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) sqlite.execSQL(setup.getString(index))
            sqlite.execSQL("INSERT INTO decks VALUES ('test', 2, 'Test', 'en-US', 'ru-RU')")
            sqlite.execSQL(
                """
                INSERT INTO cards
                VALUES ('test', 'card', 'word', 'слово', 'An example here.', 'word', 'noun', 'A2', 0, 0)
                """.trimIndent(),
            )
            sqlite.execSQL(
                """
                INSERT INTO study_sessions
                VALUES ('session', 'test', 'EN_TO_RU', 'COMPLETED', 1, 1, 2)
                """.trimIndent(),
            )
            sqlite.execSQL(
                """
                INSERT INTO session_slots
                (sessionId, slotIndex, deckId, cardId, originallyNew, answer, answeredAt, localDate, undoSnapshot)
                VALUES ('session', 0, 'test', 'card', 1, 'KNOWN', 2, '2026-01-01', 'null')
                """.trimIndent(),
            )
            sqlite.execSQL(
                """
                INSERT INTO card_progress
                VALUES ('test', 'card', 'EN_TO_RU', 2, 1, NULL, NULL, 2, NULL)
                """.trimIndent(),
            )
            if (version == 2) sqlite.execSQL("UPDATE session_slots SET attempt = 7")
            sqlite.execSQL("INSERT INTO study_days VALUES ('2026-01-01', 10, 1, NULL)")
            sqlite.version = version
        }
    }
}
