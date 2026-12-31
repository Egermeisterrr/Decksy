package dev.egermeister.decksy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.SessionSlotEntity
import dev.egermeister.decksy.data.local.entity.StudySessionEntity

// Keep the conditional writes for a slot and its owning session together.
@Suppress("TooManyFunctions")
@Dao
internal interface SessionDao {
    @Query("SELECT * FROM session_slots WHERE sessionId = :id AND slotIndex = :index")
    suspend fun slot(id: String, index: Int): SessionSlotEntity?

    @Query("SELECT COUNT(*) FROM session_slots WHERE sessionId = :id")
    suspend fun slotCount(id: String): Int

    @Query("SELECT * FROM study_sessions WHERE sessionId = :id")
    suspend fun session(id: String): StudySessionEntity?

    @Query(
        """
        SELECT * FROM study_sessions
        WHERE deckId = :deckId AND status = 'ACTIVE'
        AND direction = (SELECT practiceMode FROM decks WHERE deckId = :deckId)
        ORDER BY startedAt, sessionId LIMIT 1
        """,
    )
    suspend fun active(deckId: String): StudySessionEntity?

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM study_sessions WHERE deckId = :deckId AND sessionId != :id AND status = 'ACTIVE')
        """,
    )
    suspend fun hasOtherActive(id: String, deckId: String): Boolean

    @Query("SELECT * FROM session_slots WHERE sessionId = :id ORDER BY slotIndex")
    suspend fun slots(id: String): List<SessionSlotEntity>

    @Query(
        """
        SELECT c.* FROM cards c JOIN session_slots s ON c.deckId = s.deckId AND c.cardId = s.cardId
        WHERE s.sessionId = :id ORDER BY s.slotIndex
        """,
    )
    suspend fun cards(id: String): List<CardEntity>

    @Query(
        """
        UPDATE session_slots SET hintRevealed = 1
        WHERE sessionId = :id AND slotIndex = :index AND cardId = :cardId AND attempt = :attempt
        AND direction = 'RU_TO_EN' AND answer IS NULL AND hintRevealed = 0
        AND EXISTS (SELECT 1 FROM study_sessions WHERE sessionId = :id AND status = 'ACTIVE' AND nextSlot = :index)
        """,
    )
    suspend fun revealHint(id: String, index: Int, cardId: String, attempt: Long): Int

    @Query("UPDATE session_slots SET undoSnapshot = NULL WHERE undoSnapshot IS NOT NULL")
    suspend fun clearUndo()

    @Query(
        """
        UPDATE session_slots SET undoSnapshot = NULL
        WHERE sessionId = :id AND slotIndex = :index AND cardId = :cardId AND attempt = :attempt
        AND answer = 'KNOWN' AND undoSnapshot IS NOT NULL
        """,
    )
    suspend fun dismissUndo(id: String, index: Int, cardId: String, attempt: Long): Int

    @Upsert
    suspend fun save(session: StudySessionEntity)

    @Upsert
    suspend fun save(slot: SessionSlotEntity)
}
