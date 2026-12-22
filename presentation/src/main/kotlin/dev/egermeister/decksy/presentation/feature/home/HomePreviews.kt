@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming convention.

package dev.egermeister.decksy.presentation.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.egermeister.decksy.domain.PlannedCard
import dev.egermeister.decksy.domain.StudyDay
import dev.egermeister.decksy.domain.StudyProgress
import dev.egermeister.decksy.presentation.theme.DecksyTheme
import java.time.LocalDate

@Preview(showBackground = true)
@Composable
@Suppress("MagicNumber") // Design-board sample count.
private fun HomeLight() = HomePreview(false, 13)

@Preview(showBackground = true)
@Composable
@Suppress("MagicNumber") // Design-board sample count.
private fun HomeDark() = HomePreview(true, 30)

@Preview(showBackground = true, fontScale = 1.5f, widthDp = 320)
@Composable
@Suppress("MagicNumber") // Design-board sample count.
private fun HomeLargeText() = HomePreview(false, 10)

@Preview(showBackground = true)
@Composable
private fun HomeEmpty() {
    DecksyTheme { HomeScreen(HomeState(loading = false), {}, {}) }
}

@Preview(showBackground = true)
@Composable
private fun HomeError() {
    DecksyTheme { HomeScreen(HomeState(loading = false, failed = true), {}, {}) }
}

@Composable
private fun HomePreview(
    dark: Boolean,
    count: Int,
) {
    val date = LocalDate.of(2030, 1, 5)
    val days = (1L..5L).map { StudyDay(date.minusDays(it), 20, 20) } + StudyDay(date, 20, count)
    val state =
        homeSnapshot(
            StudyProgress(350, 1000, days),
            20,
            date,
            (0..9).map { PlannedCard("$it", it < 3) },
        )
    DecksyTheme(dark) { HomeScreen(state, {}, {}) }
}
