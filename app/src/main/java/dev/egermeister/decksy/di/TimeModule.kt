package dev.egermeister.decksy.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.domain.CurrentZone
import java.time.Clock
import java.time.ZoneId

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides fun clock(): Clock = Clock.systemUTC()

    @Provides fun zone(): CurrentZone = CurrentZone { ZoneId.systemDefault() }
}
