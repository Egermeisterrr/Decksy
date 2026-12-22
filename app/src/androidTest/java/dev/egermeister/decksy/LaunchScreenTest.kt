package dev.egermeister.decksy

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToLog
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun onboardingSettingsPersistAcrossRecreationAndBackReturnsHome() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Start learning").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("Today").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithText("Start learning").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("20").assertIsSelected()
            compose.onNodeWithText("Reminder time").assertIsNotEnabled()
            compose.onNodeWithText("Start learning").performScrollTo().performClick()
        }
        awaitText("Everyday English")
        compose.onNodeWithText("Everyday English").assertIsDisplayed()
        compose.onNodeWithText("Settings").performClick()
        awaitText("Daily goal ·", substring = true)
        listOf(10, 20, 30, 50, 100).forEach { goal ->
            compose.onNodeWithText("Daily goal ·", substring = true).performScrollTo().performClick()
            compose.onNodeWithText(goal.toString()).performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Daily goal · $goal cards").fetchSemanticsNodes().isNotEmpty()
            }
        }
        listOf("Dark", "Light", "System").forEach { theme ->
            compose.onNodeWithText("Theme ·", substring = true).performScrollTo().performClick()
            compose.onNodeWithText(theme).performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Theme · $theme").fetchSemanticsNodes().isNotEmpty() }
        }
        compose.activityRule.scenario.recreate()
        awaitText("Daily goal · 100 cards")
        compose.onNodeWithText("Daily goal · 100 cards").assertIsDisplayed()
        compose.onNodeWithText("Back").performScrollTo().performClick()
        compose.onNodeWithText("Today").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        awaitText("Today")
        compose.onNodeWithText("Today").assertIsDisplayed()
    }

    private fun awaitText(
        text: String,
        substring: Boolean = false,
    ) {
        try {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: ComposeTimeoutException) {
            compose.onRoot(useUnmergedTree = true).printToLog("DecksyTest")
            throw error
        }
    }
}
