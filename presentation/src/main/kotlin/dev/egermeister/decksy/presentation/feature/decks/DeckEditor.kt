package dev.egermeister.decksy.presentation.feature.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.deck.CardText
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.presentation.R

@Composable
internal fun DeckEditor(dialog: DeckDialog, busy: Boolean, failed: Boolean, onIntent: (DecksIntent) -> Unit) {
    val dismiss = { onIntent(DecksIntent.Dismiss) }
    val edit = { value: DeckDialog -> onIntent(DecksIntent.ShowDialog(value)) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(dialog.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorBody(dialog, busy, edit)
                if (failed) Text(stringResource(R.string.save_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            val label = when (dialog) {
                is DeckDialog.DeleteCard, is DeckDialog.DeleteDeck -> R.string.delete
                is DeckDialog.EndSession -> R.string.end_and_continue
                else -> R.string.save
            }
            TextButton(enabled = !busy && dialog.canConfirm, onClick = { onIntent(DecksIntent.Confirm) }) {
                Text(stringResource(label))
            }
        },
        dismissButton = {
            if (dialog is DeckDialog.EditCard && dialog.card != null) {
                TextButton(enabled = !busy, onClick = {
                    edit(DeckDialog.DeleteCard(dialog.card, dialog))
                }) { Text(stringResource(R.string.delete)) }
            }
            TextButton(enabled = !busy, onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private val DeckDialog.title: Int
    get() = when (this) {
        is DeckDialog.Name -> if (renaming) R.string.rename_deck else R.string.new_deck
        is DeckDialog.EditCard -> if (card == null) R.string.add_card else R.string.edit_card
        is DeckDialog.DeleteCard -> R.string.delete_card
        is DeckDialog.DeleteDeck -> R.string.delete_deck
        is DeckDialog.EndSession -> R.string.end_deck_session
    }

private val DeckDialog.canConfirm: Boolean
    get() = when (this) {
        is DeckDialog.Name -> name.isNotBlank()
        is DeckDialog.EditCard -> text.valid
        else -> true
    }

@Composable
private fun EditorBody(dialog: DeckDialog, busy: Boolean, edit: (DeckDialog) -> Unit) {
    when (dialog) {
        is DeckDialog.Name -> EditorField(R.string.deck_name, dialog.name, busy) { edit(dialog.copy(name = it)) }
        is DeckDialog.EditCard -> CardFields(dialog.text, busy) { edit(dialog.copy(text = it)) }
        is DeckDialog.DeleteCard -> Text(stringResource(R.string.delete_card_message, dialog.card.term))
        is DeckDialog.DeleteDeck -> Text(stringResource(R.string.delete_deck_message, dialog.deck.name))
        is DeckDialog.EndSession -> Text(stringResource(R.string.end_deck_session_message))
    }
}

@Composable
private fun CardFields(text: CardText, busy: Boolean, update: (CardText) -> Unit) {
    EditorField(R.string.english_term, text.term, busy) { update(text.copy(term = it)) }
    EditorField(R.string.russian_translation, text.translation, busy) { update(text.copy(translation = it)) }
    EditorField(R.string.optional_example, text.example, busy, singleLine = false) { update(text.copy(example = it)) }
    EditorField(R.string.optional_context, text.reverseHint, busy, singleLine = false) {
        update(text.copy(reverseHint = it))
    }
}

@Composable
private fun EditorField(
    label: Int,
    value: String,
    busy: Boolean,
    singleLine: Boolean = true,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 3,
        enabled = !busy,
    )
}

internal fun DeckCard.editableText() = CardText(term, translation, example, reverseHint.orEmpty())
