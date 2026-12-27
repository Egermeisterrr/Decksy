package dev.egermeister.decksy.domain.model.training

import dev.egermeister.decksy.domain.model.deck.DeckCard
import java.time.Instant
import java.time.LocalDate

data class TrainingSlot(
    val card: PlannedCard,
    val content: DeckCard,
    val answer: Answer?,
    val answeredAt: Instant?,
    val localDate: LocalDate?,
    val attempt: Long,
    val undoAvailable: Boolean = false,
    val hintRevealed: Boolean = false,
)
