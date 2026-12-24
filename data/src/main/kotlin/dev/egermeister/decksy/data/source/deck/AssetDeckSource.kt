package dev.egermeister.decksy.data.source.deck

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStreamReader
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AssetDeckSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DeckSource {
    override suspend fun read(): String = withContext(Dispatchers.IO) {
        val stream = context.assets.open(DECK_ASSET)
        InputStreamReader(stream, Charsets.UTF_8.newDecoder()).buffered().use { it.readText() }
    }

    private companion object {
        const val DECK_ASSET = "decksy_everyday_english.json"
    }
}
