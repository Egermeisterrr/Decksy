package dev.egermeister.decksy.data

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.data.local.entity.StudySessionEntity
import dev.egermeister.decksy.data.local.preferences.PreferencesSettingsRepository
import dev.egermeister.decksy.data.repository.RoomDeckRepository
import dev.egermeister.decksy.data.repository.RoomTrainingRepository
import dev.egermeister.decksy.domain.learning.streak
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomTrainingRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "training-${UUID.randomUUID()}.db"
    private lateinit var database: DecksyDatabase
    private lateinit var repository: RoomTrainingRepository
    private val clock = MutableClock(Instant.parse("2026-01-01T23:59:59Z"))
    private var zone: ZoneId = ZoneOffset.UTC
    private val writeGuard = SettingsWriteGuard()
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

    @Test fun reverseExclusionUndoKeepsForwardScheduleAndCountsOneSeenCard() = runBlocking {
        seed(1)
        val forward = repository.start(DECK)!!.identity()
        assertTrue(repository.submit(forward, Answer.GOT_IT))
        val saved = database.trainingDao().progress(DECK).single()
        assertTrue(repository.switchMode(DECK, PracticeMode.RU_TO_EN, null))
        assertTrue(repository.preview(DECK).single().originallyNew)
        val reverse = repository.start(DECK)!!.identity()
        assertTrue(repository.submit(reverse, Answer.KNOWN))
        assertFalse(repository.hasEligibleCards(DECK))
        assertEquals(1, repository.observeProgress(DECK).first().seen)
        assertEquals(2, repository.observeProgress(DECK).first().days.single().count)
        assertTrue(repository.undoExclusion(reverse))
        assertEquals(saved, database.trainingDao().progress(DECK).single())
        assertEquals(1, repository.observeProgress(DECK).first().days.single().count)
        assertTrue(repository.submit(repository.start(DECK)!!.identity(), Answer.AGAIN))
        assertEquals(setOf(1, 3), database.trainingDao().progress(DECK).map { it.reviewLevel }.toSet())
        assertTrue(repository.submit(repository.start(DECK)!!.identity(), Answer.KNOWN))
        assertTrue(repository.switchMode(DECK, PracticeMode.MIXED, null))
        assertTrue(repository.hasEligibleCards(DECK))
        assertEquals(Direction.EN_TO_RU, repository.preview(DECK).single().direction)
    }

    @Test fun modeSwitchWaitsForReminderDeliveryBeforeEnteringRoom() = runBlocking {
        seed(1)
        val change = writeGuard.withLock {
            assertTrue(repository.hasEligibleCards(DECK))
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                repository.switchMode(DECK, PracticeMode.RU_TO_EN, null)
            }
            // Let any already queued Room transaction run before checking the mode at posting time.
            database.withTransaction {
                assertEquals("EN_TO_RU", database.deckDao().findDeck(DECK)?.practiceMode)
            }
            assertFalse(pending.isCompleted)
            pending
        }
        assertTrue(change.await())
        assertEquals(PracticeMode.RU_TO_EN, repository.observeProgress(DECK).first().mode)
    }

    @Test fun hintSurvivesRestartOnlyForTheCurrentReverseAttempt() = runBlocking {
        seed(2)
        val forward = repository.start(DECK)!!
        assertFalse(repository.revealHint(forward.identity()))
        assertTrue(repository.switchMode(DECK, PracticeMode.RU_TO_EN, forward.id))
        val session = repository.start(DECK)!!
        val first = session.identity()
        assertFalse(repository.revealHint(session.identity(1)))
        assertTrue(repository.revealHint(first))
        assertFalse(repository.revealHint(first))
        database.close()
        open()
        val resumed = repository.start(DECK)!!
        assertEquals(first, resumed.identity())
        assertTrue(resumed.slots.first().hintRevealed)
        assertFalse(resumed.slots.last().hintRevealed)
        assertEquals(0, repository.observeProgress(DECK).first().seen)
        assertTrue(repository.observeProgress(DECK).first().days.isEmpty())
        assertTrue(repository.submit(first, Answer.KNOWN))
        assertTrue(repository.undoExclusion(first))
        assertFalse(repository.revealHint(first))
        val retry = repository.start(DECK)!!
        assertFalse(retry.slots.first().hintRevealed)
        assertTrue(repository.switchMode(DECK, PracticeMode.MIXED, session.id))
        assertFalse(repository.revealHint(retry.identity()))
    }

    @Test fun mixedRestartAndConfirmedSwitchRetainOnlyEarnedCredit() = runBlocking {
        seed(10)
        assertTrue(repository.switchMode(DECK, PracticeMode.MIXED, null))
        val plan = repository.preview(DECK)
        val session = repository.start(DECK)!!
        assertEquals(5, plan.count { it.direction == Direction.RU_TO_EN })
        assertTrue(repository.submit(session.identity(), Answer.HARD))
        database.close()
        open()
        assertFalse(repository.switchMode(DECK, PracticeMode.RU_TO_EN, null))
        assertEquals(PracticeMode.MIXED, repository.observeProgress(DECK).first().mode)
        assertEquals(plan, repository.preview(DECK))
        assertEquals(1, repository.start(DECK)!!.nextSlot)
        assertEquals(plan.first().direction.name, database.trainingDao().progress(DECK).single().direction)
        assertTrue(repository.switchMode(DECK, PracticeMode.RU_TO_EN, session.id))
        assertFalse(repository.submit(session.identity(1), Answer.AGAIN))
        assertNull(repository.observeSession(session.id).first())
        assertEquals(1, repository.observeProgress(DECK).first().days.single().count)
        assertEquals(10, repository.preview(DECK).size)
        assertTrue(repository.preview(DECK).all { it.direction == Direction.RU_TO_EN })
    }

    @Test
    fun concurrentStartsAndTapsCommitOnceAndResumeAfterDatabaseRestart() = runBlocking {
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
    fun midnightAndZoneChangesPreserveOrderAndFreezeGoalsOnFirstCredit() = runBlocking {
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
    fun undoLastExclusionRestoresPriorProgressAndOriginalDayAfterRestart() = runBlocking {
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
    fun firstExclusionUndoReversesSeenAndStreakAndDismissalExpiresUndo() = runBlocking {
        seed(10)
        val session = repository.start(DECK)!!
        for (index in 0..8) repository.submit(session.identity(index), Answer.GOT_IT)
        repository.submit(session.identity(9), Answer.KNOWN)
        val today = LocalDate.of(2026, 1, 1)
        assertEquals(1, streak(repository.observeProgress(DECK).first().days, today))
        assertTrue(
            repository
                .observeSession(session.id)
                .first()!!
                .slots
                .last()
                .undoAvailable,
        )
        assertTrue(repository.undoExclusion(session.identity(9)))
        assertFalse(
            repository
                .observeSession(session.id)
                .first()!!
                .slots
                .last()
                .undoAvailable,
        )
        assertEquals(9, repository.observeProgress(DECK).first().seen)
        assertEquals(0, streak(repository.observeProgress(DECK).first().days, today))
        val reopened = repository.start(DECK)!!
        repository.submit(reopened.identity(9), Answer.KNOWN)
        assertTrue(repository.dismissUndo(reopened.identity(9)))
        assertFalse(
            repository
                .observeSession(session.id)
                .first()!!
                .slots
                .last()
                .undoAvailable,
        )
        assertFalse(repository.undoExclusion(reopened.identity(9)))
    }

    @Test
    fun laterAcceptedActionOrNewSessionInvalidatesUndoAndStaleIds() = runBlocking {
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
    fun repeatedReviewsDoNotIncreaseSeenAndDailyTotalExceedsTarget() = runBlocking {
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
    fun writeFailureRollsBackProgressDayHistoryAndCursorThenAllowsRetry() = runBlocking {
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
                .sessionDao()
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
    fun cancellationPropagatesWithoutCreditingOrAdvancing() = runBlocking {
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
    fun emptyDeckCreatesNoSessionOrProgress() = runBlocking {
        seed(0)
        assertTrue(repository.preview(DECK).isEmpty())
        assertNull(repository.start(DECK))
        assertNull(database.sessionDao().active(DECK))
        assertTrue(database.trainingDao().progress(DECK).isEmpty())
    }

    @Test
    fun delayedActionsCannotCrossUndoAttemptsEvenAfterRestart() = runBlocking {
        seed(1)
        val first = repository.start(DECK)!!.identity()
        assertTrue(repository.submit(first, Answer.KNOWN))
        assertFalse(repository.submit(first, Answer.KNOWN))
        assertTrue(repository.undoExclusion(first))
        assertFalse(repository.undoExclusion(first))
        database.close()
        open()
        val second = repository.start(DECK)!!.identity()
        assertEquals(first.attempt + 1, second.attempt)
        assertFalse(repository.submit(first, Answer.GOT_IT))
        assertFalse(repository.dismissUndo(first))
        assertTrue(repository.submit(second, Answer.KNOWN))
        database.close()
        open()
        // Both answers used the same Clock instant. The persisted attempt distinguishes them.
        assertEquals(
            second.attempt,
            repository
                .observeSession(second.sessionId)
                .first()!!
                .slots
                .single()
                .attempt,
        )
        assertFalse(repository.submit(first, Answer.HARD))
        assertFalse(repository.undoExclusion(first))
        assertFalse(repository.dismissUndo(first))
        assertEquals(
            1,
            repository
                .observeProgress(DECK)
                .first()
                .days
                .single()
                .count,
        )
        assertTrue(repository.undoExclusion(second))
        assertFalse(repository.undoExclusion(second))
        assertEquals(0, repository.observeProgress(DECK).first().seen)
        assertEquals(second.attempt + 1, repository.start(DECK)!!.identity().attempt)
    }

    @Test
    fun delayedDismissalDoesNotClearLaterSlotUndoAndDismissalIsIdempotent() = runBlocking {
        seed(2)
        val session = repository.start(DECK)!!
        val first = session.identity(0)
        val second = session.identity(1)
        assertTrue(repository.submit(first, Answer.KNOWN))
        assertTrue(repository.submit(second, Answer.KNOWN))
        assertFalse(repository.dismissUndo(first))
        assertTrue(repository.undoExclusion(second))
        val reopened = repository.start(DECK)!!.identity()
        assertTrue(repository.submit(reopened, Answer.KNOWN))
        assertFalse(repository.dismissUndo(second))
        assertTrue(repository.dismissUndo(reopened))
        assertFalse(repository.dismissUndo(reopened))
        assertFalse(repository.undoExclusion(reopened))
    }

    @Test
    fun targetedSessionQueriesKeepActiveOrderingAndDetectOtherActiveSessions() = runBlocking {
        seed(1)
        val sessions = database.sessionDao()
        val template = StudySessionEntity("z", DECK, "EN_TO_RU", "ACTIVE", 0, 100, null)
        listOf(
            template,
            template.copy(sessionId = "a"),
            template.copy(sessionId = "older", startedAt = 50),
            template.copy(sessionId = "done", status = "COMPLETED", startedAt = 1),
            template.copy(sessionId = "reverse", direction = "RU_TO_EN", startedAt = 0),
        ).forEach { sessions.save(it) }
        assertEquals("older", sessions.active(DECK)?.sessionId)
        assertEquals("z", sessions.session("z")?.sessionId)
        assertNull(sessions.session("missing"))
        assertTrue(sessions.hasOtherActive("older", DECK))
        sessions.save(template.copy(sessionId = "older", status = "COMPLETED", startedAt = 50))
        assertEquals("a", sessions.active(DECK)?.sessionId)
        assertNull(sessions.active("missing"))
    }

    @Test
    fun dictionaryUpgradeKeepsRetiredSessionContentAvailableAfterRestart() = runBlocking {
        val firstId = "00000000-0000-4000-8000-000000000001"
        val secondId = "00000000-0000-4000-8000-000000000002"
        val imported = RoomDeckRepository(database) { document(2, firstId, "train") }.importBundledDeck()
        val original = repository.start(imported.id)!!
        RoomDeckRepository(database) { document(3, secondId, "bus") }.importBundledDeck()
        database.close()
        open()
        val resumed = repository.start(imported.id)!!
        assertEquals(original.id, resumed.id)
        assertEquals(original.slots, resumed.slots)
        assertTrue(
            database
                .sessionDao()
                .cards(resumed.id)
                .single()
                .retired,
        )
        assertEquals(original.slots, repository.observeSession(original.id).first()!!.slots)
        val active = RoomDeckRepository(database) { error("No import needed") }.observeCards(imported.id).first()
        assertEquals(listOf(secondId), active.map { it.id })
        assertTrue(repository.submit(resumed.identity(), Answer.GOT_IT))
        assertEquals(listOf(secondId), repository.preview(imported.id).map { it.cardId })
        assertEquals(
            secondId,
            repository
                .start(imported.id)!!
                .slots
                .single()
                .content.id,
        )
    }

    private fun document(version: Int, id: String, term: String): String =
        """
        {
          "schemaVersion": 1, "version": $version, "deckId": "decksy.everyday-english.en-ru",
          "name": "Everyday English", "sourceLanguage": "en-US", "targetLanguage": "ru-RU",
          "cards": [{"id": "$id", "term": "$term", "translation": "слово",
            "example": "The $term leaves before noon today.", "highlight": "$term",
            "partOfSpeech": "noun", "level": "A2"}]
        }
        """.trimIndent()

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
            object : dev.egermeister.decksy.domain.repository.SettingsRepository by delegate {
                override val settings =
                    flow {
                        pause?.let {
                            it.complete(Unit)
                            awaitCancellation()
                        }
                        emit(StudySettings(dailyGoal = goal))
                    }
            }
        return RoomTrainingRepository(database, settings, clock, { zone }, Random(42), writeGuard)
    }

    @Test fun firstAnswerWaitsForAnAcceptedGoalEdit() = runBlocking {
        seed(1)
        val session = requireNotNull(repository.start(DECK))
        val ticket = writeGuard.acceptWrite()
        val answer = async { repository.submit(session.identity(), Answer.GOT_IT) }
        yield()
        assertFalse(answer.isCompleted)
        goal = 50
        writeGuard.finishWrite(ticket)
        assertTrue(answer.await())
        assertEquals(50, repository.observeProgress(DECK).first().days.single().goal)
    }

    @Test fun snapshotAndFocusedQueriesReflectOneCommittedAnswer() = runBlocking {
        seed(1)
        val session = requireNotNull(repository.start(DECK))
        assertTrue(repository.hasEligibleCards(DECK))
        repository.submit(session.identity(), Answer.KNOWN)
        val snapshot = repository.observeSnapshot(session.id).first()
        assertTrue(requireNotNull(snapshot.session).completed)
        assertEquals(1, snapshot.progress.seen)
        assertEquals(1, snapshot.progress.days.single().count)
        assertFalse(repository.hasEligibleCards(DECK))
        assertEquals(1, repository.observeDay(LocalDate.of(2026, 1, 1)).first()?.count)
    }

    private fun TrainingSession.identity(index: Int = nextSlot): SlotIdentity {
        val slot = slots[index]
        return SlotIdentity(id, index, slot.card.cardId, slot.attempt)
    }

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
