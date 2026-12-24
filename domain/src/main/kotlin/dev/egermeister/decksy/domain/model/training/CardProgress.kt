package dev.egermeister.decksy.domain.model.training

import java.time.Instant

data class CardProgress(
    val seenAt: Instant,
    val excluded: Boolean = false,
    val reviewLevel: Int? = null,
    val dueAt: Instant? = null,
    val lastSeenAt: Instant,
    val lastRating: Answer? = null,
)
