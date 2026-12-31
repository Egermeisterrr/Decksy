package dev.egermeister.decksy.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardChangeResult
import dev.egermeister.decksy.domain.model.deck.CardText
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

        val restored = model(saved.snapshot())
        restored.onIntent(openEditor)
        runCurrent()
        assertNull(restored.state.value.dialog)
    }

    @Test fun shortcutRestoresAllDraftFieldsAndSuccessfulSaveClearsThem() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val model = model(saved)
        model.onIntent(openEditor)
        runCurrent()
        val editor = DeckDialog.EditCard(text = CardText("seat", "место", "My seat.", "в самолёте"))
        model.onIntent(DecksIntent.ShowDialog(editor))

        val restoredState = saved.snapshot()
        val restored = model(restoredState)
        restored.onIntent(openEditor)
        runCurrent()
        assertEquals(editor, restored.state.value.dialog)
        assertTrue(repositories.changes.isEmpty())
        restored.onIntent(DecksIntent.Confirm)
        runCurrent()
        assertEquals(editor.text, (repositories.changes.single() as CardChange.Create).text)
        val afterSave = model(restoredState.snapshot())
        afterSave.onIntent(openEditor)
        runCurrent()
        assertNull(afterSave.state.value.dialog)
    }

    @Test fun preCommitSnapshotReusesIdentityAndSkipsAnAlreadyCommittedCreate() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val model = model(saved)
        model.onIntent(openEditor)
        runCurrent()
        val editor = DeckDialog.EditCard(text = CardText("ticket", "билет"))
        model.onIntent(DecksIntent.ShowDialog(editor))
        model.onIntent(DecksIntent.Confirm)
        val snapshot = saved.snapshot()
        runCurrent()
        val create = repositories.changes.single() as CardChange.Create

        // A stale read can still show the editor. Retrying must use the original ID.
        val retry = model(snapshot.snapshot())
        retry.onIntent(openEditor)
        runCurrent()
        assertEquals(editor, retry.state.value.dialog)
        retry.onIntent(DecksIntent.Confirm)
        runCurrent()
        assertEquals(listOf(create, create), repositories.changes)

        repositories.cards = listOf(repositories.card, repositories.card.copy(id = create.cardId))
        val restored = model(snapshot)
        restored.onIntent(openEditor)
        runCurrent()
        assertNull(restored.state.value.dialog)
        restored.onIntent(DecksIntent.Confirm)
        runCurrent()
        assertEquals(2, repositories.changes.size)
    }

    @Test fun pendingDeletionAndSessionConfirmationRestoreOnlyTheOriginalEditor() = runTest(dispatcher) {
        val load = DecksIntent.Load("travel")
        val saved = SavedStateHandle()
        val model = model(saved)
        model.onIntent(load)
        runCurrent()
        val card = repositories.card
        val editor = DeckDialog.EditCard(card, CardText("draft", "черновик"))
        model.onIntent(DecksIntent.ShowDialog(editor))
        model.onIntent(DecksIntent.ShowDialog(DeckDialog.DeleteCard(card, editor)))
        val deleting = saved.snapshot()
        model.onIntent(DecksIntent.Confirm)
        runCurrent()
        assertTrue(model.state.value.dialog is DeckDialog.EndSession)

        for (snapshot in listOf(deleting, saved.snapshot())) {
            val restored = model(snapshot)
            restored.onIntent(load)
            runCurrent()
            assertEquals(editor, restored.state.value.dialog)
            restored.onIntent(DecksIntent.Dismiss)
            val dismissed = model(snapshot.snapshot())
            dismissed.onIntent(load)
            runCurrent()
            assertNull(dismissed.state.value.dialog)
        }
        assertEquals(listOf(CardChange.Delete(card.id)), repositories.changes)
    }

    private fun SavedStateHandle.snapshot() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    private fun model(saved: SavedStateHandle) = DecksViewModel(repositories, repositories, saved).also {
        store.put("decks", it)
    }

    private class TestDecks : DeckRepository, DeckManagementRepository {
        private val travel = Deck("travel", 1, "Travel", "en", "ru", personal = true)
        val card = DeckCard("ticket", "ticket", "билет", "", "", "", "")
        var cards = listOf(card)
        val changes = mutableListOf<CardChange>()
        var unavailable = false

        override fun observeDeck(deckId: String) = flow {
            if (unavailable) throw IOException("Decks unavailable")
            emit(travel)
        }

        override fun observeCards(deckId: String) = flowOf(cards)

        override fun observeExcluded(deckId: String) = flowOf(emptyList<ExcludedCard>())

        override fun observeDecks() = error("Unused")

        override suspend fun importBundledDeck() = error("Unused")

        override suspend fun select(deckId: String) = error("Unused")

        override suspend fun restore(deckId: String, cardId: String, direction: Direction) = error("Unused")

        override suspend fun create(name: String) = error("Unused")

        override suspend fun rename(deckId: String, name: String) = error("Unused")

        override suspend fun delete(deckId: String) = error("Unused")

        override suspend fun changeCard(
            deckId: String,
            change: CardChange,
            confirmedSessionId: String?,
        ): CardChangeResult {
            changes.add(change)
            return if (change is CardChange.Delete) {
                CardChangeResult.ConfirmEndSession("active")
            } else {
                CardChangeResult.Saved
            }
        }
    }
}
