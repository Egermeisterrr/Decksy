package dev.egermeister.decksy.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import dev.egermeister.decksy.data.repository.RoomTrainingRepository
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import dev.egermeister.decksy.domain.time.CurrentZone
import java.time.Clock
import javax.inject.Singleton
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
internal object StorageModule {
    @Provides
    @Singleton
    fun settingsWriteGuard(): SettingsWriteGuard = SettingsWriteGuard()

    @Provides
    @Singleton
    fun trainingRepository(
        database: DecksyDatabase,
        settings: SettingsRepository,
        clock: Clock,
        zone: CurrentZone,
        random: Random,
        writeGuard: SettingsWriteGuard,
    ): TrainingRepository = RoomTrainingRepository(
        database,
        settings,
        clock,
        zone::get,
        random,
        writeGuard,
    )

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): DecksyDatabase =
        Room.databaseBuilder(context, DecksyDatabase::class.java, "decksy.db").build()

    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): DataStore<Preferences> {
        val file = context.preferencesDataStoreFile("decksy_settings")
        return PreferenceDataStoreFactory.create { file }
    }
}
