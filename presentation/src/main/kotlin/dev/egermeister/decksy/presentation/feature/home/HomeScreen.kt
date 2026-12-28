package dev.egermeister.decksy.presentation.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.egermeister.decksy.presentation.R
import dev.egermeister.decksy.presentation.designsystem.PrimaryButton
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn

private val CompletedFlame = Color(0xFFFF8800)

@Composable
internal fun HomeScreen(
    state: HomeState,
    onIntent: (HomeIntent) -> Unit,
    settings: () -> Unit,
    decks: () -> Unit = {},
    addCard: () -> Unit = {},
) {
    ScreenColumn(paddingSize = 16.dp, sectionGap = 12.dp) {
        HomeHeader(state, settings)
        Text(
            stringResource(R.string.today),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        when {
            state.loading -> Text(stringResource(R.string.loading))
            state.failed -> {
                Text(stringResource(R.string.home_read_failed))
                PrimaryButton(stringResource(R.string.retry)) { onIntent(HomeIntent.Refresh) }
            }
            else -> {
                TodayProgress(state)
                WeekProgress(state)
                DeckProgress(state, decks)
                PracticeSelector(state, onIntent)
                if (state.deck?.personal == true && state.total == 0) {
                    TextButton(onClick = addCard, enabled = !state.busy) { Text(stringResource(R.string.add_card)) }
                } else if (state.plan.isEmpty()) {
                    Text(stringResource(R.string.no_active_cards))
                } else {
                    Text(
                        stringResource(
                            R.string.session_split,
                            pluralStringResource(R.plurals.review_count, state.reviews, state.reviews),
                            state.newCards,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (state.startFailed) Text(stringResource(R.string.start_failed))
                PrimaryButton(
                    pluralStringResource(R.plurals.start_cards, state.plan.size, state.plan.size),
                    enabled = state.plan.isNotEmpty() && !state.busy,
                    keepColorsWhenDisabled = state.plan.isNotEmpty() && (state.switchingMode || state.refreshing),
                ) { onIntent(HomeIntent.Start) }
            }
        }
    }
}

@Composable
internal fun DeckImportError(retry: () -> Unit) {
    ScreenColumn {
        Text(stringResource(R.string.bundled_deck_unavailable))
        PrimaryButton(stringResource(R.string.retry), onClick = retry)
    }
}

@Composable
private fun HomeHeader(state: HomeState, settings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val streakLabel = pluralStringResource(R.plurals.streak_days, state.streak, state.streak)
        val streakDescription =
            stringResource(
                if (state.goalReached) R.string.streak_complete else R.string.streak_pending,
                streakLabel,
            )
        Row(
            Modifier.weight(1f).clearAndSetSemantics { contentDescription = streakDescription },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_flame),
                null,
                Modifier.size(28.dp),
                tint = if (state.goalReached) CompletedFlame else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(streakLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = settings) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
        }
    }
}

@Composable
private fun TodayProgress(state: HomeState) {
    val description = stringResource(R.string.daily_progress, state.count, state.goal)
    Box(
        Modifier.size(208.dp).clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = { state.dailyFraction },
            modifier = Modifier.size(208.dp),
            strokeWidth = 16.dp,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            gapSize = 0.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.progress_numbers, state.count, state.goal),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.cards), style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun WeekProgress(state: HomeState) {
    val labels = stringArrayResource(R.array.weekdays)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        state.week.forEachIndexed { index, day ->
            val description =
                stringResource(
                    if (day.completed) R.string.day_complete else R.string.day_incomplete,
                    day.date.toString(),
                )
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(labels[index], style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Box(
                    Modifier.size(16.dp).background(
                        if (day.completed) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        CircleShape,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DeckProgress(state: HomeState, decks: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = decks,
        enabled = !state.busy,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = colors.surface,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surface,
            disabledContentColor = colors.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp, disabledElevation = 2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(painterResource(R.drawable.decksy_mark), null, Modifier.size(52.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    state.deck?.name ?: stringResource(R.string.bundled_deck_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.seen_cards, state.seen, state.total))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(
                        progress = { state.coverage },
                        modifier = Modifier.weight(1f).height(8.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Text(stringResource(R.string.coverage_percent, state.percent))
                }
            }
            Icon(painterResource(R.drawable.ic_chevron), null)
        }
    }
}
