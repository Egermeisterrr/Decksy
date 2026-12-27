package dev.egermeister.decksy.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.GoalOutcome
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.StudyDay
import dev.egermeister.decksy.domain.model.training.StudyProgress
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.model.training.TrainingSlot
import dev.egermeister.decksy.domain.model.training.TrainingSnapshot
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.usecase.sessionResults
import dev.egermeister.decksy.presentation.feature.training.TrainingIntent
import dev.egermeister.decksy.presentation.feature.training.TrainingState
import dev.egermeister.decksy.presentation.feature.training.TrainingViewModel
import dev.egermeister.decksy.presentation.feature.training.highlightedExample
import dev.egermeister.decksy.presentation.feature.training.letterHint
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TrainingTest {
    @Test fun hintKeepsWordBoundariesAndPunctuation() {
        assertEquals("i _ _ _ _ _ _ _ _", letterHint("introduce"))
        assertEquals("c _ _ _ _ _   a   f _ _", letterHint("charge a fee"))
        assertEquals("w _ _ _-b _ _ _ _", letterHint("well-being"))
        assertEquals("d _ _' _", letterHint("don't"))
    }

    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val repository = TrainingFake()
    private val saved = SavedStateHandle()

    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun cleanup() {
        store.clear()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun duplicateAndStaleRatingsAdvanceOnlyOnePersistedSlot() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = model.state.value.identity!!
        model.onIntent(TrainingIntent.Submit(slot, Answer.GOT_IT))
        runCurrent()
        assertEquals(0, repository.writes)
        model.onIntent(TrainingIntent.Flip(slot))
        repository.gate = CompletableDeferred()
        repeat(5) { model.onIntent(TrainingIntent.Submit(slot, Answer.GOT_IT)) }
        runCurrent()
        assertEquals(1, repository.writes)
        assertTrue(model.state.value.busy)
        repository.gate!!.complete(Unit)
        runCurrent()
        assertEquals(
            1,
            model.state.value.session!!
                .nextSlot,
        )
        assertFalse(model.state.value.back)
        model.onIntent(TrainingIntent.Flip(slot))
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertEquals(1, repository.writes)
    }

    @Test fun finalExclusionRestoresFromResultsAndInvalidatesDelayedActions() = runTest(dispatcher) {
        repository.session.value = session(size = 1)
        val model = model()
        runCurrent()
        val slot = model.state.value.identity!!
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertTrue(
            model.state.value.session!!
                .completed,
        )
        assertEquals(slot, model.state.value.undo)
        val recreated = model()
        runCurrent()
        assertEquals(slot, recreated.state.value.undo)
        recreated.onIntent(TrainingIntent.Undo(slot))
        runCurrent()
        assertFalse(
            recreated.state.value.session!!
                .completed,
        )
        val retry = recreated.state.value.identity!!
        assertNotEquals(slot, retry)
        recreated.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        recreated.onIntent(TrainingIntent.DismissUndo(slot))
        runCurrent()
        assertEquals(1, repository.writes)
        recreated.onIntent(TrainingIntent.Submit(retry, Answer.KNOWN))
        runCurrent()
        assertEquals(retry, recreated.state.value.undo)
        recreated.onIntent(TrainingIntent.Exit)
        runCurrent()
        assertTrue(recreated.state.value.goHome)
        assertEquals(
            null,
            repository.session.value!!
                .slots
                .last()
                .takeIf { it.undoAvailable },
        )
    }

    @Test fun continuationCreatesOneFreshPlanAndRepeatedClicksStayLocked() = runTest(dispatcher) {
        repository.session.value = answeredSession(10)
        val model = model()
        runCurrent()
        repeat(5) { model.onIntent(TrainingIntent.Continue) }
        runCurrent()
        assertEquals(1, repository.starts)
        assertEquals("fresh", model.state.value.nextSessionId)
        model.onIntent(TrainingIntent.Continue)
        runCurrent()
        assertEquals(1, repository.starts)
        val restored =
            model(
                SavedStateHandle(mapOf("next_session" to saved.get<String>("next_session"))),
            )
        runCurrent()
        assertEquals("fresh", restored.state.value.nextSessionId)
        restored.onIntent(TrainingIntent.Continue)
        runCurrent()
        assertEquals(1, repository.starts)
    }

    @Test fun writeFailureRetriesWithoutAdvancingAndCancellationIsNotAnError() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = model.state.value.identity!!
        repository.failure = IOException("write failed")
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertTrue(model.state.value.writeFailed)
        assertEquals(slot, model.state.value.identity)
        repository.failure = CancellationException("cancelled")
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertFalse(model.state.value.writeFailed)
        assertFalse(model.state.value.busy)
        repository.failure = null
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertEquals(
            1,
            model.state.value.session!!
                .nextSlot,
        )
    }

    @Test fun savedAutoplayClaimSurvivesRecreationAndFlippingDoesNotReplay() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = model.state.value.identity!!
        assertTrue(model.claimAutoplay(slot))
        model.onIntent(TrainingIntent.Flip(slot))
        assertFalse(model.claimAutoplay(slot))
        val recreated = model(SavedStateHandle(mapOf("spoken" to saved.get<String>("spoken"))))
        runCurrent()
        assertFalse(recreated.state.value.back)
        assertFalse(recreated.claimAutoplay(slot))
        assertEquals(slot, recreated.state.value.identity)
    }

    @Test fun reviewMatchesCompletedSlotsInSessionOrderOnly() {
        val session = answeredSession(10)
        val state = TrainingState(session = session)
        val results = sessionResults(session, StudyProgress(10, 1000, listOf(StudyDay(DATE, 20, 10))))!!
        assertEquals(listOf(0, 3, 6, 9), state.reviewIndices(Answer.AGAIN))
        assertEquals(listOf(1, 4, 7), state.reviewIndices(Answer.HARD))
        listOf(Answer.AGAIN, Answer.HARD).forEach {
            assertEquals(results.answers.getValue(it), state.reviewIndices(it).size)
            assertTrue(state.copy(session = session.copy(nextSlot = 9)).reviewIndices(it).isEmpty())
        }
        assertTrue(state.reviewIndices(Answer.GOT_IT).isEmpty())
        assertTrue(state.reviewIndices(Answer.KNOWN).isEmpty())
    }

    @Test fun resultBoardsCountAllAnswersAndUseFinalAnswerDayAcrossMidnight() {
        listOf(10, 20, 30).forEach { count ->
            val session = answeredSession(10)
            val results = sessionResults(session, StudyProgress(10, 1000, listOf(StudyDay(DATE, 20, count))))!!
            assertEquals(
                when (count) {
                    10 -> GoalOutcome.BELOW
                    20 -> GoalOutcome.REACHED
                    else -> GoalOutcome.EXTRA
                },
                results.outcome,
            )
            assertEquals(count, results.count)
            assertEquals(10, results.answers.values.sum())
            assertEquals(0, results.answers.getValue(Answer.KNOWN))
        }
        val crossed =
            answeredSession(10).let { session ->
                session.copy(
                    slots =
                    session.slots.mapIndexed { index, slot ->
                        if (index <
                            5
                        ) {
                            slot.copy(localDate = DATE.minusDays(1))
                        } else {
                            slot
                        }
                    },
                )
            }
        val results = sessionResults(crossed, StudyProgress(10, 1000, listOf(StudyDay(DATE, 20, 20))))!!
        assertEquals(GoalOutcome.REACHED, results.outcome)
        val example = highlightedExample(CARD)
        assertEquals(CARD.example, example.text)
        val highlight = example.spanStyles.single()
        assertEquals(CARD.highlight, example.text.substring(highlight.start, highlight.end))
    }

    private fun model(handle: SavedStateHandle = saved) = TrainingViewModel(repository, TestSettings(), handle).also {
        store.put("training", it)
        it.onIntent(TrainingIntent.Load("session"))
    }

    @Test fun undoWaitsForPostcommitReadAndRejectsQueuedDismissalOfRestoredAttempt() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = model.state.value.identity!!
        repository.readGate = CompletableDeferred()
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertTrue(model.state.value.busy)
        assertEquals(slot, model.state.value.undo)
        model.onIntent(TrainingIntent.Undo(slot))
        model.onIntent(TrainingIntent.DismissUndo(slot))
        runCurrent()
        assertEquals(0, repository.undos)
        assertEquals(0, repository.dismissals)
        repository.readGate!!.complete(Unit)
        runCurrent()
        assertEquals(1, repository.undos)
        assertEquals(0, repository.dismissals)
        assertEquals(
            slot.index,
            model.state.value.identity!!
                .index,
        )
        assertEquals(
            slot.attempt + 1,
            model.state.value.identity!!
                .attempt,
        )
        assertFalse(model.state.value.busy)
    }

    @Test fun dismissalWaitsBehindFailedRatingAndExpiresUndoWithoutRecreation() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val excluded = model.state.value.identity!!
        model.onIntent(TrainingIntent.Submit(excluded, Answer.KNOWN))
        runCurrent()
        val current = model.state.value.identity!!
        model.onIntent(TrainingIntent.Flip(current))
        repository.gate = CompletableDeferred()
        repository.failure = IOException("write failed")
        model.onIntent(TrainingIntent.Submit(current, Answer.GOT_IT))
        runCurrent()
        model.onIntent(TrainingIntent.DismissUndo(excluded))
        runCurrent()
        assertEquals(0, repository.dismissals)
        repository.gate!!.complete(Unit)
        runCurrent()
        assertEquals(1, repository.dismissals)
        assertEquals(null, model.state.value.undo)
        assertEquals(current, model.state.value.identity)
        assertFalse(model.state.value.busy)
        assertTrue(model.state.value.writeFailed)
        assertTrue(model.state.value.ratingWriteFailed)
        assertFalse(model.state.value.actionWriteFailed)
        repository.failure = null
        model.onIntent(TrainingIntent.Submit(current, Answer.GOT_IT))
        runCurrent()
        assertFalse(model.state.value.writeFailed)
        assertEquals(
            2,
            model.state.value.session!!
                .nextSlot,
        )
    }

    @Test fun queuedUndoAndDismissalCannotReverseALaterAcceptedAnswer() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val excluded = model.state.value.identity!!
        model.onIntent(TrainingIntent.Submit(excluded, Answer.KNOWN))
        runCurrent()
        val current = model.state.value.identity!!
        model.onIntent(TrainingIntent.Flip(current))
        repository.gate = CompletableDeferred()
        model.onIntent(TrainingIntent.Submit(current, Answer.GOT_IT))
        runCurrent()
        model.onIntent(TrainingIntent.Undo(excluded))
        model.onIntent(TrainingIntent.DismissUndo(excluded))
        repository.gate!!.complete(Unit)
        runCurrent()
        assertEquals(0, repository.undos)
        assertEquals(0, repository.dismissals)
        assertEquals(
            2,
            model.state.value.session!!
                .nextSlot,
        )
        assertEquals(
            Answer.KNOWN,
            model.state.value.session!!
                .slots
                .first()
                .answer,
        )
    }

    @Test fun failedUndoAndDismissalReofferTheSameAttemptForRetry() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = model.state.value.identity!!
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        repository.undoFailure = IOException("undo write failed")
        model.onIntent(TrainingIntent.DismissUndo(slot))
        runCurrent()
        assertEquals(slot, model.state.value.undo)
        assertEquals(1L, model.state.value.undoPromptRevision)
        assertTrue(model.state.value.writeFailed)
        model.onIntent(TrainingIntent.Undo(slot))
        runCurrent()
        assertEquals(slot, model.state.value.undo)
        assertEquals(2L, model.state.value.undoPromptRevision)
        repository.undoFailure = null
        model.onIntent(TrainingIntent.DismissUndo(slot))
        runCurrent()
        assertEquals(null, model.state.value.undo)
        assertFalse(model.state.value.writeFailed)
    }

    @Test fun exitWaitsForAcceptedRating() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = requireNotNull(model.state.value.identity)
        model.onIntent(TrainingIntent.Flip(slot))
        repository.gate = CompletableDeferred()
        model.onIntent(TrainingIntent.Submit(slot, Answer.GOT_IT))
        runCurrent()
        model.onIntent(TrainingIntent.Exit)
        runCurrent()
        assertFalse(model.state.value.goHome)
        repository.gate?.complete(Unit)
        runCurrent()
        assertTrue(model.state.value.goHome)
        assertEquals(1, repository.writes)
    }

    @Test fun committedAnswerWithRefreshFailureDoesNotBecomeWriteError() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val slot = requireNotNull(model.state.value.identity)
        repository.failRefreshAfterWrite = true
        model.onIntent(TrainingIntent.Submit(slot, Answer.KNOWN))
        runCurrent()
        assertFalse(model.state.value.ratingWriteFailed)
        assertFalse(model.state.value.actionWriteFailed)
        assertEquals(1, model.state.value.session?.nextSlot)
        assertEquals(1, repository.writes)
    }

    private class TrainingFake : TrainingRepository {
        val session = MutableStateFlow<TrainingSession?>(session())
        val progress = MutableStateFlow(StudyProgress(0, 1000, listOf(StudyDay(DATE, 20, 0))))
        var failRefreshAfterWrite = false
        private var refreshFails = false
        override fun observeSnapshot(sessionId: String) = flow<TrainingSnapshot> {
            if (refreshFails) {
                refreshFails = false
                throw IOException("Read after commit failed")
            }
            emitAll(super.observeSnapshot(sessionId))
        }
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var readGate: CompletableDeferred<Unit>? = null
        var undoFailure: Exception? = null
        var undos = 0
        var dismissals = 0
        var writes = 0
        var starts = 0

        override fun observeSession(sessionId: String) = flow {
            readGate?.await()
            emitAll(session)
        }

        override fun observeProgress(deckId: String) = progress

        override suspend fun revealHint(slot: SlotIdentity): Boolean = error("Unused")

        override suspend fun switchMode(deckId: String, mode: PracticeMode, confirmedSessionId: String?) =
            error("Unused")

        override suspend fun preview(deckId: String) = emptyList<PlannedCard>()

        override suspend fun start(deckId: String): TrainingSession {
            starts++
            return session().copy(id = "fresh")
        }

        override suspend fun submit(slot: SlotIdentity, answer: Answer): Boolean {
            writes++
            gate?.await()
            failure?.let { throw it }
            val current = session.value!!
            if (current.nextSlot != slot.index) return false
            session.value =
                current.copy(
                    nextSlot = slot.index + 1,
                    slots =
                    current.slots.mapIndexed { index, item ->
                        if (index ==
                            slot.index
                        ) {
                            item.copy(
                                answer = answer,
                                answeredAt = Instant.EPOCH,
                                localDate = DATE,
                                undoAvailable =
                                answer == Answer.KNOWN,
                            )
                        } else {
                            item.copy(undoAvailable = false)
                        }
                    },
                )
            progress.value = progress.value.copy(days = listOf(StudyDay(DATE, 20, slot.index + 1)))
            refreshFails = failRefreshAfterWrite
            return true
        }

        override suspend fun undoExclusion(slot: SlotIdentity): Boolean {
            undos++
            undoFailure?.let { throw it }
            val current = session.value!!
            if (current.slots[slot.index].attempt != slot.attempt) return false
            session.value =
                current.copy(
                    nextSlot = slot.index,
                    slots =
                    current.slots.mapIndexed { index, item ->
                        if (index ==
                            slot.index
                        ) {
                            item.copy(
                                answer = null,
                                localDate = null,
                                attempt = item.attempt + 1,
                                undoAvailable = false,
                            )
                        } else {
                            item
                        }
                    },
                )
            return true
        }

        override suspend fun dismissUndo(slot: SlotIdentity): Boolean {
            dismissals++
            undoFailure?.let { throw it }
            val current = session.value!!
            session.value =
                current.copy(
                    slots =
                    current.slots.mapIndexed { index, item ->
                        if (index == slot.index && item.attempt == slot.attempt) {
                            item.copy(undoAvailable = false)
                        } else {
                            item
                        }
                    },
                )
            return true
        }
    }

    private class TestSettings : SettingsRepository {
        override val settings = MutableStateFlow(StudySettings())

        override suspend fun setDailyGoal(goal: Int) = Unit

        override suspend fun setReminderEnabled(enabled: Boolean) = Unit

        override suspend fun setReminderTime(time: LocalTime) = Unit

        override suspend fun setAutoPronunciation(enabled: Boolean) = Unit

        override suspend fun setTheme(theme: AppTheme) = Unit

        override suspend fun completeOnboarding(dailyGoal: Int, reminderEnabled: Boolean, reminderTime: LocalTime) =
            Unit
    }

    private companion object {
        val DATE: LocalDate = LocalDate.of(2030, 1, 5)
        val CARD =
            DeckCard(
                "card",
                "afford",
                "позволить себе",
                "I cannot afford a new car yet.",
                "afford",
                "verb",
                "B1",
            )

        fun session(size: Int = 10) = TrainingSession(
            "session",
            "decksy.everyday-english.en-ru",
            (0 until size).map {
                TrainingSlot(PlannedCard("card-$it", true), CARD.copy(id = "card-$it"), null, null, null, 0)
            },
            0,
        )

        fun answeredSession(size: Int) = session(size).let { session ->
            session.copy(
                nextSlot = size,
                slots =
                session.slots.mapIndexed { index, slot ->
                    slot.copy(answer = Answer.entries[index % 3], answeredAt = Instant.EPOCH, localDate = DATE)
                },
            )
        }
    }
}
