package dev.egermeister.decksy

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.egermeister.decksy.presentation.navigation.DecksyApp
import dev.egermeister.decksy.reminders.LocalReminderScheduler
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var reminders: LocalReminderScheduler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DecksyApp(
                onSettingsChanged = reminders::reconcileSafely,
                onTheme = { dark ->
                    enableEdgeToEdge(
                        statusBarStyle =
                            SystemBarStyle.auto(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            ) { dark },
                        navigationBarStyle =
                            SystemBarStyle.auto(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            ) { dark },
                    )
                },
                showMessage = { Toast.makeText(this, it, Toast.LENGTH_LONG).show() },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { reminders.reconcileSafely() }
    }
}
