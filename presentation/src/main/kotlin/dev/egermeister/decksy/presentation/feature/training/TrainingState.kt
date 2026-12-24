package dev.egermeister.decksy.presentation.feature.training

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
