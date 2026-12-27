package dev.egermeister.decksy.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.settings.SettingsIntent
import dev.egermeister.decksy.presentation.feature.settings.SettingsScreen
import dev.egermeister.decksy.presentation.feature.settings.SettingsState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun themeSelectionIsIndependentOfPronunciation() {
        val settings = mutableStateOf(StudySettings())
        val intents = mutableListOf<SettingsIntent>()
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 840.dp))) {
                DecksyTheme(settings.value.theme == AppTheme.DARK) {
                    SettingsScreen(SettingsState(settings.value), { intents.add(it) }, {}, "1.0.0")
                }
            }
        }
        compose.onNodeWithText("System").assertIsSelected()
        compose.onNodeWithText("Auto pronunciation").assertIsToggleable()
        compose.onNodeWithText("About").assertIsDisplayed()
        compose.onNodeWithText("Version 1.0.0").assertIsDisplayed()
        compose.screenshot("settings-light.png")
        compose.onNodeWithText("Dark").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsIntent.Theme(AppTheme.DARK)), intents)
            settings.value = settings.value.copy(theme = AppTheme.DARK)
        }
        compose.onNodeWithText("Dark").assertIsSelected()
        compose.screenshot("settings-dark.png")
        compose.onNodeWithText("Auto pronunciation").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SettingsIntent.Pronunciation(false), intents.last()) }
    }
}
