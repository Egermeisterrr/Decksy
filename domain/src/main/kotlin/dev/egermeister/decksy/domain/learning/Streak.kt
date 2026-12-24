package dev.egermeister.decksy.domain.learning

import dev.egermeister.decksy.domain.model.training.StudyDay
import java.time.LocalDate

fun streak(days: List<StudyDay>, today: LocalDate): Int {
    val completed = days.filter { it.completed }.map { it.date }.toSet()
    var date = if (today in completed) today else today.minusDays(1)
    var count = 0
    while (date in completed) {
        count++
        date = date.minusDays(1)
    }
    return count
}
