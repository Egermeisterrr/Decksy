package dev.egermeister.decksy.presentation.feature.training

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.TrainingSlot
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.StudyColors

@Composable
internal fun TrainingScreen(
    state: TrainingState,
    intent: (TrainingIntent) -> Unit,
    speak: () -> Unit,
    exit: () -> Unit,
    speechUnavailable: Boolean = false,
) {
    val session = state.session ?: return
    val identity = state.identity ?: return
    Column(verticalArrangement = Arrangement.spacedBy(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = exit) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close_training))
            }
            Text(
                stringResource(R.string.progress_numbers, session.nextSlot + 1, session.slots.size),
                Modifier.weight(1f).padding(end = 48.dp).semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        LinearProgressIndicator(
            progress = { session.nextSlot.toFloat() / session.slots.size },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        AnimatedContent(
            targetState = identity,
            transitionSpec = { slideInHorizontally { it } togetherWith slideOutHorizontally { -it } },
            label = "Next card",
        ) { slot ->
            // Outgoing content keeps its original identity; stale actions are rejected by the model.
            val item = session.slots[slot.index]
            Flashcard(
                item,
                state.back && slot == identity,
                !state.busy && slot == identity,
                { intent(TrainingIntent.Flip(slot)) },
                revealHint = { intent(TrainingIntent.RevealHint(slot)) },
            ) {
                CardSpeaker(speak, enabled = slot == identity, unavailable = speechUnavailable && slot == identity)
            }
        }
        if (state.back) {
            RatingButtons(enabled = !state.busy) { intent(TrainingIntent.Submit(identity, it)) }
        } else {
            TextButton(onClick = { intent(TrainingIntent.Submit(identity, Answer.KNOWN)) }, enabled = !state.busy) {
                Text(stringResource(R.string.already_know), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun RatingButtons(enabled: Boolean, submit: (Answer) -> Unit) {
    // Preserve readable rating labels at large font scales and on compact screens.
    val minimumRatingWidth = 96.dp * LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < minimumRatingWidth * RatingAnswers.size + 16.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RatingOptions(enabled, Modifier.fillMaxWidth(), submit)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RatingOptions(enabled, Modifier.weight(1f), submit)
            }
        }
    }
}

@Composable
private fun RatingOptions(enabled: Boolean, modifier: Modifier, submit: (Answer) -> Unit) {
    RatingAnswers.forEach { answer ->
        Button(
            onClick = { submit(answer) },
            enabled = enabled,
            modifier = modifier.heightIn(min = 56.dp),
            shape = RoundedCornerShape(16.dp),
            colors =
            ButtonDefaults.buttonColors(
                containerColor = answerColor(answer),
                contentColor = RatingInk,
            ),
        ) { Text(stringResource(answerLabel(answer)), textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Modifier.flipOnClick(enabled: Boolean, flip: (() -> Unit)?): Modifier {
    if (flip == null) return this
    // The rotation provides feedback. A ripple here paints the rectangular bounds outside the card.
    return clickable(
        interactionSource = null,
        indication = null,
        enabled = enabled,
        onClickLabel = stringResource(R.string.flip_card),
        onClick = flip,
    )
}

@Composable
internal fun Flashcard(
    slot: TrainingSlot,
    back: Boolean,
    enabled: Boolean,
    flip: (() -> Unit)?,
    revealHint: () -> Unit = {},
    speaker: @Composable () -> Unit,
) {
    val card = slot.content
    val angle by animateFloatAsState(if (back) FLIP_DEGREES else 0f, tween(FLIP_MILLIS), label = "Card flip")
    Box(Modifier.fillMaxWidth().padding(8.dp)) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = BACKING_TILT }
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp)),
        )
        Card(
            modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationY = if (angle > FLIP_DEGREES / 2) angle - FLIP_DEGREES else angle
                    cameraDistance = CAMERA_DISTANCE * density
                }.flipOnClick(enabled, flip),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        ) {
            // Semantics follow the requested side immediately; the hidden answer is never composed on the front.
            Column(
                Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(horizontal = 16.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                if (slot.card.direction == Direction.RU_TO_EN && !back) {
                    RussianPrompt(card, slot.hintRevealed, enabled, revealHint)
                } else {
                    EnglishTerm(card.term)
                    speaker()
                }
                if (back) {
                    Text(
                        card.translation,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    if (card.example.isNotBlank()) {
                        HorizontalDivider()
                        Text(highlightedExample(card), style = MaterialTheme.typography.titleLarge)
                    }
                } else {
                    Text(stringResource(R.string.tap_to_flip), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EnglishTerm(term: String) {
    Text(
        term,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
internal fun CardSpeaker(speak: () -> Unit, enabled: Boolean, unavailable: Boolean) {
    val message = remember { BringIntoViewRequester() }
    IconButton(
        onClick = speak,
        enabled = enabled,
        modifier = Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
    ) {
        Icon(
            painterResource(R.drawable.ic_speaker),
            stringResource(R.string.replay_term),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
    if (unavailable) {
        Text(
            stringResource(R.string.speech_unavailable),
            Modifier.bringIntoViewRequester(message).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    LaunchedEffect(unavailable) {
        if (unavailable) {
            // Wait for the newly inserted message to have layout coordinates before scrolling it into view.
            withFrameNanos { }
            message.bringIntoView()
        }
    }
}

internal fun highlightedExample(card: DeckCard) = buildAnnotatedString {
    append(card.example)
    val index = card.example.indexOf(card.highlight)
    if (card.highlight.isNotEmpty() && index >= 0) {
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), index, index + card.highlight.length)
    }
}

internal fun answerLabel(answer: Answer): Int = when (answer) {
    Answer.AGAIN -> R.string.again
    Answer.HARD -> R.string.hard
    Answer.GOT_IT -> R.string.got_it
    Answer.KNOWN -> R.string.already_known
}

// Fixed pastel colors from the training design boards.
@Suppress("MagicNumber")
internal fun answerColor(answer: Answer): Color = when (answer) {
    Answer.AGAIN -> StudyColors.Again
    Answer.HARD -> StudyColors.Hard
    Answer.GOT_IT -> StudyColors.GotIt
    Answer.KNOWN -> StudyColors.Blue
}

private val RatingInk = StudyColors.Ink
private val RatingAnswers = listOf(Answer.AGAIN, Answer.HARD, Answer.GOT_IT)
private const val FLIP_DEGREES = 180f
private const val FLIP_MILLIS = 300
private const val BACKING_TILT = 3f
private const val CAMERA_DISTANCE = 12f
