package dev.egermeister.decksy.presentation.feature.decks

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.deck.DeckOverview
import dev.egermeister.decksy.presentation.R

@Composable
internal fun DeckListScreen(
    state: DecksState,
    back: () -> Unit,
    details: (String) -> Unit,
    onIntent: (DecksIntent) -> Unit,
) {
    DeckPage(
        state = state,
        title = stringResource(R.string.decks),
        back = back,
        onIntent = onIntent,
        modifier = Modifier.selectableGroup(),
        action = {
            Button(
                onClick = { onIntent(DecksIntent.ShowDialog(DeckDialog.Name())) },
                enabled = !state.busy && !state.loading && !state.readFailed,
            ) { Text(stringResource(R.string.new_deck)) }
        },
    ) {
        items(state.decks, key = { it.deck.id }) { row ->
            DeckRow(
                row,
                enabled = !state.busy,
                select = { onIntent(DecksIntent.Select(row.deck.id)) },
                details = { details(row.deck.id) },
            )
        }
    }
}

@Composable
private fun DeckRow(row: DeckOverview, enabled: Boolean, select: () -> Unit, details: () -> Unit) {
    Card(colors = deckCardColors()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f)
                    .selectable(row.selected, enabled = enabled, role = Role.RadioButton, onClick = select)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = row.selected, onClick = null, enabled = enabled)
                Image(painterResource(R.drawable.decksy_mark), null, Modifier.size(40.dp))
                Column {
                    Text(row.deck.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (row.deck.personal) R.string.personal_deck else R.string.built_in_deck),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(stringResource(R.string.seen_cards, row.seen, row.total))
                }
            }
            IconButton(onClick = details, enabled = enabled) {
                Icon(painterResource(R.drawable.ic_info), stringResource(R.string.deck_details, row.deck.name))
            }
        }
    }
}
