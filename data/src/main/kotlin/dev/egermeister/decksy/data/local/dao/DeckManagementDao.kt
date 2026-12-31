package dev.egermeister.decksy.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.data.local.entity.StudySessionEntity
import kotlinx.coroutines.flow.Flow

internal data class DeckWithCoverage(@Embedded val deck: DeckEntity, val seen: Int, val total: Int)

internal data class ExcludedCardRow(@Embedded val card: CardEntity, val direction: String)

@Suppress("TooManyFunctions") // Queries for deck management and its transactional writes.
@Dao
internal interface DeckManagementDao {
    @Query(
        """
        SELECT d.*,
            (SELECT COUNT(*) FROM cards c WHERE c.deckId = d.deckId AND c.retired = 0 AND EXISTS (
                SELECT 1 FROM card_progress p WHERE p.deckId = c.deckId AND p.cardId = c.cardId
            )) AS seen,
            (SELECT COUNT(*) FROM cards c WHERE c.deckId = d.deckId AND c.retired = 0) AS total
        FROM decks d ORDER BY d.personal, d.name COLLATE NOCASE, d.deckId
        """,
    )
    fun observeDecks(): Flow<List<DeckWithCoverage>>

    @Query("SELECT * FROM decks WHERE deckId = :deckId")
    fun observeDeck(deckId: String): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE selected = 1 OR deckId = :fallback ORDER BY selected DESC LIMIT 1")
    fun observeSelected(fallback: String): Flow<DeckEntity?>

    @Query("UPDATE decks SET selected = (deckId = :deckId) WHERE selected = 1 OR deckId = :deckId")
    suspend fun select(deckId: String)

    @Query(
        """
        SELECT c.*, p.direction FROM cards c
        JOIN card_progress p ON p.deckId = c.deckId AND p.cardId = c.cardId
        WHERE c.deckId = :deckId AND c.retired = 0 AND p.excluded = 1
        ORDER BY c.term COLLATE NOCASE, c.cardId, p.direction
        """,
    )
    fun observeExcluded(deckId: String): Flow<List<ExcludedCardRow>>

    @Query(
        """
        UPDATE card_progress SET excluded = 0, dueAt = :now
        WHERE deckId = :deckId AND cardId = :cardId AND direction = :direction AND excluded = 1
        AND EXISTS (SELECT 1 FROM cards WHERE deckId = :deckId AND cardId = :cardId AND retired = 0)
        """,
    )
    suspend fun restore(deckId: String, cardId: String, direction: String, now: Long): Int

    @Query(
        """
        UPDATE session_slots SET undoSnapshot = NULL
        WHERE deckId = :deckId AND cardId = :cardId AND direction = :direction AND undoSnapshot IS NOT NULL
        """,
    )
    suspend fun clearRestoredUndo(deckId: String, cardId: String, direction: String)

    @Query("UPDATE decks SET name = :name WHERE deckId = :deckId AND personal = 1")
    suspend fun rename(deckId: String, name: String): Int

    @Query("DELETE FROM session_slots WHERE deckId = :deckId")
    suspend fun deleteSlots(deckId: String)

    @Query("DELETE FROM study_sessions WHERE deckId = :deckId")
    suspend fun deleteSessions(deckId: String)

    @Query("DELETE FROM card_progress WHERE deckId = :deckId")
    suspend fun deleteProgress(deckId: String)

    @Query("DELETE FROM cards WHERE deckId = :deckId")
    suspend fun deleteCards(deckId: String)

    @Query("DELETE FROM decks WHERE deckId = :deckId AND personal = 1")
    suspend fun deleteDeck(deckId: String)

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND cardId = :cardId AND retired = 0")
    suspend fun card(deckId: String, cardId: String): CardEntity?

    @Query("SELECT COALESCE(MAX(ordinal) + 1, 0) FROM cards WHERE deckId = :deckId")
    suspend fun nextOrdinal(deckId: String): Int

    @Query("UPDATE session_slots SET undoSnapshot = NULL WHERE deckId = :deckId AND cardId = :cardId")
    suspend fun clearCardUndo(deckId: String, cardId: String)

    @Query("UPDATE cards SET retired = 1 WHERE deckId = :deckId AND cardId = :cardId")
    suspend fun retireCard(deckId: String, cardId: String)

    @Query(
        """
        SELECT s.* FROM study_sessions s JOIN session_slots slot ON slot.sessionId = s.sessionId
        WHERE s.deckId = :deckId AND slot.cardId = :cardId AND s.status = 'ACTIVE'
        ORDER BY s.startedAt, s.sessionId LIMIT 1
        """,
    )
    suspend fun activeSessionWithCard(deckId: String, cardId: String): StudySessionEntity?

    @Query("UPDATE session_slots SET undoSnapshot = NULL WHERE sessionId = :sessionId AND undoSnapshot IS NOT NULL")
    suspend fun clearSessionUndo(sessionId: String)
}
