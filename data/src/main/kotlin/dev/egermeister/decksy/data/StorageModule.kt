package dev.egermeister.decksy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.domain.DeckRepository
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.SettingsWriteGuard
import dev.egermeister.decksy.domain.TrainingRepository
import java.time.Clock
import java.time.ZoneId
import javax.inject.Singleton
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
internal interface StorageBindings {
    @Binds
    fun bindDeckRepository(repository: RoomDeckRepository): DeckRepository

    @Binds
    fun bindSettingsRepository(repository: PreferencesSettingsRepository): SettingsRepository

    @Binds
    fun bindDeckSource(source: AssetDeckSource): DeckSource
}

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
    ): TrainingRepository =
        RoomTrainingRepository(
            database,
            settings,
            Clock.systemUTC(),
            { ZoneId.systemDefault() },
            Random.Default,
        )

    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): DecksyDatabase = Room.databaseBuilder(context, DecksyDatabase::class.java, "decksy.db").build()

    @Provides
    @Singleton
    fun settingsStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> {
        val file = context.preferencesDataStoreFile("decksy_settings")
        return PreferenceDataStoreFactory.create { file }
    }
}
