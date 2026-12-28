package dev.egermeister.decksy.presentation

import androidx.lifecycle.ViewModelStore
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.StudyDay
import dev.egermeister.decksy.domain.model.training.StudyProgress
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.time.CurrentZone
import dev.egermeister.decksy.presentation.feature.home.HomeIntent
import dev.egermeister.decksy.presentation.feature.home.HomeViewModel
import dev.egermeister.decksy.presentation.feature.home.homeSnapshot
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class HomeTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val today = LocalDate.of(2030, 1, 5)
    private val clock = MutableClock(today.atStartOfDay(ZoneId.of("UTC")).toInstant())
    private var zone = ZoneId.of("UTC")
    private val training = FakeTraining()
    private val settings = FakeSettings()

    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun cleanup() {
        store.clear()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun boardCountsSaturateOnlyTheRingAndCountTodayOnce() {
        val history = (1L..5L).map { StudyDay(today.minusDays(it), 20, 20) }
        listOf(10, 13, 20, 30).forEach { count ->
            val state =
                homeSnapshot(
                    StudyProgress(350, 1000, history + StudyDay(today, 20, count)),
                    50,
                    today,
                    emptyList(),
                )
            assertEquals(count, state.count)
            assertEquals(20, state.goal)
            assertEquals(if (count < 20) 5 else 6, state.streak)
            assertEquals(count >= 20, state.goalReached)
            assertEquals(minOf(1f, count / 20f), state.dailyFraction)
            assertEquals(35, state.percent)
            assertEquals(
                1,
                state.week
                    .first()
                    .date.dayOfWeek.value,
            )
            assertEquals(count >= 20, state.week.first { it.date == today }.completed)
            assertEquals(7, state.week.size)
        }
        val missed = homeSnapshot(StudyProgress(0, 1000, history.drop(1)), 20, today, emptyList())
        assertEquals(0, missed.streak)
        val nearly = homeSnapshot(StudyProgress(999, 1000, emptyList()), 20, today, emptyList())
        assertEquals(99, nearly.percent)
    }

    @Test fun midnightZoneChangeAndReturnRefreshWithoutDatabaseEmission() = runTest(dispatcher) {
        clock.now = Instant.parse("2030-01-05T23:59:59Z")
        training.progress.value = StudyProgress(10, 1000, listOf(StudyDay(today, 10, 13)))
        val model = model()
        runCurrent()
        assertTrue(model.state.value.goalReached)
        clock.now = clock.now.plusSeconds(2)
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(0, model.state.value.count)
        assertEquals(20, model.state.value.goal)
        assertEquals(1, model.state.value.streak)
        assertFalse(model.state.value.goalReached)
        zone = ZoneId.of("America/Los_Angeles")
        model.onIntent(HomeIntent.Refresh)
        runCurrent()
        assertEquals(13, model.state.value.count)
        zone = ZoneId.of("UTC")
        advanceTimeBy(60_001)
        runCurrent()
        assertEquals(0, model.state.value.count)
        store.clear()
        runCurrent()
    }

    @Test fun goalFreezesAfterFirstCreditAndChangesApplyBeforeCredit() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        settings.settings.value = StudySettings(dailyGoal = 50)
        runCurrent()
        assertEquals(50, model.state.value.goal)
        training.progress.value = StudyProgress(1, 1000, listOf(StudyDay(today, 50, 1)))
        settings.settings.value = StudySettings(dailyGoal = 10)
        runCurrent()
        assertEquals(50, model.state.value.goal)
        store.clear()
        runCurrent()
    }

    @Test fun allSeenStillPlayableAndExcludedDeckHasNoPlan() = runTest(dispatcher) {
        training.plan = (0..9).map { PlannedCard("$it", false) }
        training.progress.value = StudyProgress(1000, 1000, emptyList())
        val model = model()
        runCurrent()
        assertEquals(100, model.state.value.percent)
        assertEquals(10, model.state.value.reviews)
        assertEquals(0, model.state.value.newCards)
        training.plan = emptyList()
        model.onIntent(HomeIntent.Refresh)
        runCurrent()
        assertTrue(
            model.state.value.plan
                .isEmpty(),
        )
        model.onIntent(HomeIntent.Start)
        runCurrent()
        assertEquals(0, training.starts)
        store.clear()
        runCurrent()
    }

    @Test fun persistedPlanResumesWithOriginalCountAndDuplicateStartsAreIgnored() = runTest(dispatcher) {
        val expected = training.plan.toList()
        val model = model()
        runCurrent()
        assertEquals(expected, model.state.value.plan)
        assertEquals(3, model.state.value.newCards)
        assertEquals(7, model.state.value.reviews)
        training.gate = CompletableDeferred()
        val effects = mutableListOf<String>()
        val collector = backgroundScope.launch { model.effects.collect { effects.add(it.sessionId) } }
        model.onIntent(HomeIntent.Start)
        model.onIntent(HomeIntent.Start)
        runCurrent()
        assertEquals(1, training.starts)
        training.gate!!.complete(Unit)
        runCurrent()
        assertEquals(listOf("persisted-session"), effects)
        model.onIntent(HomeIntent.Pause)
        model.onIntent(HomeIntent.Refresh)
        training.progress.value = training.progress.value.copy(activeSessionId = "persisted-session")
        runCurrent()
        model.onIntent(HomeIntent.Select(PracticeMode.RU_TO_EN))
        assertEquals("persisted-session", model.state.value.activeSessionId)
        assertEquals(PracticeMode.RU_TO_EN, model.state.value.pendingMode)
        store.clear()
        val recreated = model()
        runCurrent()
        assertEquals(10, recreated.state.value.plan.size)
        assertEquals(expected, recreated.state.value.plan)
        collector.cancel()
        store.clear()
        runCurrent()
    }

    @Test fun errorsAreRetryableAndCancellationIsNotAUserError() = runTest(dispatcher) {
        training.failure = IOException("Unavailable")
        val model = model()
        runCurrent()
        assertTrue(model.state.value.failed)
        training.failure = null
        model.onIntent(HomeIntent.Refresh)
        runCurrent()
        assertFalse(model.state.value.failed)
        training.failure = IOException("Write failed")
        model.onIntent(HomeIntent.Start)
        runCurrent()
        assertTrue(model.state.value.startFailed)
        assertEquals(10, model.state.value.plan.size)
        training.failure = CancellationException("Cancelled")
        model.onIntent(HomeIntent.Start)
        runCurrent()
        assertFalse(model.state.value.startFailed)
        assertFalse(model.state.value.starting)
        training.failure = null
        model.onIntent(HomeIntent.Start)
        runCurrent()
        assertEquals("persisted-session", model.effects.first().sessionId)
        store.clear()
        runCurrent()
    }

    @Test fun switchRequiresConfirmationOnlyForAnUnfinishedPlan() = runTest(dispatcher) {
        training.progress.value = training.progress.value.copy(activeSessionId = "active")
        val model = model()
        runCurrent()
        model.onIntent(HomeIntent.Select(PracticeMode.MIXED))
        assertEquals(PracticeMode.MIXED, model.state.value.pendingMode)
        model.onIntent(HomeIntent.CancelSwitch)
        runCurrent()
        assertEquals(PracticeMode.EN_TO_RU, model.state.value.mode)
        assertEquals("active", model.state.value.activeSessionId)
        model.onIntent(HomeIntent.Select(PracticeMode.MIXED))
        model.onIntent(HomeIntent.ConfirmSwitch)
        runCurrent()
        assertEquals(PracticeMode.MIXED, model.state.value.mode)
        assertEquals(1, model.state.value.newCards)
        model.onIntent(HomeIntent.Select(PracticeMode.RU_TO_EN))
        runCurrent()
        assertEquals(PracticeMode.RU_TO_EN, model.state.value.mode)
        store.clear()
    }

    @Test fun switchingKeepsHomeVisibleUntilTheNewPreviewArrivesAfterResume() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val initial = model.state.value
        val preview = CompletableDeferred<Unit>()
        training.previewGate = preview

        model.onIntent(HomeIntent.Select(PracticeMode.MIXED))
        runCurrent()
        assertEquals(initial.copy(switchingMode = true), model.state.value)

        model.onIntent(HomeIntent.Pause)
        model.onIntent(HomeIntent.Refresh)
        model.onIntent(HomeIntent.Start)
        model.onIntent(HomeIntent.Select(PracticeMode.RU_TO_EN))
        runCurrent()
        assertEquals(0, training.starts)
        assertEquals(initial.copy(switchingMode = true, refreshing = true), model.state.value)

        preview.complete(Unit)
        runCurrent()
        assertFalse(model.state.value.busy)
        assertEquals(PracticeMode.MIXED, model.state.value.mode)
        assertEquals(listOf(PlannedCard("fresh", true)), model.state.value.plan)
        store.clear()
        runCurrent()
    }

    @Test fun changingDeckWhileHomeIsPausedBlocksActionsUntilTheNewPreviewArrives() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val previous = model.state.value
        model.onIntent(HomeIntent.Pause)
        val travel = Deck("travel", 1, "Travel", "en", "ru", personal = true)
        val preview = CompletableDeferred<Unit>()
        training.selected.value = travel
        training.previewGate = preview
        training.plan = listOf(PlannedCard("ticket", true))

        model.onIntent(HomeIntent.Refresh)
        model.onIntent(HomeIntent.Start)
        model.onIntent(HomeIntent.Select(PracticeMode.RU_TO_EN))
        runCurrent()
        assertEquals(previous.copy(refreshing = true), model.state.value)
        assertEquals(0, training.starts)

        preview.complete(Unit)
        runCurrent()
        assertEquals(travel, model.state.value.deck)
        assertEquals(listOf(PlannedCard("ticket", true)), model.state.value.plan)
        assertFalse(model.state.value.busy)
        model.onIntent(HomeIntent.Start)
        runCurrent()
        assertEquals(travel.id, training.lastStartedDeck)
        store.clear()
        runCurrent()
    }

    private fun model(): HomeViewModel = HomeViewModel(training, settings, clock, CurrentZone { zone }).also {
        store.put("home", it)
        it.onIntent(HomeIntent.Refresh)
    }

    private class MutableClock(
        var now: Instant,
    ) : Clock() {
        override fun instant() = now

        override fun getZone(): ZoneId = ZoneId.of("UTC")

        override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
    }

    private class FakeTraining : TrainingRepository {
        val progress = MutableStateFlow(StudyProgress(0, 1000, emptyList()))
        var plan = (0..9).map { PlannedCard("$it", it < 3) }
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var previewGate: CompletableDeferred<Unit>? = null
        var starts = 0
        var lastStartedDeck: String? = null
        val selected = MutableStateFlow<Deck?>(null)

        override fun observeSelectedDeck() = selected

        override fun observeProgress(deckId: String) = progress

        override suspend fun revealHint(slot: SlotIdentity): Boolean = error("Unused")

        override suspend fun switchMode(deckId: String, mode: PracticeMode, confirmedSessionId: String?): Boolean {
            check(progress.value.activeSessionId == confirmedSessionId)
            plan = listOf(PlannedCard("fresh", true))
            progress.value = progress.value.copy(mode = mode, activeSessionId = null)
            return true
        }

        override suspend fun preview(deckId: String): List<PlannedCard> {
            previewGate?.await()
            failure?.let { throw it }
            return plan
        }

        override suspend fun start(deckId: String): TrainingSession {
            starts++
            lastStartedDeck = deckId
            gate?.await()
            failure?.let { throw it }
            return TrainingSession("persisted-session", deckId, emptyList(), 3)
        }

        override fun observeSession(sessionId: String) = flowOf<TrainingSession?>(null)

        override suspend fun submit(slot: SlotIdentity, answer: Answer) = false

        override suspend fun undoExclusion(slot: SlotIdentity) = false

        override suspend fun dismissUndo(slot: SlotIdentity) = false
    }

    private class FakeSettings : SettingsRepository {
        override val settings = MutableStateFlow(StudySettings())

        override suspend fun setDailyGoal(goal: Int) = Unit

        override suspend fun setReminderEnabled(enabled: Boolean) = Unit

        override suspend fun setReminderTime(time: LocalTime) = Unit

        override suspend fun setAutoPronunciation(enabled: Boolean) = Unit

        override suspend fun setTheme(theme: AppTheme) = Unit

        override suspend fun completeOnboarding(dailyGoal: Int, reminderEnabled: Boolean, reminderTime: LocalTime) =
            Unit
    }
}
