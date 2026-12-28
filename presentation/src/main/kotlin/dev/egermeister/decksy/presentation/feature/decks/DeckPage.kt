package dev.egermeister.decksy.presentation.feature.decks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.presentation.R

@Composable
internal fun DeckPage(
    state: DecksState,
    title: String,
    back: () -> Unit,
    onIntent: (DecksIntent) -> Unit,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
    filters: (@Composable () -> Unit)? = null,
    footer: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back, enabled = !state.busy) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                }
                Text(
                    title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                action()
            }
            when {
                state.loading -> Text(stringResource(R.string.loading))
                state.readFailed -> {
                    Text(stringResource(R.string.deck_read_failed))
                    TextButton(onClick = { onIntent(DecksIntent.Retry) }) { Text(stringResource(R.string.retry)) }
                }
                else -> {
                    if (state.writeFailed && state.dialog == null) {
                        Text(stringResource(R.string.save_failed), color = MaterialTheme.colorScheme.error)
                    }
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth().then(modifier),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (filters != null) item { filters() }
                        content()
                    }
                    footer()
                }
            }
        }
    }
}

@Composable
internal fun deckCardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
