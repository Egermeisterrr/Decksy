package dev.egermeister.decksy.presentation.feature.training

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.Answer
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.domain.TrainingRepository
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface TrainingIntent {
    data class Load(
        val id: String,
    ) : TrainingIntent

    data class Flip(
        val slot: SlotIdentity,
    ) : TrainingIntent

    data class Submit(
        val slot: SlotIdentity,
        val answer: Answer,
    ) : TrainingIntent

    data class Undo(
        val slot: SlotIdentity,
    ) : TrainingIntent

    data class DismissUndo(
        val slot: SlotIdentity,
    ) : TrainingIntent

    data object Exit : TrainingIntent

    data object Continue : TrainingIntent
}

@HiltViewModel
class TrainingViewModel
    @Inject
    constructor(
        private val training: TrainingRepository,
        private val settings: SettingsRepository,
        private val saved: SavedStateHandle,
    ) : BaseViewModel<TrainingState, TrainingIntent, Unit>(
            TrainingState(nextSessionId = saved["next_session"], goHome = saved["go_home"] ?: false),
        ) {
        private var observation: Job? = null
        private var sessionId: String? = null

        override fun onIntent(intent: TrainingIntent) {
            when (intent) {
                is TrainingIntent.Load -> observe(intent.id)
                is TrainingIntent.Flip -> {
                    val state = mutableState.value
                    if (!state.busy && state.identity == intent.slot) {
                        mutableState.value = state.copy(back = !state.back)
                    }
                }
                is TrainingIntent.Submit -> submit(intent)
                is TrainingIntent.Undo ->
                    mutate {
                        if (mutableState.value.undo == intent.slot) training.undoExclusion(intent.slot)
                    }
                is TrainingIntent.DismissUndo -> mutate { training.dismissUndo(intent.slot) }
                TrainingIntent.Exit ->
                    mutate {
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

        private fun submit(intent: TrainingIntent.Submit) {
            val state = mutableState.value
            if (state.identity != intent.slot || (intent.answer != Answer.KNOWN && !state.back)) return
            mutate { training.submit(intent.slot, intent.answer) }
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

        // Storage implementations may throw database or I/O errors; cancellation remains cooperative.
        @Suppress("TooGenericExceptionCaught")
        private fun observe(id: String) {
            if (sessionId == id && observation?.isActive == true) return
            sessionId = id
            observation?.cancel()
            observation =
                viewModelScope.launch {
                    try {
                        combine(training.observeSession(id), training.observeProgress(DECK_ID), settings.settings) {
                            session,
                            progress,
                            preferences,
                            ->
                            Triple(session, progress, preferences)
                        }.collect { (session, progress, preferences) ->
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
                                    results = session?.takeIf { it.completed }?.let { sessionResults(it, progress) },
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
        private fun mutate(block: suspend () -> Unit) {
            if (mutableState.value.busy || mutableState.value.goHome) return
            mutableState.value = mutableState.value.copy(busy = true, writeFailed = false)
            viewModelScope.launch {
                try {
                    block()
                    sessionId?.let { id ->
                        val session = training.observeSession(id).first()
                        val state = mutableState.value
                        val changed =
                            state.identity !=
                                session?.let {
                                    it.slots.getOrNull(it.nextSlot)?.let { slot ->
                                        SlotIdentity(it.id, it.nextSlot, slot.card.cardId, slot.attempt)
                                    }
                                }
                        mutableState.value = state.copy(session = session, back = if (changed) false else state.back)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("DecksyTraining", "Could not save session action", error)
                    mutableState.value = mutableState.value.copy(writeFailed = true)
                } finally {
                    mutableState.value = mutableState.value.copy(busy = false)
                }
            }
        }

        private companion object {
            const val DECK_ID = "decksy.everyday-english.en-ru"
        }
    }
