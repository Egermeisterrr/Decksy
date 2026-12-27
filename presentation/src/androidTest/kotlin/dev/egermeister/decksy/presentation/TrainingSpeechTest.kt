package dev.egermeister.decksy.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.model.training.TrainingSlot
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.training.SessionReview
import dev.egermeister.decksy.presentation.feature.training.TrainingIntent
import dev.egermeister.decksy.presentation.feature.training.TrainingSpeechContent
import dev.egermeister.decksy.presentation.feature.training.TrainingState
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
        compose.onNodeWithText("Got it").performScrollTo().performClick()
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
                    TrainingSpeechContent(sample(), {}, claimed::add, {}, factory)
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

    @Test fun unavailableSpeechDoesNotWaitForOrDismissExclusionUndo() {
        val state = mutableStateOf(sample())
        val player = FakeSpeech()
        var ready: (() -> Unit)? = null
        var restored = false
        val factory =
            SpeechFactory { _, initialized, unavailable ->
                ready = initialized
                player.unavailable = unavailable
                player
            }
        compose.setContent {
            DecksyTheme {
                val snackbar = remember { SnackbarHostState() }
                LaunchedEffect(state.value.undo) {
                    if (state.value.undo != null &&
                        snackbar.showSnackbar("Marked as known", "Undo") == SnackbarResult.ActionPerformed
                    ) {
                        state.value = sample()
                        restored = true
                    }
                }
                ScreenColumn {
                    TrainingSpeechContent(state.value, { intent ->
                        if (intent is TrainingIntent.Submit && intent.answer == Answer.KNOWN) {
                            val session = state.value.session!!
                            state.value =
                                state.value.copy(
                                    session =
                                    session.copy(
                                        nextSlot = 1,
                                        slots =
                                        session.slots.mapIndexed { index, slot ->
                                            if (index == 0) {
                                                slot.copy(answer = Answer.KNOWN, undoAvailable = true)
                                            } else {
                                                slot
                                            }
                                        },
                                    ),
                                )
                        }
                    }, { false }, {}, factory)
                    SnackbarHost(snackbar)
                }
            }
        }
        compose.runOnIdle { ready!!.invoke() }
        compose.onNodeWithText("I already know this word").performScrollTo().performClick()
        compose.onNodeWithText("Undo").assertExists()
        compose.onNodeWithContentDescription("Pronounce English term").performClick()
        compose
            .onNodeWithText(
                "Offline English speech is unavailable. You can keep learning and " +
                    "install an English voice in system settings.",
            ).assertExists()
        compose.onNodeWithText("Undo").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(restored) }
    }

    @Test fun reviewSpeaksOnlyOnRequestAndUnavailableSpeechDoesNotBlockNavigation() {
        val session = sample().session!!
        val completed = session.copy(nextSlot = 2, slots = session.slots.map { it.copy(answer = Answer.HARD) })
        val player = FakeSpeech()
        val factory = SpeechFactory { _, ready, unavailable ->
            player.unavailable = unavailable
            ready()
            player
        }
        compose.setContent {
            DecksyTheme {
                ScreenColumn {
                    SessionReview(sample().copy(session = completed), Answer.HARD, {}, rememberScrollState(), factory)
                }
            }
        }
        compose.runOnIdle { assertTrue(player.spoken.isEmpty()) }
        compose.onNodeWithContentDescription("Pronounce English term").performScrollTo().performClick()
        compose.onNodeWithText("Offline English speech is unavailable", substring = true).assertExists()
        compose.onNodeWithText("Next").performScrollTo().performClick()
        compose.onNodeWithText("second").assertExists()
        compose.onNodeWithText("Offline English speech is unavailable", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Pronounce English term").performScrollTo().performClick()
        compose.onNodeWithText("Previous").performScrollTo().performClick()
        compose.onNodeWithText("first").assertExists()
        compose.runOnIdle { assertEquals(listOf("first" to true, "second" to true), player.spoken) }
    }

    @Test fun mixedSpeaksOnFirstReverseRevealThenOnForwardEntry() {
        val session = requireNotNull(sample().session)
        val first = session.slots.first()
        val reverse = first.copy(card = first.card.copy(direction = Direction.RU_TO_EN))
        val mixed = session.copy(slots = listOf(reverse, session.slots.last()))
        val state = mutableStateOf(sample().copy(session = mixed))
        val player = FakeSpeech()
        val claims = mutableSetOf<SlotIdentity>()
        val factory = SpeechFactory { _, ready, _ ->
            ready()
            player
        }
        compose.setContent {
            DecksyTheme {
                ScreenColumn { TrainingSpeechContent(state.value, {}, claims::add, {}, factory) }
            }
        }
        compose.onNodeWithText("Hint").performClick()
        compose.runOnIdle { assertTrue(player.spoken.isEmpty()) }
        repeat(2) {
            compose.runOnIdle { state.value = state.value.copy(back = true) }
            compose.runOnIdle { assertEquals(listOf("first" to false), player.spoken) }
            compose.runOnIdle { state.value = state.value.copy(back = false) }
        }
        compose.runOnIdle { state.value = state.value.copy(session = mixed.copy(nextSlot = 1)) }
        compose.runOnIdle { assertEquals(listOf("first" to false, "second" to false), player.spoken) }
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

    @Test fun unavailableMessageFollowsTheSpeakerAfterScrollingWithLargeText() {
        val initial = sample()
        val session = initial.session!!
        val longCard =
            session.slots.first().content.copy(
                term = "take something important into account before making a decision",
            )
        val state =
            initial.copy(
                session =
                session.copy(
                    slots =
                    session.slots.mapIndexed { index, slot ->
                        if (index == 0) slot.copy(content = longCard) else slot
                    },
                ),
            )
        val player = FakeSpeech()
        var ready: (() -> Unit)? = null
        val factory =
            SpeechFactory { _, initialized, unavailable ->
                ready = initialized
                player.unavailable = unavailable
                player
            }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
                DecksyTheme {
                    Box(Modifier.height(320.dp)) {
                        ScreenColumn { TrainingSpeechContent(state, {}, { false }, {}, factory) }
                    }
                }
            }
        }
        compose.runOnIdle { ready!!.invoke() }
        compose.onNodeWithText("I already know this word").performScrollTo()
        compose.onNodeWithContentDescription("Pronounce English term").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "Offline English speech is unavailable. You can keep learning and " +
                    "install an English voice in system settings.",
                useUnmergedTree = true,
            ).assertIsDisplayed()
        val scroll = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        assertTrue(scroll.config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
    }

    private class FakeSpeech : SpeechPlayer {
        val spoken = mutableListOf<Pair<String, Boolean>>()
        var unavailable: () -> Unit = {}
        var closed = false

        override fun speak(term: String, manual: Boolean) {
            spoken.add(term to manual)
            if (manual) unavailable()
        }

        override fun stop() = Unit

        override fun close() {
            closed = true
        }
    }
}
