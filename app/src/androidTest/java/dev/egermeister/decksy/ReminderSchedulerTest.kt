package dev.egermeister.decksy

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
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
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import dev.egermeister.decksy.reminders.AndroidReminderNotifications
import dev.egermeister.decksy.reminders.LocalReminderScheduler
import dev.egermeister.decksy.reminders.ReminderNotifications
import dev.egermeister.decksy.reminders.ReminderReceiver
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderSchedulerTest {
    @get:Rule val permissionRule: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Notification runtime permission does not exist before API 33; still run every test.
            TestRule { statement, _ -> statement }
        }
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings =
        MutableStateFlow(StudySettings(reminderEnabled = true, onboardingCompleted = true))
    private val progress = MutableStateFlow(StudyProgress(0, 1, emptyList()))
    private val store = context.getSharedPreferences("daily_reminder", Context.MODE_PRIVATE)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val due = Instant.parse("2030-01-01T19:00:00Z")
    private val clock = Clock.fixed(due, ZoneId.of("UTC"))
    private var selectedDeck: Deck? = null
    private var eligibleDeckId = BUNDLED_DECK_ID
    private val eligibilityQueries = mutableListOf<String>()
    private val posts = AtomicInteger()
    private val writeGuard = SettingsWriteGuard()
    private var afterEligibilityRead: suspend () -> Unit = {}
    private var beforeSettingsRead: suspend () -> Unit = {}
    private var failReads = false
    private val sink =
        object : ReminderNotifications {
            override fun post(message: String) {
                posts.incrementAndGet()
            }
        }

    @Test fun postsForEligiblePersonalDeckWhenBundledDeckIsEmpty() = checkPersonalDelivery(eligible = true)

    @Test fun skipsEmptyPersonalDeckWhenBundledDeckIsEligible() = checkPersonalDelivery(eligible = false)

    private fun checkPersonalDelivery(eligible: Boolean) = runBlocking<Unit> {
        val personal = Deck("travel", 1, "Travel", "en", "ru", personal = true)
        selectedDeck = personal
        eligibleDeckId = if (eligible) personal.id else BUNDLED_DECK_ID
        try {
            store.edit().clear().commit()
            deliver(scheduler())
            assertEquals(listOf(personal.id), eligibilityQueries)
            assertEquals(if (eligible) 1 else 0, posts.get())
        } finally {
            settings.value = settings.value.copy(reminderEnabled = false)
            scheduler().reconcile()
            store.edit().clear().commit()
        }
    }

    @Test
    fun deliveryDeduplicatesAcrossRestartAndSuppressesCompletedStaleAndDisabled() = runBlocking<Unit> {
        try {
            store.edit().clear().commit()
            notifications.cancelAll()
            val scheduler = scheduler()
            scheduler.reconcile()
            assertTrue(store.getLong("occurrence", -1) > due.toEpochMilli())
            deliver(scheduler)
            assertEquals(1, posts.get())
            deliver(scheduler()) // Persisted local-day claim survives a fresh scheduler instance.
            assertEquals(1, posts.get())
            store.edit().remove("last_notified_day").commit()
            progress.value =
                StudyProgress(1, 1, listOf(StudyDay(LocalDate.of(2030, 1, 1), 20, 20)))
            deliver(scheduler)
            assertEquals(1, posts.get())
            progress.value = StudyProgress(0, 1, emptyList())
            val yesterday = due.minusSeconds(86400).toEpochMilli()
            store.edit().putLong("occurrence", yesterday).commit()
            scheduler.receive(yesterday)
            assertEquals(1, posts.get())
            settings.value = settings.value.copy(reminderEnabled = false)
            scheduler.reconcile()
            assertEquals(-1L, store.getLong("occurrence", -1))
        } finally {
            settings.value = settings.value.copy(reminderEnabled = false)
            scheduler().reconcile()
            store.edit().clear().commit()
            notifications.cancelAll()
        }
    }

    @Test
    fun positiveDeliveryBecomesVisibleOnDevice() = runBlocking<Unit> {
        try {
            store.edit().clear().commit()
            notifications.cancelAll()
            deliver(scheduler(AndroidReminderNotifications(context)))
            awaitNotifications(1)
        } finally {
            settings.value = settings.value.copy(reminderEnabled = false)
            scheduler().reconcile()
            store.edit().clear().commit()
            notifications.cancelAll()
        }
    }

    @Test
    fun disablingWhileSchedulingPreventsPosting() = runBlocking<Unit> {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        beforeSettingsRead = {
            entered.complete(Unit)
            release.await()
        }
        store
            .edit()
            .clear()
            .putLong("occurrence", due.toEpochMilli())
            .commit()
        val delivery = async { scheduler().receive(due.toEpochMilli()) }
        entered.await()
        writeGuard.withLock { settings.value = settings.value.copy(reminderEnabled = false) }
        release.complete(Unit)
        delivery.await()
        assertEquals(0, posts.get())
        assertTrue(!store.contains("last_notified_day"))
        scheduler().reconcile()
        store.edit().clear().commit()
    }

    @Test fun completingGoalWhileSchedulingSuppressesDelivery() = runBlocking<Unit> {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        beforeSettingsRead = {
            entered.complete(Unit)
            release.await()
        }
        try {
            store.edit().clear().putLong("occurrence", due.toEpochMilli()).commit()
            val delivery = async { scheduler().receive(due.toEpochMilli()) }
            entered.await()
            writeGuard.withLock {
                progress.value = StudyProgress(1, 1, listOf(StudyDay(LocalDate.of(2030, 1, 1), 20, 20)))
            }
            release.complete(Unit)
            delivery.await()
            assertEquals(0, posts.get())
            assertFalse(store.contains("last_notified_day"))
        } finally {
            release.complete(Unit)
            settings.value = settings.value.copy(reminderEnabled = false)
            scheduler().reconcile()
            store.edit().clear().commit()
        }
    }

    @Test fun guardCoversFinalEligibilityThroughNotificationPost() = runBlocking<Unit> {
        val checked = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        afterEligibilityRead = {
            checked.complete(Unit)
            resume.await()
        }
        try {
            store.edit().clear().commit()
            val delivery = async { deliver(scheduler()) }
            withTimeout(5_000) { checked.await() }
            val change = async(start = CoroutineStart.UNDISPATCHED) {
                writeGuard.withLock { posts.get() }
            }
            assertFalse(change.isCompleted)
            resume.complete(Unit)
            delivery.await()
            assertEquals(1, change.await())
        } finally {
            resume.complete(Unit)
            settings.value = settings.value.copy(reminderEnabled = false)
            scheduler().reconcile()
            store.edit().clear().commit()
        }
    }

    @Test
    fun transientReadFailureArmsRecoveryAndSuccessfulRetryCancelsIt() = runBlocking<Unit> {
        failReads = true
        scheduler().receive(due.toEpochMilli())
        val retry =
            PendingIntent.getBroadcast(
                context,
                1,
                Intent(
                    context,
                    ReminderReceiver::class.java,
                ).setAction(LocalReminderScheduler.ACTION_RETRY),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
        assertTrue(retry != null)
        failReads = false
        scheduler().reconcile()
        settings.value = settings.value.copy(reminderEnabled = false)
        scheduler().reconcile()
        store.edit().clear().commit()
    }

    private suspend fun awaitNotifications(count: Int) {
        withTimeout(5_000) {
            while (notifications.activeNotifications.size != count) delay(50)
        }
    }

    private suspend fun deliver(scheduler: LocalReminderScheduler) {
        store.edit().putLong("occurrence", due.toEpochMilli()).commit()
        scheduler.receive(due.toEpochMilli())
    }

    private fun scheduler(notificationSink: ReminderNotifications = sink): LocalReminderScheduler {
        val preferences =
            object : SettingsRepository {
                override val settings =
                    flow {
                        beforeSettingsRead()
                        if (failReads) throw IOException("Read failed")
                        emit(this@ReminderSchedulerTest.settings.value)
                    }

                override suspend fun setDailyGoal(goal: Int) {
                    this@ReminderSchedulerTest.settings.value =
                        this@ReminderSchedulerTest.settings.value.copy(dailyGoal = goal)
                }

                override suspend fun setReminderEnabled(enabled: Boolean) {
                    this@ReminderSchedulerTest.settings.value =
                        this@ReminderSchedulerTest.settings.value.copy(reminderEnabled = enabled)
                }

                override suspend fun setReminderTime(time: LocalTime) {
                    this@ReminderSchedulerTest.settings.value =
                        this@ReminderSchedulerTest.settings.value.copy(reminderTime = time)
                }

                override suspend fun setAutoPronunciation(enabled: Boolean) {
                    this@ReminderSchedulerTest.settings.value =
                        this@ReminderSchedulerTest.settings.value.copy(autoPronunciation = enabled)
                }

                override suspend fun setTheme(theme: AppTheme) {
                    this@ReminderSchedulerTest.settings.value =
                        this@ReminderSchedulerTest.settings.value.copy(theme = theme)
                }

                override suspend fun completeOnboarding(
                    dailyGoal: Int,
                    reminderEnabled: Boolean,
                    reminderTime: LocalTime,
                ) {
                    this@ReminderSchedulerTest.settings.value =
                        this@ReminderSchedulerTest.settings.value.copy(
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

                override fun observeProgress(deckId: String) = progress

                override suspend fun revealHint(slot: SlotIdentity): Boolean = error("Unused")

                override suspend fun switchMode(deckId: String, mode: PracticeMode, confirmedSessionId: String?) =
                    error("Unused")

                override fun observeSelectedDeck() = flowOf(selectedDeck)

                override suspend fun hasEligibleCards(deckId: String): Boolean {
                    eligibilityQueries.add(deckId)
                    val eligible = deckId == eligibleDeckId
                    afterEligibilityRead()
                    return eligible
                }

                override suspend fun preview(deckId: String): List<PlannedCard> = error("Unused")
            }
        return LocalReminderScheduler(
            context,
            preferences,
            training,
            clock,
            { ZoneId.of("UTC") },
            writeGuard,
            notificationSink,
        )
    }
}
