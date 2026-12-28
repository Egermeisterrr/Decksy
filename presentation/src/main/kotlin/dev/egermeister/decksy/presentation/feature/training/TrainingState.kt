package dev.egermeister.decksy.presentation.feature.training

import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.SessionResults
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.TrainingSession

internal data class TrainingState(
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
    val nextPlanSize: Int = 0,
    val nextSessionId: String? = null,
    val goHome: Boolean = false,
) {
    fun reviewIndices(answer: Answer): List<Int> {
        val completed = session?.takeIf { it.completed } ?: return emptyList()
        return when (answer) {
            Answer.AGAIN, Answer.HARD -> completed.slots.indices.filter { completed.slots[it].answer == answer }
            Answer.GOT_IT, Answer.KNOWN -> emptyList()
        }
    }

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
