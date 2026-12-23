@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming convention.

package dev.egermeister.decksy.presentation.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.egermeister.decksy.domain.AppTheme
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.feature.home.DeckImportError
import dev.egermeister.decksy.presentation.feature.home.HomeIntent
import dev.egermeister.decksy.presentation.feature.home.HomeScreen
import dev.egermeister.decksy.presentation.feature.home.HomeViewModel
import dev.egermeister.decksy.presentation.feature.settings.OnboardingScreen
import dev.egermeister.decksy.presentation.feature.settings.SettingsIntent
import dev.egermeister.decksy.presentation.feature.settings.SettingsScreen
import dev.egermeister.decksy.presentation.feature.settings.SettingsViewModel
import dev.egermeister.decksy.presentation.feature.training.TrainingRoute
import dev.egermeister.decksy.presentation.theme.DecksyTheme
import kotlinx.serialization.Serializable

@Serializable data object Onboarding : NavKey

@Serializable data object Home : NavKey

@Serializable data object Settings : NavKey

@Serializable data class Training(
    val sessionId: String,
) : NavKey

@Serializable data class Results(
    val sessionId: String,
) : NavKey

@Composable
fun DecksyApp(
    onSettingsChanged: suspend () -> Unit,
    onTheme: (Boolean) -> Unit,
    showMessage: (String) -> Unit,
    viewModel: ShellViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dark =
        when (state.settings?.theme ?: AppTheme.SYSTEM) {
            AppTheme.SYSTEM -> isSystemInDarkTheme()
            AppTheme.LIGHT -> false
            AppTheme.DARK -> true
        }
    LaunchedEffect(dark) { onTheme(dark) }
    LaunchedEffect(state.settings) { if (state.settings != null) onSettingsChanged() }
    DecksyTheme(dark) {
        if (state.settingsReadFailed) {
            ScreenColumn {
                Text(stringResource(R.string.settings_read_failed))
                PrimaryButton(stringResource(R.string.retry)) { viewModel.onIntent(ShellIntent.RETRY) }
            }
        } else if (state.settings == null) {
            ScreenColumn { Text(stringResource(R.string.loading)) }
        } else {
            ShellNavigation(state, showMessage) { viewModel.onIntent(ShellIntent.RETRY) }
        }
    }
}

@Composable
private fun ShellNavigation(
    state: ShellState,
    showMessage: (String) -> Unit,
    retry: () -> Unit,
) {
    // NavDisplay may retain an entry while import/settings continue changing.
    val currentState by rememberUpdatedState(state)
    val completed = state.settings?.onboardingCompleted == true
    val stack = rememberNavBackStack(if (completed) Home else Onboarding)
    val home = {
        stack.clear()
        stack.add(Home)
        Unit
    }
    LaunchedEffect(completed) {
        if (completed && Onboarding in stack) home()
        if (!completed && stack.lastOrNull() != Onboarding) {
            stack.clear()
            stack.add(Onboarding)
        }
    }
    NavDisplay(
        backStack = stack,
        onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider = { key ->
            NavEntry(key) {
                when (key) {
                    Onboarding, Settings ->
                        SettingsRoute(key == Onboarding, showMessage) {
                            if (stack.lastOrNull() == Settings) stack.removeLastOrNull()
                        }
                    Home ->
                        HomeRoute(
                            currentState.deckAvailable,
                            retry,
                            settings = { if (stack.lastOrNull() == Home) stack.add(Settings) },
                            training = { id -> if (stack.lastOrNull() == Home) stack.add(Training(id)) },
                        )
                    is Training, is Results -> {
                        StudyRoute(key, home) { destination ->
                            if (stack.lastOrNull() == key) {
                                stack.removeLastOrNull()
                                stack.add(destination)
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SettingsRoute(
    onboarding: Boolean,
    showMessage: (String) -> Unit,
    back: () -> Unit,
) {
    val model = hiltViewModel<SettingsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.onIntent(SettingsIntent.Refresh) }
    val error = stringResource(R.string.save_failed)
    LaunchedEffect(model) { model.effects.collect { showMessage(error) } }
    if (state.readFailed) {
        ScreenColumn {
            Text(stringResource(R.string.settings_read_failed))
            PrimaryButton(stringResource(R.string.retry)) { model.onIntent(SettingsIntent.Refresh) }
        }
    } else if (onboarding) {
        state.settings?.let { OnboardingScreen(it, model::onIntent) }
    } else {
        SettingsScreen(state, model::onIntent, back)
    }
}

@Composable
private fun HomeRoute(
    available: Boolean?,
    retry: () -> Unit,
    settings: () -> Unit,
    training: (String) -> Unit,
) {
    val model = hiltViewModel<HomeViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val openTraining by rememberUpdatedState(training)
    LaunchedEffect(model) { model.effects.collect { openTraining(it.sessionId) } }
    LaunchedEffect(available) { if (available == true) model.onIntent(HomeIntent.Refresh) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (available == true) model.onIntent(HomeIntent.Refresh)
    }
    if (available == true) {
        HomeScreen(state, model::onIntent, settings)
    } else if (available == null) {
        ScreenColumn { Text(stringResource(R.string.loading)) }
    } else {
        DeckImportError(retry)
    }
}

@Composable
private fun StudyRoute(
    key: NavKey,
    home: () -> Unit,
    replace: (NavKey) -> Unit,
) {
    val id = if (key is Training) key.sessionId else (key as Results).sessionId
    TrainingRoute(id, key is Results, home, destination = { nextId, results ->
        replace(if (results) Results(nextId) else Training(nextId))
    })
}
