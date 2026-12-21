package dev.egermeister.decksy.data

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.egermeister.decksy.domain.BundledDeck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

internal class AssetBundledDeck
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : BundledDeck {
        override suspend fun isAvailable(): Boolean =
            withContext(Dispatchers.IO) {
                try {
                    context.assets.open(DECK_ASSET).use { true }
                } catch (_: IOException) {
                    false
                }
            }

        private companion object {
            const val DECK_ASSET = "decksy_everyday_english.json"
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal interface BundledDeckModule {
    @Binds
    fun bindBundledDeck(implementation: AssetBundledDeck): BundledDeck
}
