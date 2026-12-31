package dev.egermeister.decksy.presentation

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.home.DeckImportError
import dev.egermeister.decksy.presentation.feature.home.HomeDay
import dev.egermeister.decksy.presentation.feature.home.HomeIntent
import dev.egermeister.decksy.presentation.feature.home.HomeScreen
import dev.egermeister.decksy.presentation.feature.home.HomeState
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun boardStatesAndEmptyDeckInBothThemes() {
        val dark = mutableStateOf(false)
        val state = mutableStateOf(sample(10))
        val importFailed = mutableStateOf(false)
        val intents = mutableListOf<HomeIntent>()
        compose.setContent {
            DecksyTheme(dark.value) {
                if (importFailed.value) {
                    DeckImportError { intents.add(HomeIntent.Refresh) }
                } else {
                    HomeScreen(state.value, intents::add, {})
                }
            }
        }
        listOf(false, true).forEach { theme ->
            listOf(10, 13, 30).forEach { count ->
                compose.runOnIdle {
                    dark.value = theme
                    state.value = sample(count)
                }
                compose.onNodeWithContentDescription("$count of 20 cards today").assertExists()
                val streak =
                    if (count < 20) {
                        "5 days · Today’s goal still in progress"
                    } else {
                        "6 days · Today’s goal reached"
                    }
                compose.onNodeWithContentDescription(streak).assertExists()
                compose.onNodeWithText("7 reviews · 3 new").performScrollTo().assertExists()
                compose
                    .onNodeWithText("Start 10 cards")
                    .performScrollTo()
                    .assertIsEnabled()
                    .performClick()
                screenshot("home-${if (theme) "dark" else "light"}-$count.png")
            }
            compose.runOnIdle {
                state.value = sample(30).copy(seen = 1000, plan = (0..9).map { PlannedCard("$it", false) })
            }
            compose.onNodeWithText("100%").performScrollTo().assertExists()
            compose.onNodeWithText("10 reviews · 0 new").performScrollTo().assertExists()
            compose.runOnIdle { state.value = sample(30).copy(plan = emptyList()) }
            compose.onNodeWithText("No active cards remain.").performScrollTo().assertExists()
            compose.onNodeWithText("Start 0 cards").performScrollTo().assertIsNotEnabled()
            compose.runOnIdle { state.value = HomeState(loading = false, failed = true) }
            compose.onNodeWithText("Retry").performScrollTo().performClick()
            compose.runOnIdle { importFailed.value = true }
            compose.onNodeWithText("The bundled deck is unavailable.").assertExists()
            compose.onNodeWithText("Retry").performClick()
            compose.runOnIdle {
                importFailed.value = false
                state.value = HomeState()
            }
            compose.onNodeWithText("Preparing your deck…").assertExists()
        }
        assertEquals(6, intents.count { it == HomeIntent.Start })
        assertEquals(4, intents.count { it == HomeIntent.Refresh })
    }

    @Test fun practiceSelectionAndConfirmationActions() {
        val state = mutableStateOf(sample(30).copy(mode = PracticeMode.RU_TO_EN))
        val dark = mutableStateOf(false)
        val intents = mutableListOf<HomeIntent>()
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 800.dp))) {
                DecksyTheme(dark.value) { HomeScreen(state.value, intents::add, {}) }
            }
        }
        for (theme in listOf(false, true)) {
            compose.runOnIdle { dark.value = theme }
            val start = compose.onNodeWithText("Start 10 cards").performScrollTo()
            compose.onNodeWithText("RU → EN").assertIsSelected()
            compose.onNodeWithText("7 reviews · 3 new").assertExists()
            screenshot("practice-home-${if (theme) "dark" else "light"}.png")
            val before = start.assertIsEnabled().captureToImage().asAndroidBitmap()
            val deck = compose.onNodeWithText("Everyday English").performScrollTo()
            val tileBefore = deck.assertIsEnabled().captureToImage().asAndroidBitmap()
            compose.runOnIdle { state.value = state.value.copy(switchingMode = true) }
            assertTrue(tileBefore.sameAs(deck.assertIsNotEnabled().captureToImage().asAndroidBitmap()))
            val during = start.performScrollTo().assertIsNotEnabled().captureToImage().asAndroidBitmap()
            assertTrue(before.sameAs(during))
            compose.runOnIdle { state.value = state.value.copy(switchingMode = false, refreshing = true) }
            assertTrue(before.sameAs(start.assertIsNotEnabled().captureToImage().asAndroidBitmap()))
            val tileDuringRefresh = deck.performScrollTo().assertIsNotEnabled().captureToImage().asAndroidBitmap()
            assertTrue(tileBefore.sameAs(tileDuringRefresh))
            compose.runOnIdle { state.value = state.value.copy(refreshing = false) }
        }
        compose.onNodeWithText("Mixed").performClick()
        assertEquals(HomeIntent.Select(PracticeMode.MIXED), intents.last())
        compose.runOnIdle { state.value = state.value.copy(pendingMode = PracticeMode.MIXED) }
        compose.onNodeWithText("Switch practice mode?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(HomeIntent.CancelSwitch, intents.last())
        compose.onNodeWithText("Switch").performClick()
        assertEquals(HomeIntent.ConfirmSwitch, intents.last())
    }

    private fun sample(count: Int): HomeState {
        val monday = LocalDate.of(2030, 1, 7)
        return HomeState(
            loading = false,
            count = count,
            seen = 350,
            total = 1000,
            streak = if (count < 20) 5 else 6,
            week = (0L..6L).map { HomeDay(monday.plusDays(it), it < if (count < 20) 5 else 6) },
            plan = (0..9).map { PlannedCard("$it", it < 3) },
        )
    }

    private fun screenshot(name: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val directory = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        File(directory, name).outputStream().use { output ->
            compose
                .onRoot()
                .captureToImage()
                .asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }
}
