package dev.egermeister.decksy

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeckNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun createsSelectsPracticesAndDeletesAPersonalDeckFromHome() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = EntryPointAccessors.fromApplication(context, SettingsTestAccess::class.java).preferences()
        val decks = EntryPointAccessors.fromApplication(context, SettingsTestAccess::class.java).decks()
        val name = "Travel ${UUID.randomUUID().toString().take(6)}"
        try {
            check(decks.select(BUNDLED_DECK_ID) || decks.observeDecks().first().isEmpty())
            preferences.edit { it[booleanPreferencesKey("onboarding_completed")] = true }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                click("Everyday English", scroll = true)
                click("New deck")
                replace("Deck name", name)
                click("Save")
                click("Add card")
                replace("English term", "boarding pass")
                replace("Russian translation", "посадочный талон")
                click("Save")
                awaitText("boarding pass")
                clickIcon("Back")
                click(name)
                click("Start 1 card", scroll = true)
                awaitText("Tap to flip")
                clickIcon("Close training")
                awaitText("Start 1 card")
                scenario.recreate()
                click(name, scroll = true)
                clickIcon("Details for $name")
                clickIcon("Edit boarding pass")
                replace("English term", "unsaved draft")
                click("Delete")
                awaitText("Delete “boarding pass” from this deck? Daily credit and streak history are kept.")
                click("Cancel")
                awaitText("unsaved draft")
                click("Cancel")
                clickIcon("Edit boarding pass")
                replace("Russian translation", "талон")
                click("Save")
                awaitText("End unfinished session?")
                click("Cancel")
                click("Cancel")
                awaitText("посадочный талон")
                clickIcon("Edit boarding pass")
                replace("Russian translation", "талон")
                click("Save")
                click("End session and continue")
                awaitText("талон")
                clickIcon("Deck options")
                click("Delete deck")
                click("Delete")
                clickIcon("Back")
                awaitText("Everyday English")
            }
        } finally {
            decks.observeDecks().first().firstOrNull { it.deck.name == name }?.let { decks.delete(it.deck.id) }
        }
    }

    private fun click(text: String, scroll: Boolean = false) {
        awaitText(text)
        val node = compose.onNodeWithText(text)
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    private fun clickIcon(description: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithContentDescription(description).performClick()
    }

    private fun replace(label: String, text: String) {
        awaitText(label)
        compose.onNodeWithText(label).performTextReplacement(text)
    }

    private fun awaitText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }
    }
}
