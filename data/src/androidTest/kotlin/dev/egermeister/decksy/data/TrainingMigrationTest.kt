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
import org.junit.Assert.assertFalse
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
        createLegacyDatabase(name)
        val database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        try {
            val slot = database.sessionDao().slots("session").single()
            assertEquals("EN_TO_RU", slot.direction)
            assertEquals("EN_TO_RU", database.deckDao().findDeck("test")?.practiceMode)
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
        createLegacyDatabase(name, 2)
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

    @Test fun versionThreeKeepsAnUnfinishedForwardPlanAndItsSchedule() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-v3-${UUID.randomUUID()}.db"
        createLegacyDatabase(name, 3)
        context.openOrCreateDatabase(name, 0, null).use { sqlite ->
            sqlite.execSQL("UPDATE study_sessions SET status = 'ACTIVE', finishedAt = NULL")
            sqlite.execSQL("UPDATE card_progress SET excluded = 0, reviewLevel = 3, dueAt = 123456")
            sqlite.execSQL("UPDATE session_slots SET answer = 'GOT_IT', undoSnapshot = NULL")
            sqlite.execSQL(
                "INSERT INTO cards VALUES ('test', 'next', 'next', 'далее', 'Example', 'next', 'noun', 'A2', 1, 0)",
            )
            sqlite.execSQL(
                "INSERT INTO session_slots (sessionId, slotIndex, deckId, cardId, originallyNew) " +
                    "VALUES ('session', 1, 'test', 'next', 1)",
            )
        }
        val database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        try {
            val active = requireNotNull(database.sessionDao().active("test"))
            assertEquals(1, active.nextSlot)
            val slots = database.sessionDao().slots(active.sessionId)
            assertEquals(listOf("card", "next"), slots.map { it.cardId })
            assertTrue(slots.all { it.direction == "EN_TO_RU" })
            assertTrue(slots.none { it.hintRevealed })
            assertEquals("GOT_IT", slots.first().answer)
            assertEquals(123456L, database.trainingDao().progress("test").single().dueAt)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun versionFivePreservesDeckProgressAndUsesTheBuiltInSelectionByDefault() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-v5-${UUID.randomUUID()}.db"
        createLegacyDatabase(name, 5)
        val database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        try {
            val deck = requireNotNull(database.deckDao().findDeck("test"))
            assertFalse(deck.personal)
            assertFalse(deck.selected)
            assertTrue(database.trainingDao().progress("test").single().excluded)
            assertEquals(1, database.trainingDao().days().single().creditedCount)
            assertEquals("KNOWN", database.sessionDao().slots("session").single().answer)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    private fun createLegacyDatabase(name: String, version: Int = 1) {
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
            sqlite.execSQL(
                "INSERT INTO decks (deckId, contentVersion, name, sourceLanguage, targetLanguage)" +
                    " VALUES ('test', 2, 'Test', 'en-US', 'ru-RU')",
            )
            sqlite.execSQL(
                """
                INSERT INTO cards (
                    deckId, cardId, term, translation, example, highlight, partOfSpeech, level, ordinal, retired
                )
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
