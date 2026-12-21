package dev.egermeister.decksy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dagger.hilt.android.AndroidEntryPoint
import dev.egermeister.decksy.domain.BundledDeck
import dev.egermeister.decksy.presentation.LaunchScreen
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var bundledDeck: BundledDeck

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val deckAvailable by produceState<Boolean?>(initialValue = null) {
                value = bundledDeck.isAvailable()
            }
            LaunchScreen(appName = getString(R.string.app_name), deckAvailable = deckAvailable)
        }
    }
}
