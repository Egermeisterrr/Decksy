package dev.egermeister.decksy.presentation.feature.training

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.presentation.R

@Composable
internal fun RussianPrompt(card: DeckCard, hinted: Boolean, enabled: Boolean, reveal: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            card.translation,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        card.reverseHint?.let {
            Text(
                it,
                Modifier.padding(top = 12.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
    if (hinted) {
        Text(
            letterHint(card.term),
            color = colors.primary,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
    } else {
        Button(
            onClick = reveal,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceVariant, contentColor = colors.primary),
        ) {
            Icon(painterResource(R.drawable.ic_hint), null)
            Text(stringResource(R.string.hint), Modifier.padding(start = 8.dp))
        }
    }
}

internal fun letterHint(term: String): String = buildString {
    var initial = true
    for (character in term) {
        when {
            character.isWhitespace() -> append("   ")
            !character.isLetter() -> append(character)
            initial -> append(character)
            else -> append(" _")
        }
        initial = character.isWhitespace() || character == '-'
    }
}
