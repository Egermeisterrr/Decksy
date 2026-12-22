package dev.egermeister.decksy

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Debug-only access for seeding isolated launch scenarios before an Activity is created. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SettingsTestAccess {
    fun preferences(): DataStore<Preferences>
}
