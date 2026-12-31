package dev.egermeister.decksy

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.domain.repository.DeckManagementRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository

/** Debug-only access for seeding isolated launch scenarios before an Activity is created. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SettingsTestAccess {
    fun decks(): DeckManagementRepository

    fun preferences(): DataStore<Preferences>

    fun training(): TrainingRepository
}
