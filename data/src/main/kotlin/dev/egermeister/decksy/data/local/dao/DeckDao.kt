package dev.egermeister.decksy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import kotlinx.coroutines.flow.Flow

@Dao
internal interface DeckDao {
    @Query("SELECT * FROM decks WHERE deckId = :deckId")
    suspend fun findDeck(deckId: String): DeckEntity?

    @Upsert
    suspend fun upsertDeck(deck: DeckEntity)

    @Query("UPDATE cards SET retired = 1 WHERE deckId = :deckId AND retired = 0")
    suspend fun retireActiveCards(deckId: String)

    @Upsert
    suspend fun upsertCards(cards: List<CardEntity>)

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    fun observeActiveCards(deckId: String): Flow<List<CardEntity>>
}
