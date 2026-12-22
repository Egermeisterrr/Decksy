package dev.egermeister.decksy.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

enum class Answer { AGAIN, HARD, GOT_IT, KNOWN }

data class CardProgress(
    val seenAt: Instant,
    val excluded: Boolean = false,
    val reviewLevel: Int? = null,
    val dueAt: Instant? = null,
    val lastSeenAt: Instant,
    val lastRating: Answer? = null,
)

data class Candidate(
    val cardId: String,
    val ordinal: Int,
    val progress: CardProgress? = null,
)

data class PlannedCard(
    val cardId: String,
    val originallyNew: Boolean,
)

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

    fun answer(
        previous: CardProgress?,
        answer: Answer,
        now: Instant,
    ): CardProgress {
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
        val earlySuccess = answer == Answer.GOT_IT && previous?.dueAt?.isAfter(now) == true
        return CardProgress(
            seenAt = previous?.seenAt ?: now,
            reviewLevel = if (earlySuccess) oldLevel else level,
            dueAt = if (earlySuccess) previous?.dueAt else now.plus(intervals[level - 1]),
            lastSeenAt = now,
            lastRating = answer,
        )
    }

    fun plan(
        candidates: List<Candidate>,
        now: Instant,
        random: Random,
    ): List<PlannedCard> {
        val eligible = candidates.distinctBy { it.cardId }.filter { it.progress?.excluded != true }
        val new = eligible.filter { it.progress == null }.sortedWith(compareBy({ it.ordinal }, { it.cardId }))
        val reviews = eligible.filter { it.progress?.dueAt != null }
        val due =
            reviews.filter { !it.progress!!.dueAt!!.isAfter(now) }.sortedWith(
                compareBy<Candidate> { it.progress!!.lastRating != Answer.AGAIN }
                    .thenBy { it.progress!!.dueAt }
                    .thenBy { it.cardId },
            )
        val early =
            reviews.filter { it.progress!!.dueAt!!.isAfter(now) }.sortedWith(
                compareBy<Candidate> { it.progress!!.lastSeenAt }.thenBy { it.progress!!.dueAt }.thenBy { it.cardId },
            )
        val reserved = new.take(NEW_QUOTA)
        return (reserved + due.take(SESSION_SIZE - reserved.size) + new.drop(reserved.size) + early)
            .take(SESSION_SIZE)
            .map { PlannedCard(it.cardId, it.progress == null) }
            .shuffled(random)
    }
}

data class StudyDay(
    val date: LocalDate,
    val goal: Int?,
    val count: Int,
) {
    val completed: Boolean get() = goal != null && count >= goal
}

fun streak(
    days: List<StudyDay>,
    today: LocalDate,
): Int {
    val completed = days.filter { it.completed }.map { it.date }.toSet()
    var date = if (today in completed) today else today.minusDays(1)
    var count = 0
    while (date in completed) {
        count++
        date = date.minusDays(1)
    }
    return count
}
