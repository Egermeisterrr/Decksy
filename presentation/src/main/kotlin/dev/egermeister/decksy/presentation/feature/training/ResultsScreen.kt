package dev.egermeister.decksy.presentation.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.GoalOutcome
import dev.egermeister.decksy.domain.model.training.SessionResults
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.BrandMark
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.StudyColors

@Composable
internal fun ResultsScreen(results: SessionResults, busy: Boolean, done: () -> Unit, more: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BrandMark()
        val heading =
            when (results.outcome) {
                GoalOutcome.BELOW -> R.string.nice_work
                GoalOutcome.REACHED -> R.string.goal_reached
                GoalOutcome.EXTRA -> R.string.great_job
            }
        Text(
            stringResource(heading),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.daily_progress, results.count, results.goal),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(R.drawable.ic_flame),
                null,
                Modifier.size(32.dp),
                tint = if (results.count >= results.goal) GoalFlame else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                pluralStringResource(R.plurals.streak_days, results.streak, results.streak),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        AnswerBreakdown(results.answers)
        PrimaryButton(stringResource(R.string.done), enabled = !busy, onClick = done)
        TextButton(onClick = more, enabled = !busy) { Text(stringResource(R.string.more_cards)) }
    }
}

private val GoalFlame = StudyColors.Flame

@Composable
private fun AnswerBreakdown(answers: Map<Answer, Int>) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.this_session),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Answer.entries.filter { it != Answer.KNOWN || answers.getValue(it) > 0 }.forEach { answer ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(16.dp).background(answerColor(answer), CircleShape))
                    Text(
                        stringResource(answerLabel(answer)),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(answers.getValue(answer).toString(), fontWeight = FontWeight.Bold)
                }
                if (answer != Answer.KNOWN) HorizontalDivider()
            }
        }
    }
}
