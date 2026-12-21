package dev.egermeister.decksy

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dagger.hilt.android.AndroidEntryPoint
import dev.egermeister.decksy.domain.DeckImportException
import dev.egermeister.decksy.domain.DeckRepository
import dev.egermeister.decksy.presentation.LaunchScreen
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var decks: DeckRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val deckAvailable by produceState<Boolean?>(initialValue = null) {
                value =
                    try {
                        decks.importBundledDeck()
                        true
                    } catch (error: DeckImportException) {
                        Log.w("MainActivity", "Bundled deck import failed", error)
                        false
                    }
            }
            LaunchScreen(appName = getString(R.string.app_name), deckAvailable = deckAvailable)
        }
    }
}
