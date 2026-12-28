package dev.egermeister.decksy.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.deck.ExcludedCard
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.repository.DeckManagementRepository
import dev.egermeister.decksy.domain.repository.DeckRepository
import dev.egermeister.decksy.presentation.feature.decks.DeckDialog
import dev.egermeister.decksy.presentation.feature.decks.DecksIntent
import dev.egermeister.decksy.presentation.feature.decks.DecksViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DeckRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val repositories = TestDecks()
    private val openEditor = DecksIntent.Load("travel", addCard = true)

    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun cleanup() {
        store.clear()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun addShortcutSurvivesReadRetryAndOpensOnceAfterNavigationRestore() = runTest(dispatcher) {
        repositories.unavailable = true
        val saved = SavedStateHandle()
        val model = model(saved)
        model.onIntent(openEditor)
        runCurrent()
        assertTrue(model.state.value.readFailed)
        assertNull(model.state.value.dialog)

        repositories.unavailable = false
        model.onIntent(DecksIntent.Retry)
        runCurrent()
        assertEquals(DeckDialog.EditCard(), model.state.value.dialog)
        model.onIntent(DecksIntent.Dismiss)
        assertNull(model.state.value.dialog)

        val restored = model(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
        restored.onIntent(openEditor)
        runCurrent()
        assertNull(restored.state.value.dialog)
    }

    private fun model(saved: SavedStateHandle) = DecksViewModel(repositories, repositories, saved).also {
        store.put("decks", it)
    }

    private class TestDecks : DeckRepository, DeckManagementRepository {
        private val travel = Deck("travel", 1, "Travel", "en", "ru", personal = true)
        var unavailable = false

        override fun observeDeck(deckId: String) = flow {
            if (unavailable) throw IOException("Decks unavailable")
            emit(travel)
        }

        override fun observeCards(deckId: String) = flowOf(emptyList<DeckCard>())

        override fun observeExcluded(deckId: String) = flowOf(emptyList<ExcludedCard>())

        override fun observeDecks() = error("Unused")

        override suspend fun importBundledDeck() = error("Unused")

        override suspend fun select(deckId: String) = error("Unused")

        override suspend fun restore(deckId: String, cardId: String, direction: Direction) = error("Unused")

        override suspend fun create(name: String) = error("Unused")

        override suspend fun rename(deckId: String, name: String) = error("Unused")

        override suspend fun delete(deckId: String) = error("Unused")

        override suspend fun changeCard(deckId: String, change: CardChange, confirmedSessionId: String?) =
            error("Unused")
    }
}
