package dev.egermeister.decksy

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.egermeister.decksy.presentation.R as PresentationResources

@RunWith(AndroidJUnit4::class)
class LaunchScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchResolvesBundledDeckFromProductionGraph() {
        val deckName = compose.activity.getString(PresentationResources.string.bundled_deck_name)
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(deckName).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(deckName).assertIsDisplayed()
    }
}
