package dev.egermeister.decksy.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import dev.egermeister.decksy.domain.Answer
import dev.egermeister.decksy.domain.AppTheme
import dev.egermeister.decksy.domain.DeckCard
import dev.egermeister.decksy.domain.PlannedCard
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.domain.StudyDay
import dev.egermeister.decksy.domain.StudyProgress
import dev.egermeister.decksy.domain.StudySettings
import dev.egermeister.decksy.domain.TrainingRepository
import dev.egermeister.decksy.domain.TrainingSession
import dev.egermeister.decksy.domain.TrainingSlot
import dev.egermeister.decksy.presentation.feature.training.GoalOutcome
import dev.egermeister.decksy.presentation.feature.training.TrainingIntent
import dev.egermeister.decksy.presentation.feature.training.TrainingViewModel
import dev.egermeister.decksy.presentation.feature.training.highlightedExample
import dev.egermeister.decksy.presentation.feature.training.sessionResults
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TrainingTest {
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

    @Test fun duplicateAndStaleRatingsAdvanceOnlyOnePersistedSlot() =
        runTest(dispatcher) {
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

    @Test fun finalExclusionRestoresFromResultsAndInvalidatesDelayedActions() =
        runTest(dispatcher) {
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

    @Test fun continuationCreatesOneFreshPlanAndRepeatedClicksStayLocked() =
        runTest(dispatcher) {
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

    @Test fun writeFailureRetriesWithoutAdvancingAndCancellationIsNotAnError() =
        runTest(dispatcher) {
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

    @Test fun savedAutoplayClaimSurvivesRecreationAndFlippingDoesNotReplay() =
        runTest(dispatcher) {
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

    private fun model(handle: SavedStateHandle = saved) =
        TrainingViewModel(repository, TestSettings(), handle).also {
            store.put("training", it)
            it.onIntent(TrainingIntent.Load("session"))
        }

    private class TrainingFake : TrainingRepository {
        val session = MutableStateFlow<TrainingSession?>(session())
        val progress = MutableStateFlow(StudyProgress(0, 1000, listOf(StudyDay(DATE, 20, 0))))
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var writes = 0
        var starts = 0

        override fun observeSession(sessionId: String) = session

        override fun observeProgress(deckId: String) = progress

        override suspend fun preview(deckId: String) = emptyList<PlannedCard>()

        override suspend fun start(deckId: String): TrainingSession {
            starts++
            return session().copy(id = "fresh")
        }

        override suspend fun submit(
            slot: SlotIdentity,
            answer: Answer,
        ): Boolean {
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
            return true
        }

        override suspend fun undoExclusion(slot: SlotIdentity): Boolean {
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

        override suspend fun completeOnboarding(
            dailyGoal: Int,
            reminderEnabled: Boolean,
            reminderTime: LocalTime,
        ) = Unit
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

        fun session(size: Int = 10) =
            TrainingSession(
                "session",
                "decksy.everyday-english.en-ru",
                (0 until size).map {
                    TrainingSlot(PlannedCard("card-$it", true), CARD.copy(id = "card-$it"), null, null, null, 0)
                },
                0,
            )

        fun answeredSession(size: Int) =
            session(size).let { session ->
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
