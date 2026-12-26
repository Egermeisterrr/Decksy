package dev.egermeister.decksy.presentation.feature.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.feature.onboarding.OnboardingScreen
import dev.egermeister.decksy.presentation.feature.settings.SettingsIntent
import dev.egermeister.decksy.presentation.feature.settings.SettingsScreen
import dev.egermeister.decksy.presentation.feature.settings.SettingsViewModel

@Composable
internal fun SettingsRoute(onboarding: Boolean, back: () -> Unit) {
    val model = hiltViewModel<SettingsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.onIntent(SettingsIntent.Refresh) }
    if (state.readFailed) {
        ScreenColumn {
            Text(stringResource(R.string.settings_read_failed))
            PrimaryButton(stringResource(R.string.retry)) { model.onIntent(SettingsIntent.Refresh) }
        }
    } else if (onboarding) {
        state.settings?.let { OnboardingScreen(it, model::onIntent) }
    } else {
        val context = LocalContext.current
        val version = remember(context) {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }
        SettingsScreen(state, model::onIntent, back, version)
    }
}
