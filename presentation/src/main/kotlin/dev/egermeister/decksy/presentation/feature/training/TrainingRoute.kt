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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.Spacing
import dev.egermeister.decksy.presentation.tts.SpeechFactory
import dev.egermeister.decksy.presentation.tts.SpeechPlayer
import dev.egermeister.decksy.presentation.tts.TrainingSpeech

@Composable
internal fun TrainingRoute(
    sessionId: String,
    results: Boolean,
    home: () -> Unit,
    destination: (String, Boolean) -> Unit,
    model: TrainingViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model, sessionId) { model.onIntent(TrainingIntent.Load(sessionId)) }
    TrainingNavigation(state, sessionId, results, home, destination)
    val exit = { model.onIntent(TrainingIntent.Exit) }
    var review by rememberSaveable(sessionId) { mutableStateOf<Answer?>(null) }
    val closeReview = { review = null }
    BackHandler { if (review != null) closeReview() else exit() }
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbar(state.undo, state.undoPromptRevision, snackbar, model::onIntent)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val summaryScroll = rememberScrollState()
        val scroll = if (review == null) summaryScroll else rememberScrollState()
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(Spacing.Screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.Section),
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
                        val filter = review
                        if (filter != null) {
                            SessionReview(state, filter, closeReview, scroll)
                        } else {
                            ResultsScreen(
                                it,
                                state.busy,
                                exit,
                                { model.onIntent(TrainingIntent.Continue) },
                                state.nextPlanSize,
                            ) { answer ->
                                review = answer
                            }
                        }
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
private fun TrainingNavigation(
    state: TrainingState,
    sessionId: String,
    results: Boolean,
    home: () -> Unit,
    destination: (String, Boolean) -> Unit,
) {
    val currentHome by rememberUpdatedState(home)
    val currentDestination by rememberUpdatedState(destination)
    LaunchedEffect(state.goHome, state.nextSessionId, state.session?.completed) {
        val nextId = state.nextSessionId
        val session = state.session
        when {
            state.goHome -> currentHome()
            nextId != null -> currentDestination(nextId, false)
            session != null && session.completed != results ->
                currentDestination(sessionId, session.completed)
        }
    }
}

@Composable
internal fun TrainingSpeechContent(
    state: TrainingState,
    intent: (TrainingIntent) -> Unit,
    claimAutoplay: (SlotIdentity) -> Boolean,
    exit: () -> Unit,
    speechFactory: SpeechFactory = AndroidSpeechFactory,
) {
    val visible = state.current?.takeIf { state.back || it.card.direction == Direction.EN_TO_RU }
    CardSpeech(
        state.identity?.takeIf { visible != null },
        visible?.content?.term,
        state.autoPronunciation,
        claimAutoplay,
        speechFactory,
    ) { speak, unavailable ->
        TrainingScreen(state, intent, speak, exit, unavailable)
    }
}

@Composable
internal fun CardSpeech(
    identity: SlotIdentity?,
    term: String?,
    autoPronunciation: Boolean,
    claimAutoplay: (SlotIdentity) -> Boolean,
    speechFactory: SpeechFactory,
    content: @Composable (speak: () -> Unit, unavailable: Boolean) -> Unit,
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
    LaunchedEffect(identity) { unavailable = false }
    LaunchedEffect(identity, initialized, phase, autoPronunciation) {
        speech?.stop()
        if (pendingManual != identity) pendingManual = null
        val resumed = initialized && phase.isAtLeast(Lifecycle.State.RESUMED)
        if (resumed && identity != null && term != null) {
            val manual = pendingManual != null
            val autoplay = claimAutoplay(identity)
            if (manual || autoplay) speech?.speak(term, manual = manual)
            // Deliberately not an effect key: clearing this request must not stop its own utterance.
            pendingManual = null
        }
    }
    content({
        if (initialized && phase.isAtLeast(Lifecycle.State.RESUMED)) {
            identity?.let(claimAutoplay)
            term?.let { speech?.speak(it, manual = true) }
        } else {
            pendingManual = identity
        }
    }, unavailable)
}

internal val AndroidSpeechFactory = SpeechFactory(::TrainingSpeech)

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
