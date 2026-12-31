package dev.egermeister.decksy.data.repository

import android.database.SQLException
import androidx.room.withTransaction
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.data.mapper.toDomain
import dev.egermeister.decksy.data.source.deck.DeckDecoder
import dev.egermeister.decksy.data.source.deck.DeckSource
import dev.egermeister.decksy.data.source.deck.DecodedDeck
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.repository.DeckImportException
import dev.egermeister.decksy.domain.repository.DeckRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal class RoomDeckRepository @Inject constructor(
    private val database: DecksyDatabase,
    private val source: DeckSource,
) : DeckRepository {
    private val dao = database.deckDao()

    override suspend fun importBundledDeck(): Deck {
        val incoming = readDeck()
        return try {
            database.withTransaction { importIfNewer(incoming).toDomain() }
        } catch (error: SQLException) {
            throw DeckImportException(error)
        }
    }

    override fun observeCards(deckId: String): Flow<List<DeckCard>> =
        dao.observeActiveCards(deckId).map { cards -> cards.map(CardEntity::toDomain) }

    private suspend fun readDeck(): DecodedDeck = try {
        withContext(Dispatchers.Default) { DeckDecoder.decode(source.read()) }
    } catch (error: IOException) {
        throw DeckImportException(error)
    } catch (error: IllegalArgumentException) {
        throw DeckImportException(error)
    }

    private suspend fun importIfNewer(incoming: DecodedDeck): DeckEntity {
        val stored = dao.findDeck(incoming.deck.deckId)
        if (stored != null && stored.contentVersion >= incoming.deck.contentVersion) return stored

        val deck = if (stored == null) {
            incoming.deck
        } else {
            incoming.deck.copy(practiceMode = stored.practiceMode, selected = stored.selected)
        }
        dao.upsertDeck(deck)
        // Upserts reactivate included cards in place. Removed cards remain available to history and sessions.
        dao.retireActiveCards(incoming.deck.deckId)
        dao.upsertCards(incoming.cards)
        return deck
    }
}
