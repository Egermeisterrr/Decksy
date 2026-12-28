package dev.egermeister.decksy.presentation.feature.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.feature.home.DeckImportError
import dev.egermeister.decksy.presentation.feature.home.HomeIntent
import dev.egermeister.decksy.presentation.feature.home.HomeScreen
import dev.egermeister.decksy.presentation.feature.home.HomeViewModel

@Composable
internal fun HomeRoute(
    available: Boolean?,
    retry: () -> Unit,
    settings: () -> Unit,
    training: (String) -> Unit,
    decks: () -> Unit,
    addCard: (String) -> Unit,
) {
    val model = hiltViewModel<HomeViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val openTraining by rememberUpdatedState(training)
    LaunchedEffect(model) { model.effects.collect { openTraining(it.sessionId) } }
    LifecycleResumeEffect(available, model) {
        if (available == true) model.onIntent(HomeIntent.Refresh)
        onPauseOrDispose { model.onIntent(HomeIntent.Pause) }
    }
    if (available == true) {
        HomeScreen(state, model::onIntent, settings, decks) { state.deck?.id?.let(addCard) }
    } else if (available == null) {
        ScreenColumn { Text(stringResource(R.string.loading)) }
    } else {
        DeckImportError(retry)
    }
}
