package dev.egermeister.decksy.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.data.local.preferences.PreferencesSettingsRepository
import dev.egermeister.decksy.data.repository.RoomDeckManagementRepository
import dev.egermeister.decksy.data.repository.RoomDeckRepository
import dev.egermeister.decksy.data.source.deck.AssetDeckSource
import dev.egermeister.decksy.data.source.deck.DeckSource
import dev.egermeister.decksy.domain.repository.DeckManagementRepository
import dev.egermeister.decksy.domain.repository.DeckRepository
import dev.egermeister.decksy.domain.repository.SettingsRepository

@Module
@InstallIn(SingletonComponent::class)
internal interface StorageBindings {
    @Binds
    fun bindDeckManagementRepository(repository: RoomDeckManagementRepository): DeckManagementRepository

    @Binds
    fun bindDeckRepository(repository: RoomDeckRepository): DeckRepository

    @Binds
    fun bindSettingsRepository(repository: PreferencesSettingsRepository): SettingsRepository

    @Binds
    fun bindDeckSource(source: AssetDeckSource): DeckSource
}
