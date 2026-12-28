package dev.egermeister.decksy.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
internal data object Onboarding : NavKey

@Serializable
internal data object Home : NavKey

@Serializable
internal data object Settings : NavKey

@Serializable
internal data class Training(
    val sessionId: String,
) : NavKey

@Serializable
internal data class Results(
    val sessionId: String,
) : NavKey

@Serializable
internal data object DeckList : NavKey

@Serializable
internal data class DeckDetail(val deckId: String, val addCard: Boolean = false) : NavKey
