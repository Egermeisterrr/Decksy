package dev.egermeister.decksy.presentation.feature.training

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.GoalOutcome
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.SessionResults
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.model.training.TrainingSlot
import dev.egermeister.decksy.presentation.designsystem.ScreenColumn
import dev.egermeister.decksy.presentation.designsystem.theme.DecksyTheme

@Preview(name = "Training front light", showBackground = true)
@Composable
private fun TrainingFrontLight() = TrainingPreview(false, false)

@Preview(name = "Training front dark", showBackground = true)
@Composable
private fun TrainingFrontDark() = TrainingPreview(true, false)

@Preview(name = "Training back light", showBackground = true)
@Composable
private fun TrainingBackLight() = TrainingPreview(false, true)

@Preview(name = "Training back dark large text", showBackground = true, widthDp = 320, fontScale = 1.5f)
@Composable
private fun TrainingBackDark() = TrainingPreview(true, true)

@Composable
private fun TrainingPreview(dark: Boolean, back: Boolean) {
    val card =
        DeckCard(
            "preview",
            "look forward to",
            "с нетерпением ждать чего-либо",
            "I look forward to seeing you tomorrow.",
            "look forward to",
            "phrasal_verb",
            "B1",
        )
    val session =
        TrainingSession(
            "preview",
            "preview",
            listOf(TrainingSlot(PlannedCard(card.id, true), card, null, null, null, 0)),
            0,
        )
    DecksyTheme(dark) {
        ScreenColumn {
            TrainingScreen(TrainingState(loading = false, session = session, back = back), {
            }, {}, {}, speechUnavailable = back)
        }
    }
}

@Preview(name = "Results light", showBackground = true)
@Composable
private fun ResultsLight() = ResultsPreview(false)

@Preview(name = "Results dark", showBackground = true)
@Composable
private fun ResultsDark() = ResultsPreview(true)

@Composable
@Suppress("MagicNumber") // Representative daily and session counts.
private fun ResultsPreview(dark: Boolean) {
    DecksyTheme(dark) {
        ScreenColumn {
            ResultsScreen(
                SessionResults(
                    GoalOutcome.REACHED,
                    20,
                    20,
                    5,
                    mapOf(
                        Answer.AGAIN to 2,
                        Answer.HARD to 3,
                        Answer.GOT_IT to 4,
                        Answer.KNOWN to 1,
                    ),
                ),
                false,
                {},
                {},
                10,
                {},
            )
        }
    }
}
