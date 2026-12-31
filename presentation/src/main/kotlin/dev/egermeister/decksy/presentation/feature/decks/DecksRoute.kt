package dev.egermeister.decksy.presentation.feature.decks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun DecksRoute(deckId: String?, addCard: Boolean, back: () -> Unit, details: (String) -> Unit) {
    val model = hiltViewModel<DecksViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val onBack by rememberUpdatedState(back)
    val onDetails by rememberUpdatedState(details)
    LaunchedEffect(model, deckId, addCard) { model.onIntent(DecksIntent.Load(deckId, addCard)) }
    LaunchedEffect(model) {
        model.effects.collect { effect ->
            when (effect) {
                DeckDestination.Back -> onBack()
                is DeckDestination.Details -> onDetails(effect.deckId)
            }
        }
    }
    if (deckId == null) {
        DeckListScreen(state, back, details, model::onIntent)
    } else {
        DeckDetailScreen(state, back, model::onIntent)
    }
    state.dialog?.let { DeckEditor(it, state.busy, state.writeFailed, model::onIntent) }
}
