package dev.egermeister.decksy.presentation.feature.home

import dev.egermeister.decksy.domain.learning.streak
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.StudyProgress
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

internal data class HomeState(
    val mode: PracticeMode = PracticeMode.EN_TO_RU,
    val activeSessionId: String? = null,
    val pendingMode: PracticeMode? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val starting: Boolean = false,
    val switchingMode: Boolean = false,
    val refreshing: Boolean = false,
    val startFailed: Boolean = false,
    val count: Int = 0,
    val goal: Int = 20,
    val seen: Int = 0,
    val total: Int = 0,
    val streak: Int = 0,
    val week: List<HomeDay> = emptyList(),
    val plan: List<PlannedCard> = emptyList(),
    val deck: Deck? = null,
) {
    val busy: Boolean get() = starting || switchingMode || refreshing
    val goalReached: Boolean get() = count >= goal
    val dailyFraction: Float get() = (count.toFloat() / goal).coerceIn(0f, 1f)
    val coverage: Float get() = if (total == 0) 0f else (seen.toFloat() / total).coerceIn(0f, 1f)
    val percent: Int get() = if (seen == total && total > 0) 100 else (coverage * 100).roundToInt().coerceAtMost(99)
    val newCards: Int get() = plan.count { it.originallyNew }
    val reviews: Int get() = plan.size - newCards
}

internal fun homeSnapshot(
    progress: StudyProgress,
    preferenceGoal: Int,
    today: LocalDate,
    plan: List<PlannedCard>,
): HomeState {
    val day = progress.days.firstOrNull { it.date == today }
    val monday = today.with(DayOfWeek.MONDAY)
    val completed =
        progress.days
            .filter { it.completed }
            .map { it.date }
            .toSet()
    return HomeState(
        loading = false,
        mode = progress.mode,
        activeSessionId = progress.activeSessionId,
        count = day?.count ?: 0,
        goal = day?.goal ?: preferenceGoal,
        seen = progress.seen,
        total = progress.total,
        streak = streak(progress.days, today),
        week = (0L..6L).map { offset -> HomeDay(monday.plusDays(offset), monday.plusDays(offset) in completed) },
        plan = plan,
    )
}
