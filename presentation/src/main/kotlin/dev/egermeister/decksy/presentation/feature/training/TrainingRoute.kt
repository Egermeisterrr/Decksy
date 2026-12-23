@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming convention.

package dev.egermeister.decksy.presentation.feature.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.tts.SpeechFactory
import dev.egermeister.decksy.presentation.tts.SpeechPlayer
import dev.egermeister.decksy.presentation.tts.TrainingSpeech

@Composable
fun TrainingRoute(
    sessionId: String,
    results: Boolean,
    home: () -> Unit,
    destination: (String, Boolean) -> Unit,
    model: TrainingViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val currentHome by rememberUpdatedState(home)
    val currentDestination by rememberUpdatedState(destination)
    LaunchedEffect(model, sessionId) { model.onIntent(TrainingIntent.Load(sessionId)) }
    LaunchedEffect(state.goHome, state.nextSessionId, state.session?.completed) {
        when {
            state.goHome -> currentHome()
            state.nextSessionId != null -> currentDestination(state.nextSessionId!!, false)
            state.session != null && state.session!!.completed != results ->
                currentDestination(sessionId, state.session!!.completed)
        }
    }
    val exit = { model.onIntent(TrainingIntent.Exit) }
    BackHandler(onBack = exit)
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbar(state.undo, state.undoPromptRevision, snackbar, model::onIntent)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when {
                state.failed -> {
                    Text(stringResource(R.string.training_read_failed))
                    PrimaryButton(stringResource(R.string.retry)) { model.onIntent(TrainingIntent.Load(sessionId)) }
                    PrimaryButton(stringResource(R.string.close_training), onClick = exit)
                }
                state.loading -> Text(stringResource(R.string.loading))
                results ->
                    state.results?.let {
                        ResultsScreen(it, state.busy, exit) { model.onIntent(TrainingIntent.Continue) }
                    }
                state.current != null ->
                    TrainingSpeechContent(
                        state,
                        model::onIntent,
                        model::claimAutoplay,
                        exit,
                    )
            }
            if (state.writeFailed) Text(stringResource(R.string.save_failed))
        }
    }
}

@Composable
fun TrainingSpeechContent(
    state: TrainingState,
    intent: (TrainingIntent) -> Unit,
    claimAutoplay: (SlotIdentity) -> Boolean,
    exit: () -> Unit,
    speechFactory: SpeechFactory = AndroidSpeechFactory,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    var speech by remember { mutableStateOf<SpeechPlayer?>(null) }
    var initialized by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    var pendingManual by remember { mutableStateOf<SlotIdentity?>(null) }
    DisposableEffect(context, lifecycle, speechFactory) {
        initialized = false
        val adapter =
            speechFactory.create(
                context,
                ready = { initialized = true },
                unavailable = { unavailable = true },
            )
        speech = adapter
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) adapter.stop() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            adapter.close()
            speech = null
        }
    }
    val identity = state.identity
    LaunchedEffect(identity) { unavailable = false }
    LaunchedEffect(identity, initialized, phase, state.autoPronunciation) {
        speech?.stop()
        if (pendingManual != identity) pendingManual = null
        val canSpeak = initialized && phase.isAtLeast(Lifecycle.State.RESUMED) && identity != null
        if (canSpeak) {
            val manual = pendingManual != null
            val autoplay = claimAutoplay(identity!!)
            if (manual || autoplay) speech?.speak(state.current!!.content.term, manual = manual)
            // Deliberately not an effect key: clearing this request must not stop its own utterance.
            pendingManual = null
        }
    }
    if (unavailable) {
        Text(
            stringResource(R.string.speech_unavailable),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    TrainingScreen(state, intent, speak = {
        if (initialized && phase.isAtLeast(Lifecycle.State.RESUMED)) {
            identity?.let(claimAutoplay)
            speech?.speak(state.current!!.content.term, manual = true)
        } else {
            pendingManual = identity
        }
    }, exit = exit)
}

private val AndroidSpeechFactory = SpeechFactory(::TrainingSpeech)

@Composable
private fun UndoSnackbar(
    slot: SlotIdentity?,
    revision: Long,
    snackbar: SnackbarHostState,
    intent: (TrainingIntent) -> Unit,
) {
    val known = stringResource(R.string.marked_known)
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(slot, revision) {
        val undo = slot ?: return@LaunchedEffect
        // Cancellation on a Training -> Results replacement leaves the durable Undo window open.
        val result = snackbar.showSnackbar(known, undoLabel, withDismissAction = true)
        val intentValue =
            if (result == SnackbarResult.ActionPerformed) {
                TrainingIntent.Undo(undo)
            } else {
                TrainingIntent.DismissUndo(undo)
            }
        intent(intentValue)
    }
}
