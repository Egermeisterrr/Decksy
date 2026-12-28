package dev.egermeister.decksy.data.repository

import androidx.room.withTransaction
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.data.local.entity.SessionStatus
import dev.egermeister.decksy.data.mapper.toDomain
import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardChangeResult
import dev.egermeister.decksy.domain.model.deck.CardText
import dev.egermeister.decksy.domain.model.deck.DeckOverview
import dev.egermeister.decksy.domain.model.deck.ExcludedCard
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.domain.repository.DeckManagementRepository
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.map

internal class RoomDeckManagementRepository @Inject constructor(
    private val database: DecksyDatabase,
    private val clock: Clock,
) : DeckManagementRepository {
    private val decks = database.deckDao()
    private val dao = database.deckManagementDao()

    override fun observeDecks() = dao.observeDecks().map { rows ->
        val selected = rows.firstOrNull { it.deck.selected }?.deck?.deckId ?: BUNDLED_DECK_ID
        rows.map { DeckOverview(it.deck.toDomain(), it.seen, it.total, it.deck.deckId == selected) }
    }

    override fun observeDeck(deckId: String) = dao.observeDeck(deckId).map { it?.toDomain() }

    override fun observeExcluded(deckId: String) = dao.observeExcluded(deckId).map { rows ->
        rows.map { ExcludedCard(it.card.toDomain(), Direction.valueOf(it.direction)) }
    }

    override suspend fun select(deckId: String): Boolean = database.withTransaction {
        if (decks.findDeck(deckId) == null) return@withTransaction false
        dao.select(deckId)
        true
    }

    override suspend fun restore(deckId: String, cardId: String, direction: Direction): Boolean =
        database.withTransaction {
            val restored = dao.restore(deckId, cardId, direction.name, clock.millis()) == 1
            if (restored) dao.clearRestoredUndo(deckId, cardId, direction.name)
            restored
        }

    override suspend fun create(name: String): String {
        require(name.isNotBlank())
        val deck = DeckEntity(UUID.randomUUID().toString(), 1, name.trim(), "en", "ru", personal = true)
        decks.upsertDeck(deck)
        return deck.deckId
    }

    override suspend fun rename(deckId: String, name: String): Boolean {
        require(name.isNotBlank())
        return dao.rename(deckId, name.trim()) == 1
    }

    override suspend fun delete(deckId: String): Boolean = database.withTransaction {
        if (decks.findDeck(deckId)?.personal != true) return@withTransaction false
        dao.deleteSlots(deckId)
        dao.deleteSessions(deckId)
        dao.deleteProgress(deckId)
        dao.deleteCards(deckId)
        dao.deleteDeck(deckId)
        true
    }

    override suspend fun changeCard(
        deckId: String,
        change: CardChange,
        confirmedSessionId: String?,
    ): CardChangeResult = database.withTransaction {
        if (decks.findDeck(deckId)?.personal != true) return@withTransaction CardChangeResult.Unavailable
        val existing = change.cardId?.let {
            dao.card(deckId, it) ?: return@withTransaction CardChangeResult.Unavailable
        }
        val active = existing?.let { dao.activeSessionWithCard(deckId, it.cardId) }
        if (active != null && active.sessionId != confirmedSessionId) {
            return@withTransaction CardChangeResult.ConfirmEndSession(active.sessionId)
        }
        if (active != null) {
            database.sessionDao().save(active.copy(status = SessionStatus.ENDED.name, finishedAt = clock.millis()))
            dao.clearSessionUndo(active.sessionId)
        }
        when (change) {
            is CardChange.Save -> saveCard(deckId, existing, change.text)
            is CardChange.Delete -> dao.retireCard(deckId, change.cardId)
        }
        CardChangeResult.Saved
    }

    private suspend fun saveCard(deckId: String, existing: CardEntity?, text: CardText) {
        require(text.valid)
        val example = text.example.trim()
        val term = text.term.trim()
        val start = example.indexOf(term, ignoreCase = true)
        val card = CardEntity(
            deckId = deckId,
            cardId = existing?.cardId ?: UUID.randomUUID().toString(),
            term = term,
            translation = text.translation.trim(),
            example = example,
            highlight = if (start >= 0) example.substring(start, start + term.length) else "",
            partOfSpeech = "",
            level = "",
            ordinal = existing?.ordinal ?: dao.nextOrdinal(deckId),
            reverseHint = text.reverseHint.trim().ifEmpty { null },
        )
        decks.upsertCards(listOf(card))
    }
}
