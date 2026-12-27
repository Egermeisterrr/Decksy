package dev.egermeister.decksy

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToLog
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.domain.repository.TrainingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchScreenTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val preferences get() =
        EntryPointAccessors
            .fromApplication(
                InstrumentationRegistry.getInstrumentation().targetContext,
                SettingsTestAccess::class.java,
            ).preferences()

    @Before fun freshPreferences() = runBlocking {
        preferences.edit { it.clear() }
        Unit
    }

    @After fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    @Test fun completedOnboardingLaunchesHome() = runBlocking {
        preferences.edit { it[booleanPreferencesKey("onboarding_completed")] = true }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        awaitText("Everyday English")
        compose.onNodeWithText("Start learning").assertDoesNotExist()
        scenario.recreate()
        awaitText("Today")
    }

    @Test fun homeColdStartAndTrainingReturnInBothThemes() = runBlocking {
        val access =
            EntryPointAccessors.fromApplication(
                InstrumentationRegistry.getInstrumentation().targetContext,
                SettingsTestAccess::class.java,
            )
        listOf("LIGHT", "DARK").forEach { theme ->
            preferences.edit {
                it[booleanPreferencesKey("onboarding_completed")] = true
                it[stringPreferencesKey("theme")] = theme
            }
            scenario = ActivityScenario.launch(MainActivity::class.java)
            awaitText("Start 10 cards")
            val training = access.training()
            val session = training.start("decksy.everyday-english.en-ru")!!
            val answers = minOf(3, session.slots.size - session.nextSlot - 1)
            repeat(answers) { offset ->
                val index = session.nextSlot + offset
                val slot = session.slots[index]
                assertTrue(
                    training.submit(
                        SlotIdentity(session.id, index, slot.card.cardId, slot.attempt),
                        Answer.GOT_IT,
                    ),
                )
            }
            scenario.recreate()
            awaitText("Start 10 cards")
            compose.onNodeWithText("Start 10 cards").performScrollTo().performClick()
            awaitText("Tap to flip")
            val resumed = training.observeSession(session.id).first()!!
            assertEquals(session.nextSlot + answers, resumed.nextSlot)
            assertEquals(session.slots.map { it.card }, resumed.slots.map { it.card })
            assertEquals(session.id, training.start("decksy.everyday-english.en-ru")!!.id)
            compose.onNodeWithContentDescription("Close training").performClick()
            awaitText("Start 10 cards")
            scenario.recreate()
            awaitText("Start 10 cards")
            scenario.close()
        }
    }

    @Test fun switchingPracticeRequiresConsentAndSurvivesRecreation() = runBlocking {
        preferences.edit { it[booleanPreferencesKey("onboarding_completed")] = true }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        awaitText("Start 10 cards")
        val training = EntryPointAccessors.fromApplication(
            InstrumentationRegistry.getInstrumentation().targetContext,
            SettingsTestAccess::class.java,
        ).training()
        compose.onNodeWithText("Start 10 cards").performScrollTo().performClick()
        awaitText("Tap to flip")
        val original = checkNotNull(training.start(BUNDLED_DECK_ID))
        compose.onNodeWithContentDescription("Close training").performClick()
        awaitText("RU → EN")
        compose.onNodeWithText("RU → EN").performScrollTo().performClick()
        awaitText("Switch practice mode?")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("EN → RU").assertIsSelected()
        assertEquals(original, training.start(BUNDLED_DECK_ID))
        compose.onNodeWithText("RU → EN").performScrollTo().performClick()
        awaitText("Switch")
        compose.onNodeWithText("Switch").performClick()
        compose.waitUntil(5_000) {
            runBlocking { training.observeProgress(BUNDLED_DECK_ID).first().mode == PracticeMode.RU_TO_EN }
        }
        scenario.recreate()
        awaitText("Start 10 cards")
        compose.onNodeWithText("RU → EN").assertIsSelected()
        compose.onNodeWithText("Start 10 cards").performScrollTo().performClick()
        awaitText("Hint")
        compose.onNodeWithContentDescription("Pronounce English term").assertDoesNotExist()
        val reverse = checkNotNull(training.start(BUNDLED_DECK_ID))
        assertTrue(reverse.id != original.id)
        compose.onNodeWithText("Hint").performScrollTo().performClick()
        awaitText("_", substring = true)
        compose.onNodeWithContentDescription("Close training").performScrollTo().performClick()
        awaitText("Start 10 cards")
        compose.onNodeWithText("Start 10 cards").performScrollTo().performClick()
        awaitText("_", substring = true)
        compose.onNodeWithText("Hint").assertDoesNotExist()
        compose.onNodeWithContentDescription("Pronounce English term").assertDoesNotExist()
        assertTrue(training.switchMode(BUNDLED_DECK_ID, PracticeMode.EN_TO_RU, reverse.id))
    }

    @Test fun finalExclusionUndoResultsContinuationAndRecreation() = runBlocking {
        preferences.edit { it[booleanPreferencesKey("onboarding_completed")] = true }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        awaitText("Start 10 cards")
        val access =
            EntryPointAccessors.fromApplication(
                InstrumentationRegistry.getInstrumentation().targetContext,
                SettingsTestAccess::class.java,
            )
        val training = access.training()
        val session = freshReviewSession(training)
        for (index in 0 until session.slots.lastIndex) {
            val slot = session.slots[index]
            assertTrue(
                training.submit(
                    SlotIdentity(session.id, index, slot.card.cardId, slot.attempt),
                    when (session.slots.lastIndex - index) {
                        1 -> Answer.HARD
                        2, 3 -> Answer.AGAIN
                        else -> Answer.GOT_IT
                    },
                ),
            )
        }
        compose.onNodeWithText("Start 10 cards").performScrollTo().performClick()
        awaitText("Tap to flip")
        scenario.recreate()
        awaitText("Tap to flip")
        compose.onNodeWithText("I already know this word").performScrollTo().performClick()
        awaitText("This session")
        compose.onNodeWithText("Hard").performScrollTo().performClick()
        awaitText("Back to results")
        compose.onNodeWithText("Undo").performClick()
        awaitText("Tap to flip")
        val restored = training.observeSession(session.id).first()!!
        assertEquals(session.slots.lastIndex, restored.nextSlot)
        assertEquals(null, restored.slots.last().answer)
        rateRestoredCard(restored)
        awaitText("This session")
        scenario.recreate()
        awaitText("This session")
        val completed = training.observeSnapshot(session.id).first()
        verifyReview(checkNotNull(completed.session))
        assertEquals(completed, training.observeSnapshot(session.id).first())
        compose.onNodeWithText("10 more cards").performScrollTo().performClick()
        awaitText("Tap to flip")
        val next = training.start("decksy.everyday-english.en-ru")!!
        assertTrue(next.id != session.id)
        compose.onNodeWithContentDescription("Close training").performClick()
        awaitText("Start 10 cards")
        assertTrue(training.observeSession(session.id).first()!!.completed)
    }

    private suspend fun freshReviewSession(training: TrainingRepository): TrainingSession {
        // Home tests can leave a partially answered plan in Room, even after preferences are reset.
        val plan = checkNotNull(training.start(BUNDLED_DECK_ID))
        if (plan.nextSlot == 0) return plan
        for (index in plan.nextSlot until plan.slots.size) {
            val slot = plan.slots[index]
            val identity = SlotIdentity(plan.id, index, slot.card.cardId, slot.attempt)
            assertTrue(training.submit(identity, Answer.GOT_IT))
        }
        val fresh = checkNotNull(training.start(BUNDLED_DECK_ID))
        assertTrue(fresh.id != plan.id)
        assertEquals(0, fresh.nextSlot)
        return fresh
    }

    private fun rateRestoredCard(restored: TrainingSession) {
        val restoredTerm =
            restored.slots
                .last()
                .content.term
        compose
            .onNodeWithText(
                restoredTerm,
                useUnmergedTree = true,
            ).performScrollTo()
            .performClick()
        awaitText("Got it")
        compose.onNodeWithText("Got it").performScrollTo().performClick()
    }

    private fun verifyReview(session: TrainingSession) {
        val again = session.slots.filter { it.answer == Answer.AGAIN }
        val hard = session.slots.single { it.answer == Answer.HARD }
        repeat(2) {
            compose.onNodeWithText("Again").performScrollTo().performClick()
            awaitText(again.first().content.term)
            compose.onNodeWithText("1 / 2").assertExists()
            compose.onNodeWithText("Next").performScrollTo().performClick()
            awaitText(again.last().content.term)
            scenario.recreate()
            awaitText("2 / 2")
            compose.onNodeWithText(again.last().content.translation).assertExists()
            compose.onNodeWithText(again.last().content.example).assertExists()
            compose.onNodeWithText(hard.content.term).assertDoesNotExist()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            awaitText("This session")
            compose.onNodeWithText("Hard").performScrollTo().performClick()
            awaitText(hard.content.term)
            compose.onNodeWithText("1 / 1").assertExists()
            compose.onNodeWithText("Back to results").performScrollTo().performClick()
            awaitText("Done")
        }
    }

    @Test
    fun onboardingSettingsPersistAcrossRecreationAndBackReturnsHome() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        awaitText("Start learning")
        compose.onNodeWithText("20").assertIsSelected()
        compose.onNodeWithText("Reminder time").assertIsNotEnabled()
        compose.onNodeWithText("Start learning").performScrollTo().performClick()
        awaitText("Everyday English")
        compose.onNodeWithText("Everyday English").assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").performClick()
        awaitText("Daily goal")
        compose.onNodeWithText("Reminder time").assertIsNotEnabled()
        compose.onNodeWithText("19:00").assertIsNotEnabled()
        listOf(10, 20, 30, 50, 100).forEach { goal ->
            compose.onNodeWithText("Daily goal").performScrollTo().performClick()
            compose.onNodeWithText(goal.toString()).performClick()
            awaitText("$goal cards")
        }
        compose.onNodeWithText("Appearance").performScrollTo().assertIsDisplayed()
        listOf("Dark", "Light", "System").forEach { theme ->
            compose.onNodeWithText(theme).performScrollTo().performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasText(theme) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
        }
        compose.onNodeWithText("About").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Offline English flashcards").performScrollTo().assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        compose.onNodeWithText("Version $version").performScrollTo().assertIsDisplayed()
        scenario.recreate()
        awaitText("100 cards")
        compose.onNodeWithText("100 cards").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performScrollTo().performClick()
        compose.onNodeWithText("Today").assertIsDisplayed()
        scenario.recreate()
        awaitText("Today")
        compose.onNodeWithText("Today").assertIsDisplayed()
    }

    private fun awaitText(text: String, substring: Boolean = false) {
        try {
            compose.waitUntil(10_000) {
                compose
                    .onAllNodesWithText(
                        text,
                        substring = substring,
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
            }
        } catch (error: ComposeTimeoutException) {
            compose.onRoot(useUnmergedTree = true).printToLog("DecksyTest")
            throw error
        }
    }
}
