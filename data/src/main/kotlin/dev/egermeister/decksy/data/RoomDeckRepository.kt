package dev.egermeister.decksy.data

import android.database.SQLException
import androidx.room.withTransaction
import dev.egermeister.decksy.domain.Deck
import dev.egermeister.decksy.domain.DeckCard
import dev.egermeister.decksy.domain.DeckImportException
import dev.egermeister.decksy.domain.DeckRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

internal class RoomDeckRepository
    @Inject
    constructor(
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

        private suspend fun readDeck(): DecodedDeck =
            try {
                withContext(Dispatchers.Default) { DeckDecoder.decode(source.read()) }
            } catch (error: IOException) {
                throw DeckImportException(error)
            } catch (error: IllegalArgumentException) {
                throw DeckImportException(error)
            }

        private suspend fun importIfNewer(incoming: DecodedDeck): DeckEntity {
            val stored = dao.findDeck(incoming.deck.deckId)
            if (stored != null && stored.contentVersion >= incoming.deck.contentVersion) return stored

            dao.upsertDeck(incoming.deck)
            // Upserts reactivate included cards in place. Removed cards remain available to history and sessions.
            dao.retireActiveCards(incoming.deck.deckId)
            dao.upsertCards(incoming.cards)
            return incoming.deck
        }
    }

private fun DeckEntity.toDomain() = Deck(deckId, contentVersion, name, sourceLanguage, targetLanguage)

internal fun CardEntity.toDomain() = DeckCard(cardId, term, translation, example, highlight, partOfSpeech, level)
