package dev.egermeister.decksy.presentation.feature.training

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.usecase.sessionResults
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@HiltViewModel
internal class TrainingViewModel @Inject constructor(
    private val training: TrainingRepository,
    private val settings: SettingsRepository,
    private val saved: SavedStateHandle,
) : BaseViewModel<TrainingState, TrainingIntent, Unit>(
    TrainingState(nextSessionId = saved["next_session"], goHome = saved["go_home"] ?: false),
) {
    private var observation: Job? = null
    private var sessionId: String? = null
    private val mutationLock = Mutex()
    private var pendingMutations = 0

    override fun onIntent(intent: TrainingIntent) {
        when (intent) {
            is TrainingIntent.Load -> observe(intent.id)
            is TrainingIntent.Flip -> {
                val state = mutableState.value
                if (!state.busy && state.identity == intent.slot) {
                    mutableState.value = state.copy(back = !state.back)
                }
            }
            is TrainingIntent.RevealHint -> revealHint(intent.slot)
            is TrainingIntent.Submit -> submit(intent)
            is TrainingIntent.Undo -> changeUndo(intent.slot, restore = true)
            is TrainingIntent.DismissUndo -> changeUndo(intent.slot, restore = false)
            TrainingIntent.Exit ->
                mutate(queued = true) {
                    mutableState.value.undo?.let { training.dismissUndo(it) }
                    saved["go_home"] = true
                    mutableState.value = mutableState.value.copy(goHome = true)
                }
            TrainingIntent.Continue -> continueSession()
        }
    }

    /** Called only after speech is initialized and the route is resumed. Saved across recreation. */
    fun claimAutoplay(slot: SlotIdentity): Boolean {
        val key = "${slot.sessionId}:${slot.index}:${slot.attempt}"
        val eligible = mutableState.value.identity == slot && mutableState.value.autoPronunciation
        if (!eligible || saved.get<String>("spoken") == key) return false
        saved["spoken"] = key
        return true
    }

    private fun revealHint(slot: SlotIdentity) {
        val state = mutableState.value
        if (state.identity != slot || state.back || state.current?.hintRevealed == true) return
        mutate { training.revealHint(slot) }
    }

    private fun submit(intent: TrainingIntent.Submit) {
        val state = mutableState.value
        if (state.identity != intent.slot || (intent.answer != Answer.KNOWN && !state.back)) return
        mutate(rating = true) { training.submit(intent.slot, intent.answer) }
    }

    private fun continueSession() {
        val state = mutableState.value
        if (state.session?.completed != true || state.nextSessionId != null) return
        mutate {
            val next = training.start(state.session.deckId)
            saved["next_session"] = next?.id
            saved["go_home"] = next == null
            mutableState.value = mutableState.value.copy(nextSessionId = next?.id, goHome = next == null)
        }
    }

    private fun changeUndo(slot: SlotIdentity, restore: Boolean) {
        mutate(queued = true, onFailure = {
            val state = mutableState.value
            if (state.undo == slot) {
                mutableState.value = state.copy(undoPromptRevision = state.undoPromptRevision + 1)
            }
        }) {
            if (mutableState.value.undo == slot) {
                if (restore) training.undoExclusion(slot) else training.dismissUndo(slot)
            }
        }
    }

    // Storage implementations may throw database or I/O errors; cancellation remains cooperative.
    @Suppress("TooGenericExceptionCaught")
    private fun observe(id: String) {
        if (sessionId == id && observation?.isActive == true) return
        sessionId = id
        observation?.cancel()
        observation =
            viewModelScope.launch {
                try {
                    combine(training.observeSnapshot(id), settings.settings) { snapshot, preferences ->
                        snapshot to preferences
                    }.collect { (snapshot, preferences) ->
                        val session = snapshot.session
                        val state = mutableState.value
                        val changed =
                            state.session?.nextSlot != session?.nextSlot ||
                                state.current?.attempt != session?.slots?.getOrNull(session.nextSlot)?.attempt
                        mutableState.value =
                            state.copy(
                                loading = false,
                                failed = false,
                                session = session,
                                back = if (changed) false else state.back,
                                autoPronunciation = preferences.autoPronunciation,
                                results = session?.takeIf { it.completed }?.let {
                                    sessionResults(it, snapshot.progress)
                                },
                                nextPlanSize = snapshot.nextPlanSize,
                                goHome = state.goHome || session == null,
                            )
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("DecksyTraining", "Could not read session", error)
                    mutableState.value = mutableState.value.copy(loading = false, failed = true)
                }
            }
    }

    // Hold the gate until the committed cursor has been read, even if Flow delivery is delayed.
    @Suppress("TooGenericExceptionCaught")
    private fun mutate(
        queued: Boolean = false,
        rating: Boolean = false,
        onFailure: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        val currentState = mutableState.value
        if (currentState.goHome) return
        val blocked = currentState.busy && !queued
        val staleRating = rating && currentState.failed
        if (blocked || staleRating) return
        pendingMutations++
        mutableState.value = mutableState.value.copy(busy = true, actionWriteFailed = false)
        viewModelScope.launch {
            try {
                mutationLock.withLock {
                    if (mutableState.value.goHome) return@withLock
                    val before = mutableState.value
                    mutableState.value =
                        before.copy(
                            actionWriteFailed = false,
                            ratingWriteFailed = if (rating) false else before.ratingWriteFailed,
                        )
                    block()
                    refreshCommittedSession()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("DecksyTraining", "Could not save session action", error)
                val state = mutableState.value
                mutableState.value =
                    if (rating) {
                        state.copy(ratingWriteFailed = true)
                    } else {
                        state.copy(actionWriteFailed = true)
                    }
                onFailure()
            } finally {
                pendingMutations--
                mutableState.value = mutableState.value.copy(busy = pendingMutations > 0)
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // A committed write is independent of a failed storage refresh.
    private suspend fun refreshCommittedSession() {
        val id = sessionId ?: return
        run {
            val snapshot =
                try {
                    training.observeSnapshot(id).first()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("DecksyTraining", "Could not refresh committed session", error)
                    mutableState.value = mutableState.value.copy(failed = true)
                    observation?.cancel()
                    observe(id)
                    return
                }
            val session = snapshot.session
            val state = mutableState.value
            val changed =
                state.identity !=
                    session?.let {
                        it.slots.getOrNull(it.nextSlot)?.let { slot ->
                            SlotIdentity(it.id, it.nextSlot, slot.card.cardId, slot.attempt)
                        }
                    }
            mutableState.value =
                state.copy(
                    session = session,
                    results =
                    session
                        ?.takeIf {
                            it.completed
                        }?.let { sessionResults(it, snapshot.progress) },
                    back = if (changed) false else state.back,
                    nextPlanSize = snapshot.nextPlanSize,
                )
        }
    }
}
