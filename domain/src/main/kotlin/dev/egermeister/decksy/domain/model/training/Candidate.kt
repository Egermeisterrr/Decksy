package dev.egermeister.decksy.domain.model.training

data class Candidate(
    val cardId: String,
    val ordinal: Int,
    val progress: CardProgress? = null,
)
