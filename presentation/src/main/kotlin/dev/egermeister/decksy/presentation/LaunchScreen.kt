package dev.egermeister.decksy.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.presentation.theme.DecksyTheme

@Composable
@Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose UI functions use PascalCase.
fun LaunchScreen(
    appName: String,
    deckAvailable: Boolean?,
    modifier: Modifier = Modifier,
) {
    DecksyTheme {
        Scaffold(modifier = modifier.fillMaxSize()) { contentPadding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(contentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                Text(text = appName, style = MaterialTheme.typography.headlineMedium)
                when (deckAvailable) {
                    true -> Text(stringResource(R.string.bundled_deck_name))
                    false -> Text(stringResource(R.string.bundled_deck_unavailable))
                    null -> Unit
                }
            }
        }
    }
}
