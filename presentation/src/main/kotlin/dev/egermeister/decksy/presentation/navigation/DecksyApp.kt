package dev.egermeister.decksy.presentation.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.egermeister.decksy.domain.model.settings.AppTheme
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme
import dev.egermeister.decksy.presentation.feature.decks.DecksRoute
import dev.egermeister.decksy.presentation.feature.home.HomeRoute
import dev.egermeister.decksy.presentation.feature.settings.SettingsRoute
import dev.egermeister.decksy.presentation.feature.training.TrainingRoute

@Composable
fun DecksyApp(onTheme: (Boolean) -> Unit, showMessage: (String) -> Unit) {
    val viewModel = hiltViewModel<ShellViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dark =
        when (state.settings?.theme ?: AppTheme.SYSTEM) {
            AppTheme.SYSTEM -> isSystemInDarkTheme()
            AppTheme.LIGHT -> false
            AppTheme.DARK -> true
        }
    val saveError = stringResource(R.string.save_failed)
    LaunchedEffect(state.settingsWriteFailed) {
        if (state.settingsWriteFailed) {
            showMessage(saveError)
            viewModel.onIntent(ShellIntent.DISMISS_WRITE_FAILURE)
        }
    }
    LaunchedEffect(dark) { onTheme(dark) }
    val reminderSettings = state.settings?.let { Triple(it.onboardingCompleted, it.reminderEnabled, it.reminderTime) }
    LifecycleResumeEffect(reminderSettings, state.settingsReadFailed) {
        if (reminderSettings != null) viewModel.onIntent(ShellIntent.RECONCILE_REMINDERS)
        onPauseOrDispose { }
    }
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
private fun ShellNavigation(state: ShellState, showMessage: (String) -> Unit, retry: () -> Unit) {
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
            NavEntry(key) { ShellDestination(key, currentState, stack, retry, home) }
        },
    )
}

@Composable
private fun ShellDestination(
    key: NavKey,
    state: ShellState,
    stack: MutableList<NavKey>,
    retry: () -> Unit,
    home: () -> Unit,
) {
    val back = {
        if (stack.lastOrNull() == key) stack.removeLastOrNull()
        Unit
    }
    val open: (NavKey) -> Unit = { if (stack.lastOrNull() == key) stack.add(it) }
    when (key) {
        Onboarding, Settings -> SettingsRoute(key == Onboarding) {
            if (key == Settings) back()
        }
        Home -> HomeRoute(
            state.deckAvailable,
            retry,
            settings = { open(Settings) },
            training = { open(Training(it)) },
            decks = { open(DeckList) },
            addCard = { open(DeckDetail(it, addCard = true)) },
        )
        DeckList, is DeckDetail -> {
            val detail = key as? DeckDetail
            DecksRoute(detail?.deckId, detail?.addCard == true, back, details = { open(DeckDetail(it)) })
        }
        is Training, is Results -> StudyRoute(key, home) { destination ->
            if (stack.lastOrNull() == key) {
                back()
                stack.add(destination)
            }
        }
    }
}

@Composable
private fun StudyRoute(key: NavKey, home: () -> Unit, replace: (NavKey) -> Unit) {
    val id = if (key is Training) key.sessionId else (key as Results).sessionId
    TrainingRoute(id, key is Results, home, destination = { nextId, results ->
        replace(if (results) Results(nextId) else Training(nextId))
    })
}
