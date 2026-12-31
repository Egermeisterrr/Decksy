package dev.egermeister.decksy.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.GoalOutcome
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.SessionResults
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.model.training.TrainingSlot
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.training.ResultsScreen
import dev.egermeister.decksy.presentation.feature.training.SessionReview
import dev.egermeister.decksy.presentation.feature.training.TrainingIntent
import dev.egermeister.decksy.presentation.feature.training.TrainingScreen
import dev.egermeister.decksy.presentation.feature.training.TrainingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainingScreenTest {
    @get:Rule val compose = createComposeRule()

    // Keep the side/speaker/summary journey in one composition to catch state leakage.
    @Suppress("LongMethod")
    @Test
    fun cardSidesSpeakerAndResultsInBothThemes() {
        val dark = mutableStateOf(false)
        val state = mutableStateOf(sample())
        val results = mutableStateOf<SessionResults?>(null)
        val intents = mutableListOf<TrainingIntent>()
        var speech = 0
        var done = 0
        var more = 0
        compose.setContent {
            // This case verifies the normal row, independently of the emulator's width/font settings.
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 800.dp)) then
                    DeviceConfigurationOverride.FontScale(1f),
            ) {
                DecksyTheme(dark.value) {
                    ScreenColumn {
                        val summary = results.value
                        if (summary == null) {
                            TrainingScreen(state.value, { intent ->
                                intents.add(intent)
                                if (intent is TrainingIntent.Flip) {
                                    state.value = state.value.copy(back = !state.value.back)
                                }
                            }, { speech++ }, {})
                        } else {
                            ResultsScreen(summary, false, { done++ }, { more++ }, 10, {})
                        }
                    }
                }
            }
        }
        listOf(false, true).forEach { theme ->
            compose.runOnIdle {
                dark.value = theme
                results.value = null
                state.value = sample()
            }
            compose.onNodeWithText("позволить себе").assertDoesNotExist()
            compose.onNodeWithText("Got it").assertDoesNotExist()
            compose.onNodeWithContentDescription("Pronounce English term").performScrollTo().performClick()
            compose.onNodeWithText("Tap to flip").assertExists()
            compose.screenshot("training-${if (theme) "dark" else "light"}-front.png")
            compose.onNodeWithText("afford", useUnmergedTree = true).performScrollTo().performClick()
            compose.onNodeWithText("позволить себе").assertExists()
            compose.onNodeWithText("I cannot afford a new car yet.").assertExists()
            compose.onNodeWithText("I already know this word").assertDoesNotExist()
            compose.onNodeWithText("Got it").performScrollTo().assertIsDisplayed()
            val ratingTops =
                listOf("Again", "Hard", "Got it").map {
                    compose
                        .onNodeWithText(it)
                        .fetchSemanticsNode()
                        .boundsInRoot.top
                }
            assertTrue("Default-size ratings must share one row", ratingTops.max() - ratingTops.min() < 1f)
            compose.screenshot("training-${if (theme) "dark" else "light"}-back.png")
            compose.onNodeWithContentDescription("Pronounce English term").performScrollTo().performClick()
            compose.onNodeWithText("Got it").performScrollTo().performClick()
            listOf(10, 20, 30).forEach { count ->
                compose.runOnIdle { results.value = summary(count) }
                val heading =
                    when (count) {
                        10 -> "Nice work!"
                        20 -> "Goal reached!"
                        else -> "Great job!"
                    }
                compose.onNodeWithText(heading).performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("$count of 20 cards today").assertExists()
                compose.onNodeWithText("Already known").assertDoesNotExist()
                compose.onNodeWithText("Done").performScrollTo().performClick()
                compose.onNodeWithText("10 more cards").performScrollTo().performClick()
                compose.screenshot("results-${if (theme) "dark" else "light"}-$count.png")
            }
            compose.runOnIdle {
                val answers = mapOf(Answer.AGAIN to 2, Answer.HARD to 3, Answer.GOT_IT to 4, Answer.KNOWN to 1)
                results.value = summary(20).copy(answers = answers)
            }
            compose.onNodeWithText("Already known").performScrollTo().assertIsDisplayed()
        }
        assertEquals(4, speech)
        assertEquals(2, intents.count { it is TrainingIntent.Flip })
        assertEquals(2, intents.count { it is TrainingIntent.Submit })
        assertEquals(6, done)
        assertEquals(6, more)
    }

    @Test fun onlyNonemptyMistakeRowsOpenReviewInBothThemes() {
        val dark = mutableStateOf(false)
        val filter = mutableStateOf<Answer?>(null)
        val slot = sample().session!!.slots.single().copy(answer = Answer.AGAIN)
        val state = TrainingState(session = TrainingSession("session", "deck", listOf(slot), 1))
        val answers = mapOf(Answer.AGAIN to 1, Answer.HARD to 0, Answer.GOT_IT to 0, Answer.KNOWN to 0)
        val summary = mutableStateOf(summary(10).copy(answers = answers))
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 800.dp))) {
                DecksyTheme(dark.value) {
                    ScreenColumn {
                        val answer = filter.value
                        if (answer == null) {
                            ResultsScreen(summary.value, false, {}, {}, 10) { filter.value = it }
                        } else {
                            SessionReview(state, answer, { filter.value = null }, rememberScrollState())
                        }
                    }
                }
            }
        }
        listOf(false, true).forEach { theme ->
            val mode = if (theme) "dark" else "light"
            compose.runOnIdle { dark.value = theme }
            compose.onNodeWithText("Hard").assertHasNoClickAction()
            compose.onNodeWithText("Got it").assertHasNoClickAction()
            compose.screenshot("summary-$mode.png")
            compose.onNodeWithText("Again").performScrollTo().performClick()
            compose.onNodeWithText("позволить себе").assertExists()
            compose.onNodeWithText("Got it").assertDoesNotExist()
            compose.screenshot("review-$mode.png")
            compose.onNodeWithText("Back to results").performScrollTo().performClick()
            compose.onNodeWithText("Done").assertExists()
            compose.onNodeWithText("10 more cards").assertExists()
        }
        compose.runOnIdle { summary.value = summary.value.copy(answers = answers + (Answer.AGAIN to 0)) }
        compose.onNodeWithText("Again").assertHasNoClickAction()
    }

    @Test fun reverseFrontHidesEnglishAndKeepsHintThroughFlips() {
        val dark = mutableStateOf(false)
        val card = DeckCard(
            "id",
            "introduce",
            "представлять",
            "Let me introduce my friend Sam.",
            "introduce",
            "verb",
            "B1",
            "друга при знакомстве",
        )
        val slot = TrainingSlot(PlannedCard("id", true, Direction.RU_TO_EN), card, null, null, null, 0)
        val state = mutableStateOf(sample().copy(session = TrainingSession("id", "deck", listOf(slot), 0)))
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 800.dp))) {
                DecksyTheme(dark.value) {
                    ScreenColumn {
                        TrainingScreen(state.value, {
                            if (it is TrainingIntent.Flip) state.value = state.value.copy(back = !state.value.back)
                            if (it is TrainingIntent.RevealHint) {
                                val session = requireNotNull(state.value.session)
                                state.value = state.value.copy(
                                    session = session.copy(slots = listOf(slot.copy(hintRevealed = true))),
                                )
                            }
                        }, {}, {})
                    }
                }
            }
        }
        for (theme in listOf(false, true)) {
            val mode = if (theme) "dark" else "light"
            compose.runOnIdle {
                dark.value = theme
                val session = requireNotNull(state.value.session)
                state.value = state.value.copy(session = session.copy(id = mode, slots = listOf(slot)), back = false)
            }
            compose.mainClock.advanceTimeBy(1000)
            compose.onNodeWithText(card.reverseHint!!).assertExists()
            compose.onNodeWithText(card.term, useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithText(card.example, useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithContentDescription("Pronounce English term").assertDoesNotExist()
            compose.screenshot("practice-$mode-front.png")
            compose.onNodeWithText("Hint").performClick()
            compose.onNodeWithText("i _ _ _ _ _ _ _ _").assertExists()
            compose.screenshot("practice-$mode-hint.png")
            compose.onNodeWithText("Tap to flip").performClick()
            compose.onNodeWithText(card.example).assertExists()
            compose.onNodeWithContentDescription("Pronounce English term").assertIsEnabled()
            compose.onNodeWithText("Got it").assertIsEnabled()
            compose.screenshot("practice-$mode-back.png")
            compose.onNodeWithText(card.term).performClick()
            compose.onNodeWithText("i _ _ _ _ _ _ _ _").assertExists()
        }
    }

    @Test
    fun pressingCardKeepsSurfaceAndRoundedCornersUnchangedOnBothSides() {
        val state = mutableStateOf(sample())
        compose.setContent {
            DecksyTheme(darkTheme = true) {
                ScreenColumn {
                    TrainingScreen(state.value, { intent ->
                        if (intent is TrainingIntent.Flip) state.value = state.value.copy(back = !state.value.back)
                    }, {}, {})
                }
            }
        }
        listOf("Tap to flip", "позволить себе").forEach { side ->
            val card = compose.onNodeWithText(side).performScrollTo()
            val idle = card.captureToImage().asAndroidBitmap()
            card.performTouchInput { down(centerLeft + androidx.compose.ui.geometry.Offset(24f, 0f)) }
            // RenderThread runs the press indication on wall time.
            android.os.SystemClock.sleep(400)
            val pressed = card.captureToImage().asAndroidBitmap()
            compose.mainClock.autoAdvance = false
            card.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(80)
            compose.screenshot("flip-${if (state.value.back) "to-back" else "to-front"}.png", settle = false)
            compose.mainClock.autoAdvance = true
            assertTrue("Unexpected press overlay on $side", idle.sameAs(pressed))
        }
        compose.onNodeWithText("Tap to flip").assertExists()
    }

    private fun sample(): TrainingState {
        val card =
            DeckCard(
                "card",
                "afford",
                "позволить себе",
                "I cannot afford a new car yet.",
                "afford",
                "verb",
                "B1",
            )
        return TrainingState(
            loading = false,
            session =
            TrainingSession(
                "session",
                "deck",
                listOf(TrainingSlot(PlannedCard(card.id, true), card, null, null, null, 0)),
                0,
            ),
        )
    }

    @Test fun longCardRemainsReadableAndGradableWithLargeTextInBothThemes() {
        val dark = mutableStateOf(false)
        val original = sample()
        val slot = original.session!!.slots.single()
        val card =
            slot.content.copy(
                term = "take something into account",
                translation = "принимать что-либо во внимание, учитывать обстоятельства",
                example = "Please take something into account before making your final decision.",
                highlight = "take something into account",
            )
        val initial = original.copy(session = original.session!!.copy(slots = listOf(slot.copy(content = card))))
        val state = mutableStateOf(initial)
        val submitted = mutableListOf<Answer>()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
                DecksyTheme(dark.value) {
                    Box(Modifier.width(320.dp)) {
                        ScreenColumn {
                            TrainingScreen(state.value, { intent ->
                                when (intent) {
                                    is TrainingIntent.Flip -> state.value = state.value.copy(back = !state.value.back)
                                    is TrainingIntent.Submit -> submitted.add(intent.answer)
                                    else -> Unit
                                }
                            }, {}, {})
                        }
                    }
                }
            }
        }
        listOf(false, true).forEach { theme ->
            compose.runOnIdle {
                dark.value = theme
                state.value = initial
            }
            compose.onNodeWithText(card.translation, useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithText(card.example, useUnmergedTree = true).assertDoesNotExist()
            assertReadable(card.term)
            compose.onNodeWithText(card.term, useUnmergedTree = true).performClick()
            assertReadable(card.translation)
            assertReadable(card.example)
            compose.onNodeWithText("Again").performScrollTo()
            compose.screenshot("training-${if (theme) "dark" else "light"}-large-text.png")
            listOf("Again", "Hard", "Got it").forEach {
                assertReadable(it, singleLine = true)
            }
            compose.onNodeWithText("Got it").performScrollTo()
            compose.screenshot("training-${if (theme) "dark" else "light"}-large-text.png")
            compose.onNodeWithText("Got it").performClick()
        }
        assertEquals(listOf(Answer.GOT_IT, Answer.GOT_IT), submitted)
    }

    private fun assertReadable(text: String, singleLine: Boolean = false) {
        val node = compose.onNodeWithText(text, useUnmergedTree = true)
        node.performScrollTo().assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Missing text layout: $text", layouts.isNotEmpty())
        layouts.forEach {
            assertFalse("Clipped text: $text", it.didOverflowHeight)
            assertEquals("Truncated text: $text", text.length, it.getLineEnd(it.lineCount - 1))
            for (line in 0 until it.lineCount) {
                assertFalse("Ellipsized text: $text", it.isLineEllipsized(line))
            }
            if (singleLine) assertEquals("Fragmented rating label: $text", 1, it.lineCount)
        }
    }

    @Test fun outgoingSpeakerIsDisabledDuringTheCardSlide() {
        val first = sample().session!!.slots.single()
        val second =
            first.copy(
                card = first.card.copy(cardId = "second"),
                content = first.content.copy(id = "second", term = "second"),
            )
        val session = TrainingSession("session", "deck", listOf(first, second), 0)
        val state = mutableStateOf(sample().copy(session = session))
        var spoken = 0
        compose.setContent {
            DecksyTheme { ScreenColumn { TrainingScreen(state.value, {}, { spoken++ }, {}) } }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { state.value = state.value.copy(session = state.value.session!!.copy(nextSlot = 1)) }
        compose.mainClock.advanceTimeBy(32)
        val speaker = hasContentDescription("Pronounce English term")
        compose.onNode(speaker and hasAnyAncestor(hasText("afford"))).assertIsNotEnabled().performClick()
        compose.onNode(speaker and hasAnyAncestor(hasText("second"))).assertIsEnabled()
        compose.runOnIdle { assertEquals(0, spoken) }
        compose.mainClock.autoAdvance = true
    }

    private fun summary(count: Int) = SessionResults(
        when (count) {
            10 -> GoalOutcome.BELOW
            20 -> GoalOutcome.REACHED
            else -> GoalOutcome.EXTRA
        },
        count,
        20,
        if (count < 20) 5 else 6,
        mapOf(Answer.AGAIN to 2, Answer.HARD to 3, Answer.GOT_IT to 5, Answer.KNOWN to 0),
    )
}
