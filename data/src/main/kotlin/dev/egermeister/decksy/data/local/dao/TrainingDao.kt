package dev.egermeister.decksy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.CardProgressEntity
import dev.egermeister.decksy.data.local.entity.StudyDayEntity
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions") // Focused read/write operations for training storage.
@Dao
internal interface TrainingDao {
    @Query("SELECT * FROM card_progress WHERE deckId = :deckId AND cardId = :cardId AND direction = :direction")
    suspend fun progress(deckId: String, cardId: String, direction: String): CardProgressEntity?

    @Query("SELECT * FROM study_days WHERE localDate = :date")
    suspend fun day(date: String): StudyDayEntity?

    @Query("SELECT * FROM study_days WHERE localDate = :date")
    fun observeDay(date: String): Flow<StudyDayEntity?>

    @Query("SELECT COUNT(*) FROM cards WHERE deckId = :deckId AND retired = 0")
    suspend fun total(deckId: String): Int

    @Query(
        """
        SELECT COUNT(DISTINCT c.cardId) FROM cards c JOIN card_progress p ON c.deckId = p.deckId AND c.cardId = p.cardId
        WHERE c.deckId = :deckId AND c.retired = 0
        """,
    )
    suspend fun seen(deckId: String): Int

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM cards c JOIN decks d ON d.deckId = c.deckId
        WHERE c.deckId = :deckId AND c.retired = 0 AND
        (SELECT COUNT(*) FROM card_progress p WHERE p.deckId = c.deckId AND p.cardId = c.cardId
        AND p.excluded = 1 AND (d.practiceMode = 'MIXED' OR p.direction = d.practiceMode))
        < CASE WHEN d.practiceMode = 'MIXED' THEN 2 ELSE 1 END)
        """,
    )
    suspend fun hasEligibleCards(deckId: String): Boolean

    @Query("SELECT cardId, ordinal FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    suspend fun candidates(deckId: String): List<CardOrder>

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    suspend fun cards(deckId: String): List<CardEntity>

    @Query("SELECT * FROM card_progress WHERE deckId = :deckId")
    suspend fun progress(deckId: String): List<CardProgressEntity>

    @Query("SELECT * FROM study_days ORDER BY localDate")
    suspend fun days(): List<StudyDayEntity>

    @Query("DELETE FROM card_progress WHERE deckId = :deckId AND cardId = :cardId AND direction = :direction")
    suspend fun deleteProgress(deckId: String, cardId: String, direction: String)

    @Query("UPDATE decks SET practiceMode = :mode WHERE deckId = :deckId")
    suspend fun setMode(deckId: String, mode: String): Int

    @Upsert
    suspend fun save(progress: CardProgressEntity)

    @Upsert
    suspend fun save(day: StudyDayEntity)
}
