package dev.egermeister.decksy.presentation

import androidx.lifecycle.ViewModelStore
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.StudyDay
import dev.egermeister.decksy.domain.model.training.StudyProgress
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.repository.DeckImportException
import dev.egermeister.decksy.domain.repository.DeckRepository
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import dev.egermeister.decksy.domain.time.CurrentZone
import dev.egermeister.decksy.presentation.feature.settings.SettingsIntent
import dev.egermeister.decksy.presentation.feature.settings.SettingsViewModel
import dev.egermeister.decksy.presentation.navigation.ShellIntent
import dev.egermeister.decksy.presentation.navigation.ShellViewModel
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val values = MutableStateFlow(StudySettings(dailyGoal = 30, onboardingCompleted = true))
    private val progress = MutableStateFlow(StudyProgress(0, 1, emptyList()))
    private var progressFailure: Throwable? = null
    private var writeFails = false
    private var readFails = false
    private var writeGate: CompletableDeferred<Unit>? = null

    @Before fun setMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun cleanup() {
        store.clear()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun midnightAndResumeRefreshWithoutRepositoryEmission() = runTest(dispatcher) {
        val clock = MutableClock(Instant.parse("2030-01-01T23:59:59Z"))
        progress.value = StudyProgress(1, 1, listOf(StudyDay(LocalDate.of(2030, 1, 1), 20, 1)))
        val (settings, training) = repositories()
        val model = SettingsViewModel(settings, training, clock, CurrentZone { ZoneId.of("UTC") })
        store.put("settings", model)
        runCurrent()
        assertTrue(model.state.value.goalFrozen)
        clock.now = clock.now.plusSeconds(2)
        advanceTimeBy(1_001)
        runCurrent()
        assertFalse(model.state.value.goalFrozen)
        clock.now = Instant.parse("2030-01-01T12:00:00Z")
        model.onIntent(SettingsIntent.Refresh)
        runCurrent()
        assertTrue(model.state.value.goalFrozen)
        store.clear()
        runCurrent()
    }

    @Test fun acceptedWritesDrainAfterEntryIsCleared() = runTest(dispatcher) {
        val (settings, training) = repositories()
        val model = SettingsViewModel(settings, training, Clock.systemUTC(), CurrentZone { ZoneId.of("UTC") })
        store.put("settings", model)
        writeGate = CompletableDeferred()
        model.onIntent(SettingsIntent.Goal(50))
        model.onIntent(SettingsIntent.Theme(AppTheme.DARK))
        runCurrent()
        store.clear()
        writeGate!!.complete(Unit)
        runCurrent()
        assertEquals(50, values.value.dailyGoal)
        assertEquals(AppTheme.DARK, values.value.theme)
        store.clear()
        runCurrent()
    }

    @Test fun startupReadFailureIsRetryableAndDoesNotInventOnboardingState() = runTest(dispatcher) {
        val (settings, _) = repositories()
        readFails = true
        val decks =
            object : DeckRepository {
                override suspend fun importBundledDeck() = Deck("test", 1, "Test", "en", "ru")

                override fun observeCards(deckId: String) = flowOf(emptyList<DeckCard>())
            }
        val model = ShellViewModel(settings, decks)
        store.put("shell", model)
        runCurrent()
        assertTrue(model.state.value.settingsReadFailed)
        assertNull(model.state.value.settings)
        readFails = false
        model.onIntent(ShellIntent.RETRY)
        runCurrent()
        assertFalse(model.state.value.settingsReadFailed)
        assertTrue(
            model.state.value.settings!!
                .onboardingCompleted,
        )
    }

    @Test fun failedImportCanRetryWithoutInventingAvailability() = runTest(dispatcher) {
        val (settings, _) = repositories()
        var fail = true
        val decks =
            object : DeckRepository {
                override suspend fun importBundledDeck(): Deck {
                    if (fail) throw DeckImportException(IOException("Bad asset"))
                    return Deck("test", 1, "Test", "en", "ru")
                }

                override fun observeCards(deckId: String) = flowOf(emptyList<DeckCard>())
            }
        val model = ShellViewModel(settings, decks)
        store.put("shell", model)
        assertNull(model.state.value.deckAvailable)
        runCurrent()
        assertEquals(false, model.state.value.deckAvailable)
        fail = false
        model.onIntent(ShellIntent.RETRY)
        runCurrent()
        assertEquals(true, model.state.value.deckAvailable)
    }

    @Test fun databaseReadFailureIsRetryable() = runTest(dispatcher) {
        val (settings, training) = repositories()
        progressFailure = IllegalStateException("Database unavailable")
        val model = SettingsViewModel(settings, training, Clock.systemUTC(), CurrentZone { ZoneId.of("UTC") })
        store.put("settings", model)
        runCurrent()
        assertTrue(model.state.value.readFailed)
        progressFailure = null
        model.onIntent(SettingsIntent.Refresh)
        runCurrent()
        assertFalse(model.state.value.readFailed)
        assertEquals(
            30,
            model.state.value.settings
                ?.dailyGoal,
        )
        store.clear()
        runCurrent()
    }

    @Test fun failedAcceptedWriteRemainsVisibleAfterEntryRemoval() = runTest(dispatcher) {
        val (settings, training) = repositories()
        val guard = SettingsWriteGuard()
        val model = SettingsViewModel(settings, training, Clock.systemUTC(), CurrentZone { ZoneId.of("UTC") }, guard)
        store.put("settings", model)
        writeGate = CompletableDeferred()
        writeFails = true
        model.onIntent(SettingsIntent.Goal(50))
        val barrier = async { guard.awaitAcceptedWrites() }
        runCurrent()
        assertFalse(barrier.isCompleted)
        store.clear()
        writeGate?.complete(Unit)
        runCurrent()
        assertTrue(barrier.isCompleted)
        assertTrue(guard.writeFailed.value)
        assertEquals(30, values.value.dailyGoal)
    }

    private fun repositories(): Pair<SettingsRepository, TrainingRepository> {
        val preferences =
            object : SettingsRepository {
                override val settings =
                    flow {
                        if (readFails) throw IOException("Read failed")
                        emit(values.value)
                    }

                override suspend fun setDailyGoal(goal: Int) {
                    writeGate?.await()
                    if (writeFails) throw IOException("Write failed")
                    values.value = values.value.copy(dailyGoal = goal)
                }

                override suspend fun setReminderEnabled(enabled: Boolean) {
                    values.value = values.value.copy(reminderEnabled = enabled)
                }

                override suspend fun setReminderTime(time: LocalTime) {
                    values.value = values.value.copy(reminderTime = time)
                }

                override suspend fun setAutoPronunciation(enabled: Boolean) {
                    values.value =
                        values.value.copy(autoPronunciation = enabled)
                }

                override suspend fun setTheme(theme: AppTheme) {
                    values.value = values.value.copy(theme = theme)
                }

                override suspend fun completeOnboarding(
                    dailyGoal: Int,
                    reminderEnabled: Boolean,
                    reminderTime: LocalTime,
                ) {
                    values.value =
                        values.value.copy(
                            dailyGoal = dailyGoal,
                            reminderEnabled = reminderEnabled,
                            reminderTime = reminderTime,
                            onboardingCompleted = true,
                        )
                }
            }
        val training =
            object : TrainingRepository {
                override suspend fun start(deckId: String): TrainingSession? = null

                override fun observeSession(sessionId: String) = flowOf<TrainingSession?>(null)

                override suspend fun submit(slot: SlotIdentity, answer: Answer) = false

                override suspend fun undoExclusion(slot: SlotIdentity) = false

                override suspend fun dismissUndo(slot: SlotIdentity) = false

                override fun observeProgress(deckId: String) = flow {
                    progressFailure?.let { throw it }
                    emitAll(progress)
                }

                override suspend fun revealHint(slot: SlotIdentity): Boolean = error("Unused")

                override suspend fun switchMode(deckId: String, mode: PracticeMode, confirmedSessionId: String?) =
                    error("Unused")

                override suspend fun preview(deckId: String): List<PlannedCard> = listOf(PlannedCard("test", true))
            }
        return preferences to training
    }

    private class MutableClock(
        var now: Instant,
    ) : Clock() {
        override fun instant() = now

        override fun getZone(): ZoneId = ZoneId.of("UTC")

        override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
    }
}
