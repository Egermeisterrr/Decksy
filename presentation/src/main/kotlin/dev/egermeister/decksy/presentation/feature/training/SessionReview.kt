package dev.egermeister.decksy.presentation.feature.training

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.tts.SpeechFactory
import kotlinx.coroutines.launch

@Composable
internal fun SessionReview(
    state: TrainingState,
    answer: Answer,
    close: () -> Unit,
    scroll: ScrollState,
    speechFactory: SpeechFactory = AndroidSpeechFactory,
) {
    val session = state.session ?: return
    val indices = state.reviewIndices(answer)
    var position by rememberSaveable(session.id, answer) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(onClick = close) { Text(stringResource(R.string.back_to_results)) }
        val index = indices.getOrNull(position) ?: return@Column
        val slot = session.slots[index]
        val identity = SlotIdentity(session.id, index, slot.card.cardId, slot.attempt)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(answerLabel(answer)), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.progress_numbers, position + 1, indices.size),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        CardSpeech(identity, slot.content.term, false, { false }, speechFactory) { speak, unavailable ->
            Flashcard(slot.content, back = true, enabled = false, flip = null) {
                CardSpeaker(speak, enabled = true, unavailable = unavailable)
            }
        }
        if (indices.size > 1) {
            val move: (Int) -> Unit = {
                position = it
                scope.launch { scroll.scrollTo(0) }
            }
            val current = position
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { move(current - 1) }, enabled = current > 0) {
                    Text(stringResource(R.string.previous_card))
                }
                TextButton(onClick = { move(current + 1) }, enabled = current < indices.lastIndex) {
                    Text(stringResource(R.string.next_card))
                }
            }
        }
    }
}
