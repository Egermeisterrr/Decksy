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
    @Query("SELECT * FROM card_progress WHERE deckId = :deckId AND cardId = :cardId AND direction = 'EN_TO_RU'")
    suspend fun progress(deckId: String, cardId: String): CardProgressEntity?

    @Query("SELECT * FROM study_days WHERE localDate = :date")
    suspend fun day(date: String): StudyDayEntity?

    @Query("SELECT * FROM study_days WHERE localDate = :date")
    fun observeDay(date: String): Flow<StudyDayEntity?>

    @Query("SELECT COUNT(*) FROM cards WHERE deckId = :deckId AND retired = 0")
    suspend fun total(deckId: String): Int

    @Query(
        """
        SELECT COUNT(*) FROM cards c JOIN card_progress p ON c.deckId = p.deckId AND c.cardId = p.cardId
        WHERE c.deckId = :deckId AND c.retired = 0 AND p.direction = 'EN_TO_RU'
        """,
    )
    suspend fun seen(deckId: String): Int

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM cards c LEFT JOIN card_progress p ON c.deckId = p.deckId AND c.cardId =
        p.cardId AND p.direction = 'EN_TO_RU' WHERE c.deckId = :deckId AND c.retired = 0 AND (p.cardId IS
        NULL OR p.excluded = 0))
        """,
    )
    suspend fun hasEligibleCards(deckId: String): Boolean

    @Query("SELECT cardId, ordinal FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    suspend fun candidates(deckId: String): List<CardOrder>

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    suspend fun cards(deckId: String): List<CardEntity>

    @Query("SELECT * FROM card_progress WHERE deckId = :deckId AND direction = 'EN_TO_RU'")
    suspend fun progress(deckId: String): List<CardProgressEntity>

    @Query("SELECT * FROM study_days ORDER BY localDate")
    suspend fun days(): List<StudyDayEntity>

    @Query("DELETE FROM card_progress WHERE deckId = :deckId AND cardId = :cardId AND direction = 'EN_TO_RU'")
    suspend fun deleteProgress(deckId: String, cardId: String)

    @Upsert
    suspend fun save(progress: CardProgressEntity)

    @Upsert
    suspend fun save(day: StudyDayEntity)
}
