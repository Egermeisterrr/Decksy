package dev.egermeister.decksy.presentation.feature.decks

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardChangeResult
import dev.egermeister.decksy.domain.repository.DeckManagementRepository
import dev.egermeister.decksy.domain.repository.DeckRepository
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@HiltViewModel
internal class DecksViewModel @Inject constructor(
    private val management: DeckManagementRepository,
    private val repository: DeckRepository,
) : BaseViewModel<DecksState, DecksIntent, DeckDestination>(DecksState()) {
    private var target: DecksIntent.Load? = null
    private var observation: Job? = null

    override fun onIntent(intent: DecksIntent) {
        when (intent) {
            is DecksIntent.Load -> if (target != intent) observe(intent)
            DecksIntent.Retry -> target?.let(::observe)
            is DecksIntent.Select -> write {
                check(management.select(intent.deckId))
                effectChannel.send(DeckDestination.Back)
            }
            is DecksIntent.Restore -> write {
                management.restore(requireDeckId(), intent.entry.card.id, intent.entry.direction)
            }
            is DecksIntent.ShowDialog -> if (!state.value.busy) updateDialog(intent.dialog)
            DecksIntent.Dismiss -> if (!state.value.busy) {
                updateDialog((state.value.dialog as? DeckDialog.EndSession)?.previous)
            }
            DecksIntent.Confirm -> state.value.dialog?.let { dialog -> write { confirm(dialog) } }
        }
    }

    private fun updateDialog(dialog: DeckDialog?) {
        mutableState.value = state.value.copy(dialog = dialog, writeFailed = false)
    }

    @Suppress("TooGenericExceptionCaught") // Storage failures are shown with a retry action.
    private fun observe(load: DecksIntent.Load) {
        val firstLoad = target != load
        target = load
        observation?.cancel()
        mutableState.value = state.value.copy(loading = true, readFailed = false)
        observation = viewModelScope.launch {
            try {
                val id = load.deckId
                if (id == null) {
                    management.observeDecks().collect {
                        mutableState.value = state.value.copy(decks = it, loading = false)
                    }
                } else {
                    observeDetails(id, firstLoad && load.addCard)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("DecksyDecks", "Could not read decks", error)
                mutableState.value = state.value.copy(loading = false, readFailed = true)
            }
        }
    }

    private suspend fun observeDetails(id: String, openEditor: Boolean) {
        combine(management.observeDeck(id), repository.observeCards(id), management.observeExcluded(id), ::DeckDetails)
            .collect {
                val dialog = if (openEditor && state.value.loading && it.deck?.personal == true) {
                    DeckDialog.EditCard()
                } else {
                    state.value.dialog
                }
                mutableState.value = state.value.copy(details = it, dialog = dialog, loading = false)
            }
    }

    @Suppress("TooGenericExceptionCaught") // Keep editor input so a failed write can be retried.
    private fun write(action: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.value = state.value.copy(busy = true, writeFailed = false)
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("DecksyDecks", "Could not save deck changes", error)
                mutableState.value = state.value.copy(writeFailed = true)
            } finally {
                mutableState.value = state.value.copy(busy = false)
            }
        }
    }

    private suspend fun confirm(dialog: DeckDialog) {
        when (dialog) {
            is DeckDialog.Name -> saveDeckName(dialog.name)
            is DeckDialog.DeleteDeck -> {
                check(management.delete(dialog.deck.id))
                updateDialog(null)
                effectChannel.send(DeckDestination.Back)
            }
            is DeckDialog.EditCard -> changeCard(CardChange.Save(dialog.id, dialog.text), dialog)
            is DeckDialog.DeleteCard -> changeCard(CardChange.Delete(dialog.id), dialog)
            is DeckDialog.EndSession -> changeCard(dialog.change, dialog.previous, dialog.sessionId)
        }
    }

    private suspend fun saveDeckName(name: String) {
        val id = target?.deckId
        if (id == null) {
            val created = management.create(name)
            updateDialog(null)
            effectChannel.send(DeckDestination.Details(created))
        } else {
            check(management.rename(id, name))
            updateDialog(null)
        }
    }

    private suspend fun changeCard(change: CardChange, previous: DeckDialog, confirmedSessionId: String? = null) {
        when (val result = management.changeCard(requireDeckId(), change, confirmedSessionId)) {
            CardChangeResult.Saved -> updateDialog(null)
            CardChangeResult.Unavailable -> error("The card or deck is unavailable")
            is CardChangeResult.ConfirmEndSession -> {
                updateDialog(DeckDialog.EndSession(change, result.sessionId, previous))
            }
        }
    }

    private fun requireDeckId(): String = requireNotNull(target?.deckId)
}
