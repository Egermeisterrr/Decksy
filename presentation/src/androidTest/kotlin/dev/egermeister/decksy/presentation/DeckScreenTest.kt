package dev.egermeister.decksy.presentation

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.deck.DeckOverview
import dev.egermeister.decksy.domain.model.deck.ExcludedCard
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.decks.DeckDetailScreen
import dev.egermeister.decksy.presentation.feature.decks.DeckDetails
import dev.egermeister.decksy.presentation.feature.decks.DeckListScreen
import dev.egermeister.decksy.presentation.feature.decks.DecksIntent
import dev.egermeister.decksy.presentation.feature.decks.DecksState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeckScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun choosingADeckAndOpeningDetailsHaveSeparateActions() {
        val dark = mutableStateOf(false)
        val intents = mutableListOf<DecksIntent>()
        val opened = mutableListOf<String>()
        val overview = DecksState(
            decks = listOf(DeckOverview(builtIn, 350, 1000, true), DeckOverview(personal, 0, 2, false)),
            loading = false,
        )
        compose.setContent {
            DecksyTheme(dark.value) { DeckListScreen(overview, {}, opened::add, intents::add) }
        }
        screenshot("decks-light")
        compose.runOnIdle { dark.value = true }
        screenshot("decks-dark")
        compose.onNodeWithContentDescription("Details for Travel").performClick()
        compose.onNodeWithText("Travel").performClick()
        assertEquals(listOf(personal.id), opened)
        assertEquals(listOf(DecksIntent.Select(personal.id)), intents)
    }

    @Test
    fun searchDistinguishesNoMatchesFromNoExclusionsAndRestoresOneDirection() {
        val dark = mutableStateOf(false)
        val forward = ExcludedCard(ticket, Direction.EN_TO_RU)
        val reverse = ExcludedCard(ticket, Direction.RU_TO_EN)
        val entries = mutableStateOf(listOf(forward, reverse))
        compose.setContent {
            val state = DecksState(details = DeckDetails(builtIn, listOf(ticket), entries.value), loading = false)
            DecksyTheme(dark.value) {
                DeckDetailScreen(state, {}) { intent ->
                    if (intent is DecksIntent.Restore) entries.value = entries.value - intent.entry
                }
            }
        }
        compose.onNodeWithContentDescription("Edit ticket").assertDoesNotExist()
        compose.onNodeWithContentDescription("Deck options").assertDoesNotExist()
        compose.onNodeWithText("Excluded (2)").performClick()
        screenshot("excluded-light")
        compose.runOnIdle { dark.value = true }
        screenshot("excluded-dark")
        compose.onNodeWithText("Search words").performTextReplacement("no match")
        compose.onNodeWithText("No matching words.").assertIsDisplayed()
        compose.onNodeWithText("Search words").performTextReplacement("TICKET")
        compose.onNodeWithText("EN → RU").assertExists()
        compose.onNodeWithText("RU → EN").assertExists()
        compose.onNodeWithText("Search words").performTextReplacement("БИЛЕТ")
        compose.onAllNodes(hasText("Restore"))[0].performClick()
        compose.onNodeWithText("EN → RU").assertDoesNotExist()
        compose.onNodeWithText("RU → EN").assertExists()
        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("No excluded cards.").assertIsDisplayed()
    }

    @Test
    fun personalDetailsShowCardAndDeckEditingActions() {
        val dark = mutableStateOf(false)
        compose.setContent {
            val state = DecksState(details = DeckDetails(personal, listOf(ticket), emptyList()), loading = false)
            DecksyTheme(dark.value) { DeckDetailScreen(state, {}, {}) }
        }
        compose.onNodeWithContentDescription("Edit ticket").assertIsDisplayed()
        compose.onNodeWithText("Add card").assertIsDisplayed()
        screenshot("personal-light")
        compose.runOnIdle { dark.value = true }
        screenshot("personal-dark")
        compose.onNodeWithContentDescription("Deck options").performClick()
        compose.onNodeWithText("Rename deck").assertIsDisplayed()
        compose.onNodeWithText("Delete deck").assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        context.cacheDir.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        val builtIn = Deck(BUNDLED_DECK_ID, 1, "Everyday English", "en", "ru")
        val personal = Deck("travel", 1, "Travel", "en", "ru", personal = true)
        val ticket = DeckCard("ticket", "ticket", "билет", "", "", "", "")
    }
}
