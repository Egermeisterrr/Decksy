package dev.egermeister.decksy.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.data.local.preferences.PreferencesSettingsRepository
import dev.egermeister.decksy.data.repository.RoomDeckManagementRepository
import dev.egermeister.decksy.data.repository.RoomTrainingRepository
import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardChangeResult
import dev.egermeister.decksy.domain.model.deck.CardText
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomDeckManagementRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "deck-management-${UUID.randomUUID()}.db"
    private val clock = Clock.fixed(Instant.parse("2026-03-01T10:00:00Z"), ZoneOffset.UTC)
    private val guard = SettingsWriteGuard()
    private val settings = PreferencesSettingsRepository(
        PreferenceDataStoreFactory.create { context.cacheDir.resolve("$name.preferences_pb") },
    )
    private lateinit var database: DecksyDatabase
    private lateinit var decks: RoomDeckManagementRepository
    private lateinit var training: RoomTrainingRepository

    @Before
    fun open() {
        database = Room.databaseBuilder(context, DecksyDatabase::class.java, name).build()
        decks = RoomDeckManagementRepository(database, clock, guard)
        training = RoomTrainingRepository(database, settings, clock, { ZoneOffset.UTC }, Random(42), guard)
    }

    @After
    fun close() {
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun replayedCreateAfterRestartDoesNotDuplicateOverwriteOrReviveTheCard() = runBlocking {
        val deck = personalDeck("Travel")
        val create = CardChange.Create("draft", CardText("ticket", "билет"))
        assertEquals(CardChangeResult.Saved, decks.changeCard(deck, create))
        database.close()
        open()
        val edit = CardChange.Edit(create.cardId, CardText("pass", "пропуск"))
        assertEquals(CardChangeResult.Saved, decks.changeCard(deck, edit))
        val session = requireNotNull(training.start(deck))
        assertEquals(CardChangeResult.Saved, decks.changeCard(deck, create))
        assertEquals(session, training.start(deck))
        val cards = database.deckDao().observeActiveCards(deck)
        assertEquals("pass", cards.first().single().term)
        assertEquals(CardChangeResult.Saved, decks.changeCard(deck, CardChange.Delete(create.cardId), session.id))
        assertEquals(CardChangeResult.Saved, decks.changeCard(deck, create))
        assertTrue(cards.first().isEmpty())
    }

    @Test
    fun lastCardDeletionWaitsForReminderDeliveryAfterEligibilityCheck() = runBlocking {
        val deck = personalDeck("Travel", "ticket")
        assertTrue(decks.select(deck))
        val cardId = training.preview(deck).single().cardId
        val deletion = guard.withLock {
            val selected = requireNotNull(training.observeSelectedDeck().first())
            assertTrue(training.hasEligibleCards(selected.id))
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                decks.changeCard(deck, CardChange.Delete(cardId))
            }
            // Queue behind any transaction already submitted by the deletion, without a timing delay.
            database.withTransaction { assertTrue(training.hasEligibleCards(selected.id)) }
            pending
        }
        assertEquals(CardChangeResult.Saved, deletion.await())
        assertFalse(training.hasEligibleCards(deck))
    }

    @Test
    fun delayedUndoCannotReopenACompletedSessionWithADeletedCard() = runBlocking {
        val deck = personalDeck("Travel", "ticket")
        val slot = requireNotNull(training.start(deck)).identity()
        assertTrue(training.submit(slot, Answer.KNOWN))
        assertEquals(CardChangeResult.Saved, decks.changeCard(deck, CardChange.Delete(slot.cardId)))
        assertFalse(training.undoExclusion(slot))
        assertNull(training.start(deck))
        assertEquals(1, training.observeProgress(deck).first().days.single().count)
    }

    @Test
    fun restoresOneDirectionOnceAfterRestartAndKeepsTheOriginalReviewLevel() = runBlocking {
        val deck = personalDeck("Travel", "ticket")
        val session = requireNotNull(training.start(deck))
        val cardId = session.identity().cardId
        assertTrue(training.submit(session.identity(), Answer.GOT_IT))
        val original = checkNotNull(database.trainingDao().progress(deck, cardId, Direction.EN_TO_RU.name))
        assertTrue(training.submit(requireNotNull(training.start(deck)).identity(), Answer.KNOWN))
        assertTrue(training.switchMode(deck, PracticeMode.RU_TO_EN, null))
        assertTrue(training.submit(requireNotNull(training.start(deck)).identity(), Answer.KNOWN))
        assertFalse(training.hasEligibleCards(deck))

        database.close()
        open()
        assertEquals(Direction.entries.toSet(), decks.observeExcluded(deck).first().map { it.direction }.toSet())
        val restored = List(2) { async { decks.restore(deck, cardId, Direction.EN_TO_RU) } }.awaitAll()
        assertEquals(1, restored.count { it })
        assertEquals(listOf(Direction.RU_TO_EN), decks.observeExcluded(deck).first().map { it.direction })
        assertEquals(
            original.copy(dueAt = clock.millis()),
            database.trainingDao().progress(deck, cardId, Direction.EN_TO_RU.name),
        )

        assertTrue(decks.restore(deck, cardId, Direction.RU_TO_EN))
        assertTrue(training.hasEligibleCards(deck))
        assertEquals(1, training.observeProgress(deck).first().seen)
        assertEquals(3, training.observeProgress(deck).first().days.single().count)
        val reverse = requireNotNull(training.start(deck))
        assertFalse(reverse.slots.single().card.originallyNew)
        assertTrue(training.submit(reverse.identity(), Answer.HARD))
        assertEquals(2, database.trainingDao().progress(deck, cardId, Direction.RU_TO_EN.name)?.reviewLevel)
    }

    @Test
    fun restoringACardLeavesTheSavedPlanAndOtherCardsUndoIntact() = runBlocking {
        val deck = personalDeck("Travel", "ticket", "jet", "address")
        val initial = requireNotNull(training.start(deck))
        assertTrue(training.submit(initial.identity(), Answer.KNOWN))
        assertTrue(training.switchMode(deck, PracticeMode.RU_TO_EN, initial.id))
        val otherDirection = requireNotNull(training.start(deck))
        val excluded = otherDirection.identity().cardId
        assertTrue(training.submit(otherDirection.identity(), Answer.KNOWN))
        val waiting = requireNotNull(training.start(deck))
        val candidate = decks.observeExcluded(deck).first().first { it.direction == Direction.EN_TO_RU }
        assertTrue(decks.restore(deck, candidate.card.id, candidate.direction))
        assertEquals(waiting, training.start(deck))
        assertTrue(training.undoExclusion(otherDirection.identity()))
        assertFalse(decks.observeExcluded(deck).first().any { it.card.id == excluded })
    }

    @Test
    fun switchesBetweenSavedPlansAndEndsOnlyTheSessionConfirmedForAnEdit() = runBlocking {
        val first = personalDeck("Travel", "ticket", "seat", "jet")
        val second = personalDeck("Work", "meeting", "agenda")
        assertTrue(decks.select(first))
        val initial = requireNotNull(training.start(first))
        assertEquals(3, initial.slots.size)
        assertTrue(training.submit(initial.identity(), Answer.GOT_IT))
        val firstPlan = requireNotNull(training.start(first))
        assertTrue(decks.select(second))
        val secondPlan = requireNotNull(training.start(second))
        assertTrue(decks.select(first))
        assertEquals(firstPlan, training.start(first))
        assertEquals(secondPlan, training.start(second))

        val edit = CardChange.Edit(initial.identity().cardId, CardText("updated", "новый", "Updated word.", "context"))
        val confirmation = CardChangeResult.ConfirmEndSession(firstPlan.id)
        assertEquals(confirmation, decks.changeCard(first, edit))
        assertEquals(confirmation, decks.changeCard(first, edit, secondPlan.id))
        assertEquals(firstPlan, training.start(first))
        assertEquals(CardChangeResult.Saved, decks.changeCard(first, edit, firstPlan.id))
        assertNull(training.observeSession(firstPlan.id).first())
        val editedId = edit.cardId
        assertEquals("updated", database.deckManagementDao().cardIncludingRetired(first, editedId)?.term)
        assertEquals(3, database.trainingDao().progress(first, editedId, Direction.EN_TO_RU.name)?.reviewLevel)
        assertEquals(1, training.observeProgress(first).first().seen)
        assertEquals(0, training.observeProgress(second).first().seen)
        assertEquals(1, training.observeProgress(second).first().days.single().count)
        assertEquals(secondPlan, training.start(second))
    }

    @Test
    fun deletesCardsAndSelectedDeckWithoutRemovingSharedCreditOrChangingBuiltInDeck() = runBlocking {
        database.deckDao().upsertDeck(DeckEntity(BUNDLED_DECK_ID, 1, "Everyday English", "en", "ru"))
        val personal = personalDeck("Travel")
        assertTrue(decks.select(personal))
        assertTrue(decks.rename(personal, "Vacation"))
        assertEquals("Vacation", training.observeSelectedDeck().first()?.name)
        assertTrue(training.preview(personal).isEmpty())
        assertNull(training.start(personal))
        assertEquals(
            CardChangeResult.Saved,
            decks.changeCard(personal, CardChange.Create("seat", CardText("seat", "место"))),
        )
        val plan = requireNotNull(training.start(personal))
        assertTrue(training.submit(plan.identity(), Answer.GOT_IT))
        assertEquals(1, training.observeSnapshot(plan.id).first().nextPlanSize)
        assertEquals(CardChangeResult.Saved, decks.changeCard(personal, CardChange.Delete(plan.identity().cardId)))
        assertTrue(training.preview(personal).isEmpty())
        assertEquals(0, training.observeSnapshot(plan.id).first().nextPlanSize)
        assertFalse(decks.rename(BUNDLED_DECK_ID, "Other"))
        assertEquals(
            CardChangeResult.Unavailable,
            decks.changeCard(BUNDLED_DECK_ID, CardChange.Create("seat", CardText("seat", "место"))),
        )
        assertFalse(decks.delete(BUNDLED_DECK_ID))
        assertTrue(decks.delete(personal))
        assertEquals(BUNDLED_DECK_ID, training.observeSelectedDeck().first()?.id)
        assertEquals(1, training.observeProgress(BUNDLED_DECK_ID).first().days.single().count)
        assertNull(decks.observeDeck(personal).first())
        assertNull(training.observeSession(plan.id).first())
    }

    @Test
    fun finalExclusionCanBeUndoneWhileAnotherDeckHasAnUnfinishedSession() = runBlocking {
        val first = personalDeck("Travel", "ticket", "jet")
        val second = personalDeck("Work", "meeting")
        val firstPlan = requireNotNull(training.start(first))
        val secondPlan = requireNotNull(training.start(second))
        assertTrue(training.submit(secondPlan.identity(), Answer.KNOWN))
        assertTrue(training.undoExclusion(secondPlan.identity()))
        assertEquals(firstPlan, training.start(first))
        assertEquals(secondPlan.id, training.start(second)?.id)
        assertEquals(0, training.observeProgress(second).first().days.single().count)
    }

    private suspend fun personalDeck(name: String, vararg terms: String): String = decks.create(name).also { id ->
        terms.forEach { term ->
            val create = CardChange.Create(UUID.randomUUID().toString(), CardText(term, "слово"))
            assertEquals(CardChangeResult.Saved, decks.changeCard(id, create))
        }
    }

    private fun TrainingSession.identity(): SlotIdentity =
        SlotIdentity(id, nextSlot, slots[nextSlot].card.cardId, slots[nextSlot].attempt)
}
