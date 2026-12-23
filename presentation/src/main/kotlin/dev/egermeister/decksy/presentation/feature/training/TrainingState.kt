package dev.egermeister.decksy.presentation.feature.training

import dev.egermeister.decksy.domain.Answer
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.domain.StudyProgress
import dev.egermeister.decksy.domain.TrainingSession
import dev.egermeister.decksy.domain.streak

data class TrainingState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val busy: Boolean = false,
    val actionWriteFailed: Boolean = false,
    val ratingWriteFailed: Boolean = false,
    val undoPromptRevision: Long = 0,
    val session: TrainingSession? = null,
    val back: Boolean = false,
    val autoPronunciation: Boolean = false,
    val results: SessionResults? = null,
    val nextSessionId: String? = null,
    val goHome: Boolean = false,
) {
    val writeFailed get() = actionWriteFailed || ratingWriteFailed
    val current get() = session?.let { it.slots.getOrNull(it.nextSlot) }
    val identity get() =
        session?.let { session ->
            current?.let { SlotIdentity(session.id, session.nextSlot, it.card.cardId, it.attempt) }
        }
    val undo get() =
        session?.let { session ->
            val index = session.nextSlot - 1
            session.slots.getOrNull(index)?.takeIf { it.undoAvailable }?.let {
                SlotIdentity(session.id, index, it.card.cardId, it.attempt)
            }
        }
}

enum class GoalOutcome { BELOW, REACHED, EXTRA }

data class SessionResults(
    val outcome: GoalOutcome,
    val count: Int,
    val goal: Int,
    val streak: Int,
    val answers: Map<Answer, Int>,
)

// Each missing persisted prerequisite means results are not ready to render.
@Suppress("ReturnCount")
internal fun sessionResults(
    session: TrainingSession,
    progress: StudyProgress,
): SessionResults? {
    val date = session.slots.lastOrNull { it.answer != null }?.localDate ?: return null
    val day = progress.days.firstOrNull { it.date == date } ?: return null
    val goal = day.goal ?: return null
    val creditedHere = session.slots.count { it.localDate == date && it.answer != null }
    return SessionResults(
        when {
            day.count < goal -> GoalOutcome.BELOW
            day.count - creditedHere >= goal -> GoalOutcome.EXTRA
            else -> GoalOutcome.REACHED
        },
        day.count,
        goal,
        streak(progress.days, date),
        Answer.entries.associateWith { answer -> session.slots.count { it.answer == answer } },
    )
}
