package dev.egermeister.decksy

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.egermeister.decksy.domain.DeckCard
import dev.egermeister.decksy.domain.PlannedCard
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.domain.TrainingSession
import dev.egermeister.decksy.domain.TrainingSlot
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.feature.training.TrainingIntent
import dev.egermeister.decksy.presentation.feature.training.TrainingSpeechContent
import dev.egermeister.decksy.presentation.feature.training.TrainingState
import dev.egermeister.decksy.presentation.theme.DecksyTheme
import dev.egermeister.decksy.presentation.tts.SpeechFactory
import dev.egermeister.decksy.presentation.tts.SpeechPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainingSpeechTest {
    @get:Rule val compose = createComposeRule()

    @Test fun delayedInitializationUnavailableManualSpeechAndDisposalKeepStudyUsable() {
        val state = mutableStateOf(sample())
        val visible = mutableStateOf(true)
        val player = FakeSpeech()
        var ready: (() -> Unit)? = null
        val factory =
            SpeechFactory { _, initialized, unavailable ->
                ready = initialized
                player.unavailable = unavailable
                player
            }
        val claimed = mutableSetOf<String>()
        val intents = mutableListOf<TrainingIntent>()
        compose.setContent {
            DecksyTheme {
                val snackbar = remember { SnackbarHostState() }
                ScreenColumn {
                    if (visible.value) {
                        TrainingSpeechContent(
                            state.value,
                            intents::add,
                            { slot -> claimed.add("${slot.sessionId}:${slot.index}:${slot.attempt}") },
                            snackbar,
                            {},
                            factory,
                        )
                    }
                    SnackbarHost(snackbar)
                }
            }
        }
        compose.runOnIdle { assertTrue(player.spoken.isEmpty()) }
        compose.onNodeWithContentDescription("Pronounce English term").performClick()
        compose.runOnIdle { assertTrue(player.spoken.isEmpty()) }
        // The first slot leaves before the engine is ready: it must never be spoken later.
        compose.runOnIdle { state.value = state.value.copy(session = state.value.session!!.copy(nextSlot = 1)) }
        compose.runOnIdle { ready!!.invoke() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf("second" to false), player.spoken) }
        compose.runOnIdle { state.value = state.value.copy(back = true) }
        compose.onNodeWithText("Got it").assertExists()
        compose.onNodeWithContentDescription("Pronounce English term").performClick()
        compose
            .onNodeWithText(
                "Offline English speech is unavailable. You can keep learning and " +
                    "install an English voice in system settings.",
            ).assertExists()
        compose.onNodeWithText("Got it").performClick()
        compose.runOnIdle {
            assertEquals(2, player.spoken.size)
            assertTrue(intents.single() is TrainingIntent.Submit)
            visible.value = false
        }
        compose.runOnIdle { assertTrue(player.closed) }
    }

    @Test fun earlyManualTapWaitsForReadinessAndDoesNotAlsoAutoplay() {
        val player = FakeSpeech()
        var ready: (() -> Unit)? = null
        val factory =
            SpeechFactory { _, initialized, _ ->
                ready = initialized
                player
            }
        val claimed = mutableSetOf<SlotIdentity>()
        compose.setContent {
            DecksyTheme {
                val snackbar = remember { SnackbarHostState() }
                ScreenColumn {
                    TrainingSpeechContent(sample(), {}, claimed::add, snackbar, {}, factory)
                    SnackbarHost(snackbar)
                }
            }
        }
        compose.onNodeWithContentDescription("Pronounce English term").performClick()
        compose.runOnIdle { assertTrue(player.spoken.isEmpty()) }
        compose.runOnIdle { ready!!.invoke() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf("first" to true), player.spoken) }
    }

    private fun sample(): TrainingState {
        val slots =
            listOf("first", "second").map { term ->
                val card = DeckCard(term, term, "перевод", "The $term term is here.", term, "noun", "A2")
                TrainingSlot(PlannedCard(term, true), card, null, null, null, 0)
            }
        return TrainingState(
            loading = false,
            autoPronunciation = true,
            session = TrainingSession("speech", "deck", slots, 0),
        )
    }

    private class FakeSpeech : SpeechPlayer {
        val spoken = mutableListOf<Pair<String, Boolean>>()
        var unavailable: () -> Unit = {}
        var closed = false

        override fun speak(
            term: String,
            manual: Boolean,
        ) {
            spoken.add(term to manual)
            if (manual) unavailable()
        }

        override fun stop() = Unit

        override fun close() {
            closed = true
        }
    }
}
