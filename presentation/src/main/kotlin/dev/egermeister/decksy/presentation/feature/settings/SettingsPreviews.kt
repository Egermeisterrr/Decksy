package dev.egermeister.decksy.presentation.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.onboarding.OnboardingScreen

@Preview(name = "Onboarding light", showBackground = true)
@Composable
private fun OnboardingLight() {
    DecksyTheme(false) { OnboardingScreen(StudySettings()) {} }
}

@Preview(name = "Onboarding dark", showBackground = true)
@Composable
private fun OnboardingDark() {
    DecksyTheme(true) { OnboardingScreen(StudySettings()) {} }
}

@Preview(name = "Settings light reminders off", showBackground = true)
@Composable
private fun SettingsLight() {
    DecksyTheme(false) { SettingsScreen(SettingsState(StudySettings()), {}, {}, "1.0.0") }
}

@Preview(name = "Settings dark reminders on", showBackground = true, fontScale = 1.5f)
@Composable
private fun SettingsDark() {
    DecksyTheme(true) { SettingsScreen(SettingsState(StudySettings(reminderEnabled = true)), {}, {}, "1.0.0") }
}
