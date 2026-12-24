package dev.egermeister.decksy.presentation.feature.home

import java.time.LocalDate

internal data class HomeDay(
    val date: LocalDate,
    val completed: Boolean,
)
