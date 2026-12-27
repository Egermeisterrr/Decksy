package dev.egermeister.decksy.presentation.feature.training

import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.SlotIdentity

internal sealed interface TrainingIntent {
    data class Load(
        val id: String,
    ) : TrainingIntent

    data class Flip(
        val slot: SlotIdentity,
    ) : TrainingIntent

    data class RevealHint(val slot: SlotIdentity) : TrainingIntent

    data class Submit(
        val slot: SlotIdentity,
        val answer: Answer,
    ) : TrainingIntent

    data class Undo(
        val slot: SlotIdentity,
    ) : TrainingIntent

    data class DismissUndo(
        val slot: SlotIdentity,
    ) : TrainingIntent

    data object Exit : TrainingIntent

    data object Continue : TrainingIntent
}
