package dev.egermeister.decksy.presentation.feature.settings

import dev.egermeister.decksy.domain.model.settings.StudySettings

internal data class SettingsState(
    val settings: StudySettings? = null,
    val goalFrozen: Boolean = false,
    val readFailed: Boolean = false,
)
