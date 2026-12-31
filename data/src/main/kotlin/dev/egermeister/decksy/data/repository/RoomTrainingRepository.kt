package dev.egermeister.decksy.data.repository

import androidx.room.withTransaction
import dev.egermeister.decksy.data.local.database.DecksyDatabase
import dev.egermeister.decksy.data.local.entity.CardProgressEntity
import dev.egermeister.decksy.data.local.entity.SessionSlotEntity
import dev.egermeister.decksy.data.local.entity.SessionStatus
import dev.egermeister.decksy.data.local.entity.StudyDayEntity
import dev.egermeister.decksy.data.local.entity.StudySessionEntity
import dev.egermeister.decksy.data.mapper.toDomain
import dev.egermeister.decksy.data.mapper.toEntity
import dev.egermeister.decksy.domain.learning.LearningEngine
import dev.egermeister.decksy.domain.model.training.Answer
import dev.egermeister.decksy.domain.model.training.Candidate
import dev.egermeister.decksy.domain.model.training.Direction
import dev.egermeister.decksy.domain.model.training.PlannedCard
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.model.training.SlotIdentity
import dev.egermeister.decksy.domain.model.training.StudyDay
import dev.egermeister.decksy.domain.model.training.StudyProgress
import dev.egermeister.decksy.domain.model.training.TrainingSession
import dev.egermeister.decksy.domain.model.training.TrainingSlot
import dev.egermeister.decksy.domain.model.training.TrainingSnapshot
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Suppress("TooManyFunctions") // Implements the training port and transactional snapshot mapping.
internal class RoomTrainingRepository(
    private val database: DecksyDatabase,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val zone: () -> ZoneId,
    private val random: Random,
    private val writeGuard: SettingsWriteGuard = SettingsWriteGuard(),
) : TrainingRepository {
    private val dao = database.trainingDao()
    private val sessions = database.sessionDao()
    private var cachedPlan: Pair<List<Candidate>, List<PlannedCard>>? = null

    override fun observeSelectedDeck() = database.deckManagementDao().observeSelected(BUNDLED_DECK_ID)
        .map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun preview(deckId: String): List<PlannedCard> = database.withTransaction {
        sessions.active(deckId)?.let { return@withTransaction it.toDomain().slots.map { slot -> slot.card } }
        plan(deckId)
    }

    private suspend fun mode(deckId: String): PracticeMode =
        database.deckDao().findDeck(deckId)?.practiceMode?.let(PracticeMode::valueOf) ?: PracticeMode.EN_TO_RU

    override suspend fun switchMode(deckId: String, mode: PracticeMode, confirmedSessionId: String?): Boolean =
        writeGuard.withLock {
            database.withTransaction {
                val active = sessions.active(deckId)
                if (active?.sessionId != confirmedSessionId) return@withTransaction false
                if (mode == mode(deckId)) return@withTransaction true
                check(dao.setMode(deckId, mode.name) == 1)
                if (active != null) {
                    sessions.save(active.copy(status = SessionStatus.ENDED.name, finishedAt = clock.millis()))
                }
                sessions.clearUndo()
                cachedPlan = null
                true
            }
        }

    override suspend fun start(deckId: String): TrainingSession? = database.withTransaction {
        sessions.active(deckId)?.let { return@withTransaction it.toDomain() }
        val plan = plan(deckId)
        if (plan.isEmpty()) return@withTransaction null
        sessions.clearUndo()
        val session =
            StudySessionEntity(
                UUID.randomUUID().toString(),
                deckId,
                mode(deckId).name,
                SessionStatus.ACTIVE.name,
                0,
                clock.millis(),
                null,
            )
        sessions.save(session)
        plan.forEachIndexed { index, card ->
            sessions.save(
                SessionSlotEntity(
                    session.sessionId,
                    index,
                    deckId,
                    card.cardId,
                    card.originallyNew,
                    null,
                    null,
                    null,
                    null,
                    direction = card.direction.name,
                ),
            )
        }
        cachedPlan = null
        session.toDomain()
    }

    override fun observeSession(sessionId: String): Flow<TrainingSession?> =
        database.invalidationTracker.createFlow("study_sessions", "session_slots", "cards").map {
            database.withTransaction {
                sessions.session(sessionId)?.takeUnless { it.status == SessionStatus.ENDED.name }?.toDomain()
            }
        }

    override fun observeProgress(deckId: String): Flow<StudyProgress> =
        database.invalidationTracker.createFlow("card_progress", "study_days", "cards", "decks", "study_sessions").map {
            database.withTransaction {
                progress(deckId)
            }
        }

    override fun observeDay(date: LocalDate): Flow<StudyDay?> = dao.observeDay(date.toString()).map { it?.toDomain() }

    override suspend fun hasEligibleCards(deckId: String): Boolean = dao.hasEligibleCards(deckId)

    override fun observeSnapshot(sessionId: String): Flow<TrainingSnapshot> = database.invalidationTracker
        .createFlow(
            "study_sessions",
            "session_slots",
            "cards",
            "card_progress",
            "study_days",
            "decks",
        ).map {
            database.withTransaction {
                val session = sessions.session(sessionId)
                    ?.takeUnless { it.status == SessionStatus.ENDED.name }
                val deckId = session?.deckId ?: BUNDLED_DECK_ID
                TrainingSnapshot(
                    session?.toDomain(),
                    progress(deckId),
                    nextPlanSize = if (session?.status == SessionStatus.COMPLETED.name) nextPlanSize(deckId) else 0,
                )
            }
        }

    private suspend fun nextPlanSize(deckId: String): Int =
        sessions.active(deckId)?.let { sessions.slotCount(it.sessionId) } ?: plan(deckId).size

    private suspend fun progress(deckId: String) = StudyProgress(
        dao.seen(deckId),
        dao.total(deckId),
        dao.days().map { it.toDomain() },
        mode(deckId),
        sessions.active(deckId)?.sessionId,
    )

    override suspend fun revealHint(slot: SlotIdentity): Boolean =
        sessions.revealHint(slot.sessionId, slot.index, slot.cardId, slot.attempt) == 1

    override suspend fun submit(slot: SlotIdentity, answer: Answer): Boolean {
        writeGuard.awaitAcceptedWrites()
        return writeGuard.withLock {
            database.withTransaction {
                val session = sessions.session(slot.sessionId) ?: return@withTransaction false
                if (session.status != SessionStatus.ACTIVE.name ||
                    session.nextSlot != slot.index
                ) {
                    return@withTransaction false
                }
                val current = sessions.slot(slot.sessionId, slot.index) ?: return@withTransaction false
                if (current.cardId != slot.cardId || current.attempt != slot.attempt) return@withTransaction false
                if (current.answer != null) return@withTransaction false
                val previous = dao.progress(session.deckId, slot.cardId, current.direction)
                val goal = settings.settings.first().dailyGoal
                val now = clock.instant()
                val date = now.atZone(zone()).toLocalDate().toString()
                val day = dao.day(date) ?: StudyDayEntity(date, null, 0, null)
                val progress = LearningEngine.answer(previous?.toDomain(), answer, now)
                sessions.clearUndo()
                dao.save(progress.toEntity(session.deckId, slot.cardId, current.direction))
                dao.save(day.copy(goalSnapshot = day.goalSnapshot ?: goal, creditedCount = day.creditedCount + 1))
                sessions.save(
                    current.copy(
                        answer = answer.name,
                        answeredAt = now.toEpochMilli(),
                        localDate = date,
                        undoSnapshot = if (answer == Answer.KNOWN) Json.encodeToString(previous) else null,
                    ),
                )
                val next = session.nextSlot + 1
                val finished = next == sessions.slotCount(slot.sessionId)
                sessions.save(
                    session.copy(
                        nextSlot = next,
                        status = if (finished) SessionStatus.COMPLETED.name else SessionStatus.ACTIVE.name,
                        finishedAt = if (finished) now.toEpochMilli() else null,
                    ),
                )
                cachedPlan = null
                true
            }
        }
    }

    override suspend fun undoExclusion(slot: SlotIdentity): Boolean = writeGuard.withLock {
        database.withTransaction {
            val session = sessions.session(slot.sessionId) ?: return@withTransaction false
            if (session.status == SessionStatus.ENDED.name) return@withTransaction false
            if (session.nextSlot != slot.index + 1) return@withTransaction false
            if (sessions.hasOtherActive(session.sessionId, session.deckId)) return@withTransaction false
            val current = sessions.slot(slot.sessionId, slot.index) ?: return@withTransaction false
            if (current.cardId != slot.cardId ||
                current.attempt != slot.attempt ||
                current.answer != Answer.KNOWN.name
            ) {
                return@withTransaction false
            }
            val snapshot = current.undoSnapshot ?: return@withTransaction false
            val previous = Json.decodeFromString<CardProgressEntity?>(snapshot)
            if (previous == null) {
                dao.deleteProgress(session.deckId, current.cardId, current.direction)
            } else {
                dao.save(previous)
            }
            val day = requireNotNull(dao.day(requireNotNull(current.localDate)))
            val count = day.creditedCount - 1
            dao.save(day.copy(creditedCount = count, goalSnapshot = if (count == 0) null else day.goalSnapshot))
            sessions.save(
                current.copy(
                    answer = null,
                    answeredAt = null,
                    localDate = null,
                    undoSnapshot = null,
                    attempt = Math.incrementExact(current.attempt),
                    hintRevealed = false,
                ),
            )
            sessions.save(session.copy(status = SessionStatus.ACTIVE.name, nextSlot = slot.index, finishedAt = null))
            cachedPlan = null
            true
        }
    }

    override suspend fun dismissUndo(slot: SlotIdentity): Boolean = database.withTransaction {
        sessions.dismissUndo(slot.sessionId, slot.index, slot.cardId, slot.attempt) == 1
    }

    private suspend fun plan(deckId: String): List<PlannedCard> {
        val mode = mode(deckId)
        val directions = Direction.entries.filter { mode == PracticeMode.MIXED || it.name == mode.name }
        val progress = dao.progress(deckId).associateBy { it.cardId to it.direction }
        val candidates = dao.candidates(deckId).flatMap { card ->
            directions.map { direction ->
                val previous = progress[card.cardId to direction.name]
                Candidate(card.cardId, card.ordinal, previous?.toDomain(), direction)
            }
        }
        val now = clock.instant()
        // Include the due partition in the key: crossing a due instant invalidates a preview.
        val selected = LearningEngine.select(candidates, now)
        val cached = cachedPlan
        if (cached?.first == candidates && cached.second.toSet() == selected.toSet()) return cached.second
        return selected.shuffled(random).also { cachedPlan = candidates to it }
    }

    private suspend fun StudySessionEntity.toDomain(): TrainingSession {
        val content = sessions.cards(sessionId).associateBy { it.cardId }
        return TrainingSession(
            sessionId,
            deckId,
            sessions.slots(sessionId).map {
                TrainingSlot(
                    PlannedCard(it.cardId, it.originallyNew, Direction.valueOf(it.direction)),
                    content.getValue(it.cardId).toDomain(),
                    it.answer?.let(Answer::valueOf),
                    it.answeredAt?.let(Instant::ofEpochMilli),
                    it.localDate?.let(LocalDate::parse),
                    it.attempt,
                    undoAvailable = it.undoSnapshot != null,
                    hintRevealed = it.hintRevealed,
                )
            },
            nextSlot,
        )
    }
}
