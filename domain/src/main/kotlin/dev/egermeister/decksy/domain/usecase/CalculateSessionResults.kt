package dev.egermeister.decksy.domain.usecase

import dev.egermeister.decksy.domain.learning.streak
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.GoalOutcome
import dev.egermeister.decksy.domain.model.training.SessionResults
import dev.egermeister.decksy.domain.model.training.StudyProgress
import dev.egermeister.decksy.domain.model.training.TrainingSession

// Each missing persisted prerequisite means results are not ready to render.
@Suppress("ReturnCount")
fun sessionResults(session: TrainingSession, progress: StudyProgress): SessionResults? {
    val date = session.slots.lastOrNull { it.answer != null }?.localDate ?: return null
    val day = progress.days.firstOrNull { it.date == date } ?: return null
    val goal = day.goal ?: return null
    val creditedHere = session.slots.count { it.localDate == date && it.answer != null }
    return SessionResults(
        when {
            day.count < goal -> GoalOutcome.BELOW
            day.count - creditedHere >= goal -> GoalOutcome.EXTRA
            else -> GoalOutcome.REACHED
        },
        day.count,
        goal,
        streak(progress.days, date),
        Answer.entries.associateWith { answer -> session.slots.count { it.answer == answer } },
    )
}
