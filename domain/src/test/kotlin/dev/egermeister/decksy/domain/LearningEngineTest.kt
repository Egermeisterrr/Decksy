package dev.egermeister.decksy.domain

import dev.egermeister.decksy.domain.learning.LearningEngine
import dev.egermeister.decksy.domain.learning.streak
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Candidate
import dev.egermeister.decksy.domain.model.training.CardProgress
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.StudyDay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningEngineTest {
    private val now = Instant.parse("2026-01-01T09:00:00Z")
    private val intervals = listOf(300L, 14400L, 86400L, 259200L, 432000L, 864000L, 1814400L, 3888000L)

    @Test
    fun mixedBalancesOverlappingIdsReservesNewAndFillsShortages() {
        val forward = (0..11).map { review("$it", now, Answer.HARD) }
        for (available in 0..10) {
            val reverse = forward.take(available).map { it.copy(direction = Direction.RU_TO_EN, progress = null) }
            val plan = LearningEngine.plan(forward + reverse, now, Random(5))
            assertEquals(10, plan.map { it.cardId }.distinct().size)
            assertEquals(minOf(5, available), plan.count { it.direction == Direction.RU_TO_EN })
            assertEquals(minOf(5, available), plan.count { it.originallyNew })
        }
        val both = forward + forward.map { it.copy(direction = Direction.RU_TO_EN) }
        val fresh = (1..10).map { Candidate("new$it", it) }
        val plan = LearningEngine.select(both + fresh, now)
        assertEquals(3, plan.count { it.originallyNew })
        assertEquals(5, plan.count { it.direction == Direction.RU_TO_EN })
        assertEquals(4, LearningEngine.select(both.filter { it.cardId.toInt() < 4 }, now).size)
    }

    @Test
    fun successChangesFromEarlyToDueAtTheExactMillisecond() {
        val first = LearningEngine.answer(null, Answer.GOT_IT, now)
        val due = first.dueAt!!
        val early = LearningEngine.answer(first, Answer.GOT_IT, due.minusMillis(1))
        assertEquals(3, early.reviewLevel)
        assertEquals(due, early.dueAt)
        for (answeredAt in listOf(due, due.plusMillis(1))) {
            val result = LearningEngine.answer(first, Answer.GOT_IT, answeredAt)
            assertEquals(4, result.reviewLevel)
            assertEquals(answeredAt.plus(Duration.ofDays(3)), result.dueAt)
            assertEquals(answeredAt, result.lastSeenAt)
        }
    }

    @Test
    fun firstGradeOfRestoredCardSetsInitialLevelAfterClockMovesBack() {
        val restored = CardProgress(now.minusSeconds(500), dueAt = now.plusSeconds(60), lastSeenAt = now)
        val result = LearningEngine.answer(restored, Answer.GOT_IT, now)
        assertEquals(3, result.reviewLevel)
        assertEquals(now.plus(Duration.ofDays(1)), result.dueAt)
        assertEquals(restored.seenAt, result.seenAt)
    }

    @Test
    fun allRatingsAtEveryLevelIncludingEarlyAndDueBoundary() {
        for (rating in listOf(Answer.AGAIN, Answer.HARD, Answer.GOT_IT)) {
            val first = LearningEngine.answer(null, rating, now)
            val firstLevel = rating.ordinal + 1
            assertEquals(firstLevel, first.reviewLevel)
            assertEquals(now.plusSeconds(intervals[firstLevel - 1]), first.dueAt)
            for (level in 1..8) {
                for (early in listOf(false, true)) {
                    assertTransition(rating, level, early)
                }
            }
        }
    }

    @Test
    fun selectionHandlesZeroThroughTenAndDeterministicShuffle() {
        for (count in 0..10) {
            val candidates = (0 until count).map { Candidate("$it", it) }
            val plan = LearningEngine.plan(candidates + candidates, now, Random(42))
            assertEquals(count, plan.size)
            assertEquals(count, plan.map { it.cardId }.distinct().size)
            assertEquals(plan, LearningEngine.plan(candidates, now, Random(42)))
            assertTrue(plan.all { it.originallyNew })
        }
    }

    @Test
    fun reservesThreeNewAndPrioritizesFailedThenOldestDueAndStableId() {
        val candidates =
            (0..999).map { Candidate("new$it", it) } +
                (0..99).map { review("due%03d".format(it), now.minusSeconds(it.toLong()), Answer.HARD) } +
                listOf(review("failed", now, Answer.AGAIN))
        val plan = LearningEngine.plan(candidates, now, Random(1))
        assertEquals(
            setOf("new0", "new1", "new2", "failed") + (94..99).map { "due%03d".format(it) },
            plan.map { it.cardId }.toSet(),
        )
        assertEquals(3, plan.count { it.originallyNew })
        val ties = listOf(review("b", now), review("a", now)) + (0..8).map { Candidate("n$it", it) }
        assertEquals(8, LearningEngine.plan(ties, now, Random(1)).count { it.originallyNew })
    }

    @Test
    fun fillsDueThenAdditionalNewThenLeastRecentlySeenEarly() {
        val new = (0..1).map { Candidate("n$it", it) }
        val due = (0..3).map { review("d$it", now) }
        val early = (0..9).map { review("e$it", now.plusSeconds(10), lastSeen = now.minusSeconds(it.toLong())) }
        val excluded = Candidate("excluded", 0, CardProgress(now, true, lastSeenAt = now))
        val selected = LearningEngine.plan(new + due + early + excluded, now, Random(1))
        assertEquals(
            setOf("n0", "n1", "d0", "d1", "d2", "d3", "e9", "e8", "e7", "e6"),
            selected.map { it.cardId }.toSet(),
        )
        assertFalse(selected.any { it.cardId == "excluded" })
        val extraNew = (0..99).map { Candidate("n$it", it) }
        assertEquals(6, LearningEngine.plan(extraNew + due + early, now, Random(1)).count { it.originallyNew })
        assertEquals(10, LearningEngine.plan(early, now, Random(1)).size)
        assertEquals(10, LearningEngine.plan(extraNew, now, Random(1)).count { it.originallyNew })
    }

    @Test
    fun strictStreakUsesHistoricalGoalsAndCanReverseToday() {
        val today = LocalDate.of(2026, 1, 5)
        val days = (1L..4L).map { StudyDay(today.minusDays(it), 20, 20) }
        assertEquals(4, streak(days, today))
        assertEquals(5, streak(days + StudyDay(today, 10, 30), today))
        assertEquals(0, streak(days.map { if (it.date == today.minusDays(1)) it.copy(count = 19) else it }, today))
        assertEquals(4, streak(days + StudyDay(today, 10, 9), today))
        assertEquals(0, streak(days, today.plusDays(1)))
        assertEquals(Duration.ofDays(1), Duration.between(now, LearningEngine.answer(null, Answer.GOT_IT, now).dueAt))
    }

    private fun assertTransition(rating: Answer, level: Int, early: Boolean) {
        val previous =
            CardProgress(
                now.minusSeconds(100),
                reviewLevel = level,
                dueAt = if (early) now.plusSeconds(50) else now,
                lastSeenAt = now.minusSeconds(10),
            )
        val result = LearningEngine.answer(previous, rating, now)
        val expected =
            when (rating) {
                Answer.AGAIN -> 1
                Answer.HARD -> maxOf(1, level - 1)
                else -> if (early) level else minOf(8, level + 1)
            }
        assertEquals(expected, result.reviewLevel)
        assertEquals(
            if (early && rating == Answer.GOT_IT) {
                previous.dueAt
            } else {
                now.plusSeconds(intervals[expected - 1])
            },
            result.dueAt,
        )
        assertEquals(previous.seenAt, result.seenAt)
        assertEquals(now, result.lastSeenAt)
        assertEquals(rating, result.lastRating)
    }

    private fun review(id: String, due: Instant, rating: Answer = Answer.GOT_IT, lastSeen: Instant = now) =
        Candidate(id, 0, CardProgress(now, reviewLevel = 3, dueAt = due, lastSeenAt = lastSeen, lastRating = rating))
}
