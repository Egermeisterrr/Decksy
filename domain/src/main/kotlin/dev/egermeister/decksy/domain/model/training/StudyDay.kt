package dev.egermeister.decksy.domain.model.training

import java.time.LocalDate

data class StudyDay(
    val date: LocalDate,
    val goal: Int?,
    val count: Int,
) {
    val completed: Boolean get() = goal != null && count >= goal
}
