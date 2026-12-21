package dev.egermeister.decksy.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
internal interface TrainingDao {
    @Query("SELECT * FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    suspend fun cards(deckId: String): List<CardEntity>

    @Query("SELECT * FROM card_progress WHERE deckId = :deckId AND direction = 'EN_TO_RU'")
    suspend fun progress(deckId: String): List<CardProgressEntity>

    @Query("SELECT * FROM study_sessions ORDER BY startedAt, sessionId")
    suspend fun sessions(): List<StudySessionEntity>

    @Query("SELECT * FROM session_slots WHERE sessionId = :id ORDER BY slotIndex")
    suspend fun slots(id: String): List<SessionSlotEntity>

    @Query("SELECT * FROM study_days ORDER BY localDate")
    suspend fun days(): List<StudyDayEntity>

    @Query("DELETE FROM card_progress WHERE deckId = :deckId AND cardId = :cardId AND direction = 'EN_TO_RU'")
    suspend fun deleteProgress(
        deckId: String,
        cardId: String,
    )

    @Query(
        """
        UPDATE session_slots SET undoSnapshot = NULL
        WHERE undoSnapshot IS NOT NULL AND (:id IS NULL OR sessionId = :id)
        """,
    )
    suspend fun clearUndo(id: String? = null)

    @Upsert
    suspend fun save(session: StudySessionEntity)

    @Upsert
    suspend fun save(slot: SessionSlotEntity)

    @Upsert
    suspend fun save(progress: CardProgressEntity)

    @Upsert
    suspend fun save(day: StudyDayEntity)
}
