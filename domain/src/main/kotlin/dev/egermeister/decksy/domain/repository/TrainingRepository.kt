package dev.egermeister.decksy.domain.repository

import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.StudyDay
import dev.egermeister.decksy.domain.model.training.StudyProgress
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.model.training.TrainingSnapshot
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

// The same repository owns the session snapshot and all mutations guarded by its slot identity.
@Suppress("TooManyFunctions")
interface TrainingRepository {
    fun observeSelectedDeck(): Flow<Deck?> = flowOf(null)

    /** Preview is advisory; start revalidates it if eligibility or due state changed. */
    suspend fun preview(deckId: String): List<PlannedCard>

    /** Return false if the active session differs from the one confirmed by the learner. */
    suspend fun switchMode(deckId: String, mode: PracticeMode, confirmedSessionId: String?): Boolean

    suspend fun start(deckId: String): TrainingSession?

    fun observeSession(sessionId: String): Flow<TrainingSession?>

    fun observeProgress(deckId: String): Flow<StudyProgress>

    fun observeDay(date: LocalDate): Flow<StudyDay?> = observeProgress(BUNDLED_DECK_ID).map { progress ->
        progress.days.firstOrNull { it.date == date }
    }

    suspend fun hasEligibleCards(deckId: String): Boolean = preview(deckId).isNotEmpty()

    fun observeSnapshot(sessionId: String): Flow<TrainingSnapshot> =
        combine(observeSession(sessionId), observeProgress(BUNDLED_DECK_ID)) { session, progress ->
            TrainingSnapshot(session, progress)
        }

    suspend fun revealHint(slot: SlotIdentity): Boolean

    suspend fun submit(slot: SlotIdentity, answer: Answer): Boolean

    suspend fun undoExclusion(slot: SlotIdentity): Boolean

    /** Dismiss only the exclusion that authorized this callback, including on leaving the flow. */
    suspend fun dismissUndo(slot: SlotIdentity): Boolean
}

const val BUNDLED_DECK_ID = "decksy.everyday-english.en-ru"
