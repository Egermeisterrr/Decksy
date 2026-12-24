package dev.egermeister.decksy.presentation.feature.settings

import dev.egermeister.decksy.domain.model.settings.AppTheme
import java.time.LocalTime

internal sealed interface SettingsIntent {
    data object Refresh : SettingsIntent

    data class Goal(
        val value: Int,
    ) : SettingsIntent

    data class Reminder(
        val enabled: Boolean,
    ) : SettingsIntent

    data class Time(
        val value: LocalTime,
    ) : SettingsIntent

    data class Pronunciation(
        val enabled: Boolean,
    ) : SettingsIntent

    data class Theme(
        val value: AppTheme,
    ) : SettingsIntent

    data class Complete(
        val goal: Int,
        val enabled: Boolean,
        val time: LocalTime,
    ) : SettingsIntent
}
