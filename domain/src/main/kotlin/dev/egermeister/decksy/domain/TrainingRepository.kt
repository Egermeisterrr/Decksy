package dev.egermeister.decksy.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Persisted slot identity is required for every action, including Undo. */
data class SlotIdentity(
    val sessionId: String,
    val index: Int,
    val cardId: String,
)

data class TrainingSlot(
    val card: PlannedCard,
    val answer: Answer?,
    val answeredAt: Instant?,
    val localDate: LocalDate?,
)

data class TrainingSession(
    val id: String,
    val deckId: String,
    val slots: List<TrainingSlot>,
    val nextSlot: Int,
) {
    val completed: Boolean get() = nextSlot == slots.size
}

data class StudyProgress(
    val seen: Int,
    val total: Int,
    val days: List<StudyDay>,
)

interface TrainingRepository {
    /** Preview is advisory; start revalidates it if eligibility or due state changed. */
    suspend fun preview(deckId: String): List<PlannedCard>

    suspend fun start(deckId: String): TrainingSession?

    fun observeSession(sessionId: String): Flow<TrainingSession?>

    fun observeProgress(deckId: String): Flow<StudyProgress>

    suspend fun submit(
        slot: SlotIdentity,
        answer: Answer,
    ): Boolean

    suspend fun undoExclusion(slot: SlotIdentity): Boolean

    /** Call on snackbar dismissal or leaving training/results. */
    suspend fun dismissUndo(sessionId: String)
}
