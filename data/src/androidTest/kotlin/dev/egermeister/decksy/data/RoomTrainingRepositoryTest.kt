package dev.egermeister.decksy.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.domain.Answer
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.domain.StudySettings
import dev.egermeister.decksy.domain.TrainingSession
import dev.egermeister.decksy.domain.streak
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class RoomTrainingRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "training-${UUID.randomUUID()}.db"
    private lateinit var database: DecksyDatabase
    private lateinit var repository: RoomTrainingRepository
    private val clock = MutableClock(Instant.parse("2026-01-01T23:59:59Z"))
    private var zone: ZoneId = ZoneOffset.UTC
    private var goal = 10
    private var pause: CompletableDeferred<Unit>? = null

    @Before
    fun open() {
        database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        repository = newRepository()
    }

    @After
    fun close() {
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun concurrentStartsAndTapsCommitOnceAndResumeAfterDatabaseRestart() =
        runBlocking {
            seed(10)
            val preview = repository.preview(DECK)
            val starts = (1..5).map { async { repository.start(DECK)!! } }.awaitAll()
            assertEquals(1, starts.map { it.id }.distinct().size)
            val session = starts.first()
            assertEquals(preview, session.slots.map { it.card })
            val accepted = (1..10).map { async { repository.submit(session.identity(), Answer.GOT_IT) } }.awaitAll()
            assertEquals(1, accepted.count { it })
            assertFalse(repository.submit(session.identity().copy(cardId = "wrong"), Answer.HARD))
            database.close()
            open()
            val resumed = repository.start(DECK)!!
            assertEquals(session.id, resumed.id)
            assertEquals(session.slots.map { it.card }, resumed.slots.map { it.card })
            assertEquals(1, resumed.nextSlot)
            assertEquals(Answer.GOT_IT, resumed.slots.first().answer)
            assertEquals(1, repository.observeProgress(DECK).first().seen)
            assertEquals(
                1,
                repository
                    .observeProgress(DECK)
                    .first()
                    .days
                    .single()
                    .count,
            )
        }

    @Test
    fun midnightAndZoneChangesPreserveOrderAndFreezeGoalsOnFirstCredit() =
        runBlocking {
            seed(10)
            val session = repository.start(DECK)!!
            repository.submit(session.identity(), Answer.GOT_IT)
            goal = 20
            clock.value = clock.value.plusSeconds(2)
            repository.submit(session.identity(1), Answer.HARD)
            goal = 30
            repository.submit(session.identity(2), Answer.AGAIN)
            zone = ZoneId.of("America/Los_Angeles")
            repository.submit(session.identity(3), Answer.GOT_IT)
            val days = repository.observeProgress(DECK).first().days
            assertEquals(listOf(10, 20), days.map { it.goal })
            assertEquals(listOf(2, 2), days.map { it.count })
            assertEquals(listOf(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)), days.map { it.date })
            assertEquals(session.slots.map { it.card }, repository.start(DECK)!!.slots.map { it.card })
        }

    @Test
    fun undoLastExclusionRestoresPriorProgressAndOriginalDayAfterRestart() =
        runBlocking {
            seed(1)
            val first = repository.start(DECK)!!
            repository.submit(first.identity(), Answer.HARD)
            val previous = database.trainingDao().progress(DECK).single()
            val next = repository.start(DECK)!!
            repository.submit(next.identity(), Answer.KNOWN)
            assertTrue(repository.observeSession(next.id).first()!!.completed)
            database.close()
            open()
            clock.value = clock.value.plusSeconds(5)
            assertTrue(repository.undoExclusion(next.identity()))
            assertEquals(previous, database.trainingDao().progress(DECK).single())
            assertEquals(
                1,
                repository
                    .observeProgress(DECK)
                    .first()
                    .days
                    .single()
                    .count,
            )
            assertFalse(repository.observeSession(next.id).first()!!.completed)
            assertFalse(repository.undoExclusion(next.identity()))
            assertEquals(next.id, repository.start(DECK)!!.id)
        }

    @Test
    fun firstExclusionUndoReversesSeenAndStreakAndDismissalExpiresUndo() =
        runBlocking {
            seed(10)
            val session = repository.start(DECK)!!
            for (index in 0..8) repository.submit(session.identity(index), Answer.GOT_IT)
            repository.submit(session.identity(9), Answer.KNOWN)
            val today = LocalDate.of(2026, 1, 1)
            assertEquals(1, streak(repository.observeProgress(DECK).first().days, today))
            assertTrue(repository.undoExclusion(session.identity(9)))
            assertEquals(9, repository.observeProgress(DECK).first().seen)
            assertEquals(0, streak(repository.observeProgress(DECK).first().days, today))
            repository.submit(session.identity(9), Answer.KNOWN)
            repository.dismissUndo(session.id)
            assertFalse(repository.undoExclusion(session.identity(9)))
        }

    @Test
    fun laterAcceptedActionOrNewSessionInvalidatesUndoAndStaleIds() =
        runBlocking {
            seed(3)
            val session = repository.start(DECK)!!
            repository.submit(session.identity(), Answer.KNOWN)
            repository.submit(session.identity(1), Answer.HARD)
            assertFalse(repository.undoExclusion(session.identity()))
            repository.submit(session.identity(2), Answer.KNOWN)
            val next = repository.start(DECK)!!
            assertNotEquals(session.id, next.id)
            assertFalse(repository.undoExclusion(session.identity(2)))
            assertFalse(repository.submit(session.identity(2), Answer.GOT_IT))
            assertEquals(1, next.slots.size)
            assertEquals(
                session.slots[1].card.cardId,
                next.slots
                    .single()
                    .card.cardId,
            )
        }

    @Test
    fun repeatedReviewsDoNotIncreaseSeenAndDailyTotalExceedsTarget() =
        runBlocking {
            seed(1)
            repeat(12) {
                val session = repository.start(DECK)!!
                assertTrue(repository.submit(session.identity(), Answer.GOT_IT))
                assertFalse(repository.submit(session.identity(), Answer.GOT_IT))
            }
            val progress = repository.observeProgress(DECK).first()
            assertEquals(1, progress.seen)
            assertEquals(12, progress.days.single().count)
            assertEquals(10, progress.days.single().goal)
        }

    @Test
    fun writeFailureRollsBackProgressDayHistoryAndCursorThenAllowsRetry() =
        runBlocking {
            seed(1)
            val session = repository.start(DECK)!!
            database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_finish BEFORE UPDATE ON study_sessions BEGIN SELECT RAISE(ABORT, 'forced'); END",
            )
            assertTrue(runCatching { repository.submit(session.identity(), Answer.KNOWN) }.isFailure)
            assertTrue(database.trainingDao().progress(DECK).isEmpty())
            assertTrue(database.trainingDao().days().isEmpty())
            assertNull(
                database
                    .trainingDao()
                    .slots(session.id)
                    .single()
                    .answer,
            )
            assertEquals(0, repository.observeSession(session.id).first()!!.nextSlot)
            database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_finish")
            assertTrue(repository.submit(session.identity(), Answer.KNOWN))
            assertTrue(repository.preview(DECK).isEmpty())
            assertNull(repository.start(DECK))
        }

    @Test
    fun cancellationPropagatesWithoutCreditingOrAdvancing() =
        runBlocking {
            seed(1)
            val session = repository.start(DECK)!!
            val entered = CompletableDeferred<Unit>()
            pause = entered
            val job = launch { repository.submit(session.identity(), Answer.GOT_IT) }
            entered.await()
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            assertTrue(database.trainingDao().progress(DECK).isEmpty())
            assertTrue(database.trainingDao().days().isEmpty())
            assertEquals(0, repository.observeSession(session.id).first()!!.nextSlot)
            pause = null
            assertTrue(repository.submit(session.identity(), Answer.GOT_IT))
        }

    @Test
    fun emptyDeckCreatesNoSessionOrProgress() =
        runBlocking {
            seed(0)
            assertTrue(repository.preview(DECK).isEmpty())
            assertNull(repository.start(DECK))
            assertTrue(database.trainingDao().sessions().isEmpty())
            assertTrue(database.trainingDao().progress(DECK).isEmpty())
        }

    private suspend fun seed(count: Int) {
        database.deckDao().upsertDeck(DeckEntity(DECK, 2, "Test", "en-US", "ru-RU"))
        database.deckDao().upsertCards(
            (0 until count).map {
                CardEntity(
                    DECK,
                    "card$it",
                    "term$it",
                    "слово",
                    "The term is used here today.",
                    "term",
                    "noun",
                    "A2",
                    it,
                )
            },
        )
    }

    private fun newRepository(): RoomTrainingRepository {
        val delegate =
            PreferencesSettingsRepository(
                androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
                    java.io.File(context.cacheDir, "unused-${UUID.randomUUID()}.preferences_pb")
                },
            )
        val settings =
            object : dev.egermeister.decksy.domain.SettingsRepository by delegate {
                override val settings =
                    flow {
                        pause?.let {
                            it.complete(Unit)
                            awaitCancellation()
                        }
                        emit(StudySettings(dailyGoal = goal))
                    }
            }
        return RoomTrainingRepository(database, settings, clock, { zone }, Random(42))
    }

    private fun TrainingSession.identity(index: Int = nextSlot) = SlotIdentity(id, index, slots[index].card.cardId)

    private class MutableClock(
        var value: Instant,
    ) : Clock() {
        override fun instant(): Instant = value

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = Clock.fixed(value, zone)
    }

    private companion object {
        const val DECK = "test"
    }
}
