package dev.egermeister.decksy.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.domain.DeckImportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RoomDeckRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "decksy-test-${UUID.randomUUID()}.db"
    private lateinit var database: DecksyDatabase

    @Before
    fun openDatabase() {
        database = Room.databaseBuilder(context, DecksyDatabase::class.java, databaseName).build()
    }

    @After
    fun deleteDatabase() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun importsTheApprovedDeckInAssetOrder() =
        runBlocking {
            val asset = AssetDeckSource(context)
            val document = Json.parseToJsonElement(asset.read()).jsonObject
            val expectedIds =
                document.getValue("cards").jsonArray.map {
                    it.jsonObject
                        .getValue("id")
                        .jsonPrimitive.content
                }
            val repository = RoomDeckRepository(database, asset)

            assertEquals(1, repository.importBundledDeck().version)
            assertEquals(1_000, expectedIds.size)
            assertEquals(expectedIds, repository.observeCards(DECK_ID).first().map { it.id })
        }

    @Test
    fun reopeningSameVersionDoesNotWrite() =
        runBlocking {
            val original = document(BASE_VERSION, card(FIRST_ID, "train"), card(SECOND_ID, "bus"))
            repository(original).importBundledDeck()
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_reseed BEFORE UPDATE ON cards
                BEGIN SELECT RAISE(ABORT, 'unexpected rewrite'); END
                """.trimIndent(),
            )
            database.close()
            openDatabase()

            val restarted = repository(original)
            assertEquals(listOf(FIRST_ID, SECOND_ID), restarted.observeCards(DECK_ID).first().map { it.id })
            assertEquals(BASE_VERSION, restarted.importBundledDeck().version)
            assertEquals(listOf(FIRST_ID, SECOND_ID), restarted.observeCards(DECK_ID).first().map { it.id })
        }

    @Test
    fun rejectsMalformedInputWithoutChangingTheLastValidDeck() =
        runBlocking {
            val original = repository(document(BASE_VERSION, card(FIRST_ID, "train")))
            original.importBundledDeck()

            assertRejected(repository("{"))
            assertRejected(repository(document(UPGRADE_VERSION, card(FIRST_ID, "train"), card(FIRST_ID, "bus"))))
            assertRejected(repository(document(UPGRADE_VERSION, card(SECOND_ID, "bus", highlight = "noon"))))

            assertEquals(BASE_VERSION, database.deckDao().findDeck(DECK_ID)?.contentVersion)
            assertEquals(listOf(FIRST_ID), original.observeCards(DECK_ID).first().map { it.id })
        }

    @Test
    fun rollsBackDeckVersionRetirementAndPreviouslyWrittenCardsOnFailure() =
        runBlocking {
            val original = repository(document(BASE_VERSION, card(FIRST_ID, "train")))
            original.importBundledDeck()
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_card BEFORE INSERT ON cards WHEN NEW.cardId = '$THIRD_ID'
                BEGIN SELECT RAISE(ABORT, 'forced write failure'); END
                """.trimIndent(),
            )

            assertRejected(repository(document(UPGRADE_VERSION, card(SECOND_ID, "bus"), card(THIRD_ID, "tram"))))

            assertEquals(BASE_VERSION, database.deckDao().findDeck(DECK_ID)?.contentVersion)
            assertEquals(listOf(FIRST_ID), original.observeCards(DECK_ID).first().map { it.id })
            assertNull(singleValue("SELECT cardId FROM cards WHERE cardId = '$SECOND_ID'"))
        }

    @Test
    fun updatesInPlaceAndRetiresCardsReferencedByProgressAndActiveSessions() =
        runBlocking {
            val original = repository(document(BASE_VERSION, card(FIRST_ID, "train"), card(SECOND_ID, "bus")))
            original.importBundledDeck()
            insertStudyHistory()
            val updatedCard = card(FIRST_ID, "train", translation = "поезд")
            val updated = repository(document(UPGRADE_VERSION, card(THIRD_ID, "tram"), updatedCard))

            assertEquals(UPGRADE_VERSION, updated.importBundledDeck().version)
            val cards = updated.observeCards(DECK_ID).first()
            assertEquals(listOf(THIRD_ID, FIRST_ID), cards.map { it.id })
            assertEquals("поезд", cards.last().translation)
            assertEquals("1", singleValue("SELECT retired FROM cards WHERE cardId = '$SECOND_ID'"))
            assertEquals("2", singleValue("SELECT reviewLevel FROM card_progress WHERE cardId = '$FIRST_ID'"))
            assertEquals("1", singleValue("SELECT excluded FROM card_progress WHERE cardId = '$SECOND_ID'"))
            assertEquals(
                SECOND_ID,
                singleValue(
                    """
                    SELECT q.cardId FROM session_slots q JOIN study_sessions s USING (sessionId)
                    WHERE s.status = 'ACTIVE'
                    """.trimIndent(),
                ),
            )
            assertEquals("20", singleValue("SELECT goalSnapshot FROM study_days"))
            assertEquals(UPGRADE_VERSION, original.importBundledDeck().version)
        }

    @Test
    fun preferenceChangesPreserveHistoricalDailyGoals() =
        runBlocking {
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO study_days (localDate, goalSnapshot, creditedCount) VALUES ('2026-01-01', 20, 1)",
            )
            val file = File.createTempFile("settings-", ".preferences_pb", context.cacheDir)
            val job = SupervisorJob()
            try {
                val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
                val settings = PreferencesSettingsRepository(store)
                settings.setDailyGoal(30)
                assertEquals(30, settings.settings.first().dailyGoal)
                assertEquals("20", singleValue("SELECT goalSnapshot FROM study_days"))
            } finally {
                job.cancelAndJoin()
                file.delete()
            }
        }

    private fun repository(content: String) = RoomDeckRepository(database) { content }

    private suspend fun assertRejected(repository: RoomDeckRepository) {
        val result = runCatching { repository.importBundledDeck() }
        assertTrue("Expected a deck import failure, got $result", result.exceptionOrNull() is DeckImportException)
    }

    private fun singleValue(sql: String): String? =
        database.openHelper.readableDatabase
            .query(sql)
            .use { if (it.moveToFirst()) it.getString(0) else null }

    private fun insertStudyHistory() {
        val sqlite = database.openHelper.writableDatabase
        sqlite.execSQL(
            """
            INSERT INTO card_progress
                (deckId, cardId, direction, seenAt, excluded, reviewLevel, dueAt, lastSeenAt, lastRating)
            VALUES ('$DECK_ID', '$FIRST_ID', 'EN_TO_RU', 1, 0, 2, 200, 1, 'HARD'),
                   ('$DECK_ID', '$SECOND_ID', 'EN_TO_RU', 1, 1, NULL, NULL, 1, NULL)
            """.trimIndent(),
        )
        sqlite.execSQL(
            """
            INSERT INTO study_sessions (sessionId, deckId, direction, status, nextSlot, startedAt)
            VALUES ('active', '$DECK_ID', 'EN_TO_RU', 'ACTIVE', 0, 1)
            """.trimIndent(),
        )
        sqlite.execSQL(
            """
            INSERT INTO session_slots (sessionId, slotIndex, deckId, cardId, originallyNew)
            VALUES ('active', 0, '$DECK_ID', '$SECOND_ID', 0)
            """.trimIndent(),
        )
        sqlite.execSQL("INSERT INTO study_days (localDate, goalSnapshot, creditedCount) VALUES ('2026-01-01', 20, 1)")
    }

    private fun document(
        version: Int,
        vararg cards: JsonObject,
    ): String =
        buildJsonObject {
            put("schemaVersion", 1)
            put("version", version)
            put("deckId", DECK_ID)
            put("name", "Everyday English")
            put("sourceLanguage", "en-US")
            put("targetLanguage", "ru-RU")
            putJsonArray("cards") { cards.forEach { add(it) } }
        }.toString()

    private fun card(
        id: String,
        term: String,
        translation: String = "слово",
        highlight: String = term,
    ) = buildJsonObject {
        put("id", id)
        put("term", term)
        put("translation", translation)
        put("example", "The $term leaves before noon today.")
        put("highlight", highlight)
        put("partOfSpeech", "noun")
        put("level", "A2")
    }

    private companion object {
        const val DECK_ID = "decksy.everyday-english.en-ru"
        const val BASE_VERSION = 2
        const val UPGRADE_VERSION = 3
        const val FIRST_ID = "00000000-0000-4000-8000-000000000001"
        const val SECOND_ID = "00000000-0000-4000-8000-000000000002"
        const val THIRD_ID = "00000000-0000-4000-8000-000000000003"
    }
}
