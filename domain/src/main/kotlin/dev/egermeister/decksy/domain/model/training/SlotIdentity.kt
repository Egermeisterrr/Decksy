package dev.egermeister.decksy.domain.model.training

/** Persisted slot identity is required for every action, including Undo. */
data class SlotIdentity(
    val sessionId: String,
    val index: Int,
    val cardId: String,
    val attempt: Long,
)
