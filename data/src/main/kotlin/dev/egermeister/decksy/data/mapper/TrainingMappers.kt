package dev.egermeister.decksy.data.mapper

import dev.egermeister.decksy.data.local.entity.CardProgressEntity
import dev.egermeister.decksy.data.local.entity.StudyDayEntity
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.CardProgress
import dev.egermeister.decksy.domain.model.training.StudyDay
import java.time.Instant
import java.time.LocalDate

internal fun CardProgressEntity.toDomain() = CardProgress(
    Instant.ofEpochMilli(seenAt),
    excluded,
    reviewLevel,
    dueAt?.let(Instant::ofEpochMilli),
    Instant.ofEpochMilli(lastSeenAt),
    lastRating?.let(Answer::valueOf),
)

internal fun CardProgress.toEntity(deckId: String, cardId: String, direction: String) = CardProgressEntity(
    deckId,
    cardId,
    direction,
    seenAt.toEpochMilli(),
    excluded,
    reviewLevel,
    dueAt?.toEpochMilli(),
    lastSeenAt.toEpochMilli(),
    lastRating?.name,
)

internal fun StudyDayEntity.toDomain() = StudyDay(LocalDate.parse(localDate), goalSnapshot, creditedCount)
