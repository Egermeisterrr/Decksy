package dev.egermeister.decksy.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
internal interface SessionDao {
    @Query("SELECT * FROM study_sessions WHERE sessionId = :id")
    suspend fun session(id: String): StudySessionEntity?

    @Query(
        """
        SELECT * FROM study_sessions
        WHERE deckId = :deckId AND direction = 'EN_TO_RU' AND status = 'ACTIVE'
        ORDER BY startedAt, sessionId LIMIT 1
        """,
    )
    suspend fun active(deckId: String): StudySessionEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM study_sessions WHERE sessionId != :id AND status = 'ACTIVE')")
    suspend fun hasOtherActive(id: String): Boolean

    @Query("SELECT * FROM session_slots WHERE sessionId = :id ORDER BY slotIndex")
    suspend fun slots(id: String): List<SessionSlotEntity>

    @Query(
        """
        SELECT c.* FROM cards c JOIN session_slots s ON c.deckId = s.deckId AND c.cardId = s.cardId
        WHERE s.sessionId = :id ORDER BY s.slotIndex
        """,
    )
    suspend fun cards(id: String): List<CardEntity>

    @Query("UPDATE session_slots SET undoSnapshot = NULL WHERE undoSnapshot IS NOT NULL")
    suspend fun clearUndo()

    @Query(
        """
        UPDATE session_slots SET undoSnapshot = NULL
        WHERE sessionId = :id AND slotIndex = :index AND cardId = :cardId AND attempt = :attempt
        AND answer = 'KNOWN' AND undoSnapshot IS NOT NULL
        """,
    )
    suspend fun dismissUndo(
        id: String,
        index: Int,
        cardId: String,
        attempt: Long,
    ): Int

    @Upsert
    suspend fun save(session: StudySessionEntity)

    @Upsert
    suspend fun save(slot: SessionSlotEntity)
}
