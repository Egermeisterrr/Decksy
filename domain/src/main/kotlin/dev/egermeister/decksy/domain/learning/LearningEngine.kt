package dev.egermeister.decksy.domain.learning

import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Candidate
import dev.egermeister.decksy.domain.model.training.CardProgress
import dev.egermeister.decksy.domain.model.training.PlannedCard
import java.time.Duration
import java.time.Instant
import kotlin.random.Random

object LearningEngine {
    private const val SESSION_SIZE = 10
    private const val NEW_QUOTA = 3
    private val intervals =
        listOf(
            Duration.ofMinutes(5),
            Duration.ofHours(4),
            Duration.ofDays(1),
            Duration.ofDays(3),
            Duration.ofDays(5),
            Duration.ofDays(10),
            Duration.ofDays(21),
            Duration.ofDays(45),
        )

    fun answer(previous: CardProgress?, answer: Answer, now: Instant): CardProgress {
        if (answer == Answer.KNOWN) {
            return (previous ?: CardProgress(now, lastSeenAt = now)).copy(excluded = true, lastSeenAt = now)
        }
        val oldLevel = previous?.reviewLevel
        val level =
            when (answer) {
                Answer.AGAIN -> 1
                Answer.HARD -> if (oldLevel == null) 2 else maxOf(1, oldLevel - 1)
                Answer.GOT_IT -> if (oldLevel == null) 3 else minOf(8, oldLevel + 1)
                Answer.KNOWN -> error("Handled above")
            }
        val earlySuccess = oldLevel != null && answer == Answer.GOT_IT && previous?.dueAt?.isAfter(now) == true
        return CardProgress(
            seenAt = previous?.seenAt ?: now,
            reviewLevel = if (earlySuccess) oldLevel else level,
            dueAt = if (earlySuccess) previous?.dueAt else now.plus(intervals[level - 1]),
            lastSeenAt = now,
            lastRating = answer,
        )
    }

    fun plan(candidates: List<Candidate>, now: Instant, random: Random): List<PlannedCard> =
        select(candidates, now).shuffled(random)

    fun select(candidates: List<Candidate>, now: Instant): List<PlannedCard> {
        val eligible = candidates.distinctBy { it.cardId to it.direction }.filter { it.progress?.excluded != true }
        val new = eligible.filter { it.progress == null }.sortedWith(compareBy({ it.ordinal }, { it.cardId }))
        val reviews =
            eligible.mapNotNull { candidate ->
                candidate.progress?.let { progress -> progress.dueAt?.let { due -> Triple(candidate, progress, due) } }
            }
        val due =
            reviews
                .filter { (_, _, due) -> !due.isAfter(now) }
                .sortedWith(
                    compareBy<Triple<Candidate, CardProgress, Instant>> { it.second.lastRating != Answer.AGAIN }
                        .thenBy { it.third }
                        .thenBy { it.first.cardId },
                ).map { it.first }
        val early =
            reviews
                .filter { (_, _, due) -> due.isAfter(now) }
                .sortedWith(
                    compareBy<Triple<Candidate, CardProgress, Instant>> { it.second.lastSeenAt }
                        .thenBy { it.third }
                        .thenBy { it.first.cardId },
                ).map { it.first }
        if (eligible.any { it.direction != eligible.first().direction }) {
            return mixedPlan(due, new, early, SESSION_SIZE, NEW_QUOTA)
        }
        val reserved = new.take(NEW_QUOTA)
        return (reserved + due.take(SESSION_SIZE - reserved.size) + new.drop(reserved.size) + early)
            .take(SESSION_SIZE)
            .map { PlannedCard(it.cardId, it.progress == null, it.direction) }
    }
}
