package dev.egermeister.decksy.presentation.feature.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.deck.ExcludedCard
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton

@Composable
internal fun DeckDetailScreen(state: DecksState, back: () -> Unit, onIntent: (DecksIntent) -> Unit) {
    val details = state.details
    val deck = details?.deck
    var excluded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim()
    val cards = details?.cards.orEmpty()
    val exclusions = details?.excluded.orEmpty()
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    DeckPage(
        state = state,
        title = deck?.name ?: stringResource(R.string.decks),
        back = back,
        onIntent = onIntent,
        action = { if (deck?.personal == true) DeckMenu(deck, state.busy, onIntent) },
        filters = {
            if (deck != null) {
                DeckFilters(excluded, exclusions.size, query, { excluded = it }, { query = it })
            }
        },
        footer = {
            if (deck?.personal == true && !excluded && !keyboardVisible) {
                PrimaryButton(stringResource(R.string.add_card), enabled = !state.busy) {
                    onIntent(DecksIntent.ShowDialog(DeckDialog.EditCard()))
                }
            }
        },
    ) {
        when {
            deck == null -> item { Text(stringResource(R.string.deck_unavailable)) }
            excluded -> {
                val matches = exclusions.filter { it.card.matches(needle) }
                if (matches.isEmpty()) item { EmptyWords(exclusions.isEmpty(), R.string.no_excluded_cards) }
                items(matches, key = { "${it.card.id}:${it.direction}" }) { entry ->
                    WordRow(entry.card, entry.direction) {
                        RestoreButton(entry, state.busy, onIntent)
                    }
                }
            }
            else -> {
                val matches = cards.filter { it.matches(needle) }
                if (matches.isEmpty()) item { EmptyWords(cards.isEmpty(), R.string.empty_deck) }
                items(matches, key = { it.id }) { card ->
                    WordRow(card) {
                        if (deck.personal) EditWordButton(card, state.busy, onIntent)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditWordButton(card: DeckCard, busy: Boolean, onIntent: (DecksIntent) -> Unit) {
    IconButton(
        enabled = !busy,
        onClick = { onIntent(DecksIntent.ShowDialog(DeckDialog.EditCard(card))) },
    ) {
        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_word, card.term))
    }
}

@Composable
private fun DeckFilters(
    excluded: Boolean,
    count: Int,
    query: String,
    selectExcluded: (Boolean) -> Unit,
    search: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val select: (Boolean) -> Unit = {
        focus.clearFocus()
        selectExcluded(it)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryTabRow(selectedTabIndex = if (excluded) 1 else 0) {
            Tab(
                selected = !excluded,
                onClick = { select(false) },
                selectedContentColor = colors.onSurface,
                unselectedContentColor = colors.onSurfaceVariant,
                text = { Text(stringResource(R.string.deck_cards_tab)) },
            )
            Tab(
                selected = excluded,
                onClick = { select(true) },
                selectedContentColor = colors.onSurface,
                unselectedContentColor = colors.onSurfaceVariant,
                text = { Text(stringResource(R.string.excluded_count, count)) },
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = search,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.search_words)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
    }
}

@Composable
private fun DeckMenu(deck: Deck, busy: Boolean, onIntent: (DecksIntent) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, enabled = !busy) {
        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.deck_options))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(text = { Text(stringResource(R.string.rename_deck)) }, onClick = {
            open = false
            onIntent(DecksIntent.ShowDialog(DeckDialog.Name(deck.name, renaming = true)))
        })
        DropdownMenuItem(text = { Text(stringResource(R.string.delete_deck)) }, onClick = {
            open = false
            onIntent(DecksIntent.ShowDialog(DeckDialog.DeleteDeck(deck)))
        })
    }
}

@Composable
private fun WordRow(card: DeckCard, direction: Direction? = null, action: @Composable () -> Unit) {
    Card(colors = deckCardColors()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(card.term, style = MaterialTheme.typography.titleMedium)
                Text(card.translation)
                if (direction != null) {
                    Text(
                        stringResource(direction.label),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            action()
        }
    }
}

@Composable
private fun RestoreButton(entry: ExcludedCard, busy: Boolean, onIntent: (DecksIntent) -> Unit) {
    val label = stringResource(R.string.restore_word_direction, entry.card.term, stringResource(entry.direction.label))
    Button(
        enabled = !busy,
        onClick = { onIntent(DecksIntent.Restore(entry)) },
        modifier = Modifier.semantics { contentDescription = label },
    ) {
        Text(stringResource(R.string.restore_card))
    }
}

private val Direction.label: Int
    get() = if (this == Direction.EN_TO_RU) R.string.forward_mode else R.string.reverse_mode

@Composable
private fun EmptyWords(empty: Boolean, emptyLabel: Int) {
    Text(stringResource(if (empty) emptyLabel else R.string.no_matching_words))
}

private fun DeckCard.matches(query: String) = term.contains(query, ignoreCase = true) ||
    translation.contains(query, ignoreCase = true)
