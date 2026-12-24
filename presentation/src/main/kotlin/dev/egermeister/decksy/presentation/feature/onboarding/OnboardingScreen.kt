package dev.egermeister.decksy.presentation.feature.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.egermeister.decksy.domain.model.settings.StudySettings
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.BrandMark
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.feature.settings.GoalChoices
import dev.egermeister.decksy.presentation.feature.settings.ReminderRoute
import dev.egermeister.decksy.presentation.feature.settings.SettingsIntent
import java.time.LocalTime
import java.time.temporal.ChronoField

@Composable
internal fun OnboardingScreen(settings: StudySettings, onIntent: (SettingsIntent) -> Unit) {
    var goal by rememberSaveable { mutableIntStateOf(settings.dailyGoal) }
    var enabled by rememberSaveable { mutableStateOf(settings.reminderEnabled) }
    var minutes by rememberSaveable { mutableIntStateOf(settings.reminderTime.get(ChronoField.MINUTE_OF_DAY)) }
    ScreenColumn {
        BrandMark()
        Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.displaySmall)
        Text(stringResource(R.string.set_daily_goal), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.cards_per_day))
        GoalChoices(goal) { goal = it }
        ReminderRoute(enabled, LocalTime.MIDNIGHT.plusMinutes(minutes.toLong()), { enabled = it }) {
            minutes =
                it.get(ChronoField.MINUTE_OF_DAY)
        }
        PrimaryButton(stringResource(R.string.start_learning)) {
            onIntent(SettingsIntent.Complete(goal, enabled, LocalTime.MIDNIGHT.plusMinutes(minutes.toLong())))
        }
    }
}
