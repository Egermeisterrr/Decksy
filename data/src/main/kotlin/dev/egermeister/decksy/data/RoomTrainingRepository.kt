package dev.egermeister.decksy.data

import androidx.room.withTransaction
import dev.egermeister.decksy.domain.Answer
import dev.egermeister.decksy.domain.Candidate
import dev.egermeister.decksy.domain.CardProgress
import dev.egermeister.decksy.domain.LearningEngine
import dev.egermeister.decksy.domain.PlannedCard
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.SlotIdentity
import dev.egermeister.decksy.domain.StudyDay
import dev.egermeister.decksy.domain.StudyProgress
import dev.egermeister.decksy.domain.TrainingRepository
import dev.egermeister.decksy.domain.TrainingSession
import dev.egermeister.decksy.domain.TrainingSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random

internal class RoomTrainingRepository(
    private val database: DecksyDatabase,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val zone: () -> ZoneId,
    private val random: Random,
) : TrainingRepository {
    private val dao = database.trainingDao()
    private val sessions = database.sessionDao()
    private var cachedPlan: Pair<List<Candidate>, List<PlannedCard>>? = null

    override suspend fun preview(deckId: String): List<PlannedCard> =
        database.withTransaction {
            sessions.active(deckId)?.let { return@withTransaction it.toDomain().slots.map { slot -> slot.card } }
            plan(deckId)
        }

    override suspend fun start(deckId: String): TrainingSession? =
        database.withTransaction {
            sessions.active(deckId)?.let { return@withTransaction it.toDomain() }
            val plan = plan(deckId)
            if (plan.isEmpty()) return@withTransaction null
            sessions.clearUndo()
            val session =
                StudySessionEntity(
                    UUID.randomUUID().toString(),
                    deckId,
                    DIRECTION,
                    "ACTIVE",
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
                    ),
                )
            }
            cachedPlan = null
            session.toDomain()
        }

    override fun observeSession(sessionId: String): Flow<TrainingSession?> =
        database.invalidationTracker.createFlow("study_sessions", "session_slots", "cards").map {
            database.withTransaction { sessions.session(sessionId)?.toDomain() }
        }

    override fun observeProgress(deckId: String): Flow<StudyProgress> =
        database.invalidationTracker.createFlow("card_progress", "study_days", "cards").map {
            database.withTransaction {
                val ids = dao.cards(deckId).map { it.cardId }.toSet()
                StudyProgress(
                    dao.progress(deckId).count { it.cardId in ids },
                    ids.size,
                    dao.days().map { StudyDay(LocalDate.parse(it.localDate), it.goalSnapshot, it.creditedCount) },
                )
            }
        }

    override suspend fun submit(
        slot: SlotIdentity,
        answer: Answer,
    ): Boolean =
        database.withTransaction {
            val session = sessions.session(slot.sessionId) ?: return@withTransaction false
            if (session.status != "ACTIVE" || session.nextSlot != slot.index) return@withTransaction false
            val current = sessions.slots(slot.sessionId).getOrNull(slot.index) ?: return@withTransaction false
            if (current.cardId != slot.cardId || current.attempt != slot.attempt) return@withTransaction false
            if (current.answer != null) return@withTransaction false
            val previous = dao.progress(session.deckId).find { it.cardId == slot.cardId }
            val goal = settings.settings.first().dailyGoal
            val now = clock.instant()
            val date = now.atZone(zone()).toLocalDate().toString()
            val day = dao.days().find { it.localDate == date } ?: StudyDayEntity(date, null, 0, null)
            val progress = LearningEngine.answer(previous?.toDomain(), answer, now)
            sessions.clearUndo()
            dao.save(progress.toEntity(session.deckId, slot.cardId))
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
            val finished = next == sessions.slots(slot.sessionId).size
            sessions.save(
                session.copy(
                    nextSlot = next,
                    status = if (finished) "COMPLETED" else "ACTIVE",
                    finishedAt = if (finished) now.toEpochMilli() else null,
                ),
            )
            cachedPlan = null
            true
        }

    override suspend fun undoExclusion(slot: SlotIdentity): Boolean =
        database.withTransaction {
            val session = sessions.session(slot.sessionId) ?: return@withTransaction false
            if (session.nextSlot != slot.index + 1) return@withTransaction false
            if (sessions.hasOtherActive(session.sessionId)) return@withTransaction false
            val current = sessions.slots(slot.sessionId).getOrNull(slot.index) ?: return@withTransaction false
            if (current.cardId != slot.cardId ||
                current.attempt != slot.attempt ||
                current.answer != Answer.KNOWN.name
            ) {
                return@withTransaction false
            }
            val snapshot = current.undoSnapshot ?: return@withTransaction false
            val previous = Json.decodeFromString<CardProgressEntity?>(snapshot)
            if (previous == null) dao.deleteProgress(session.deckId, current.cardId) else dao.save(previous)
            val day = dao.days().first { it.localDate == current.localDate }
            val count = day.creditedCount - 1
            dao.save(day.copy(creditedCount = count, goalSnapshot = if (count == 0) null else day.goalSnapshot))
            sessions.save(
                current.copy(
                    answer = null,
                    answeredAt = null,
                    localDate = null,
                    undoSnapshot = null,
                    attempt = Math.incrementExact(current.attempt),
                ),
            )
            sessions.save(session.copy(status = "ACTIVE", nextSlot = slot.index, finishedAt = null))
            cachedPlan = null
            true
        }

    override suspend fun dismissUndo(slot: SlotIdentity): Boolean =
        database.withTransaction {
            sessions.dismissUndo(slot.sessionId, slot.index, slot.cardId, slot.attempt) == 1
        }

    private suspend fun plan(deckId: String): List<PlannedCard> {
        val progress = dao.progress(deckId).associateBy { it.cardId }
        val candidates = dao.cards(deckId).map { Candidate(it.cardId, it.ordinal, progress[it.cardId]?.toDomain()) }
        val now = clock.instant()
        // Include the due partition in the key: crossing a due instant invalidates a preview.
        val selected = LearningEngine.plan(candidates, now, Random(0))
        val cached = cachedPlan
        if (cached?.first == candidates && cached.second.toSet() == selected.toSet()) return cached.second
        return LearningEngine.plan(candidates, now, random).also { cachedPlan = candidates to it }
    }

    private suspend fun StudySessionEntity.toDomain(): TrainingSession {
        val content = sessions.cards(sessionId).associateBy { it.cardId }
        return TrainingSession(
            sessionId,
            deckId,
            sessions.slots(sessionId).map {
                TrainingSlot(
                    PlannedCard(it.cardId, it.originallyNew),
                    content.getValue(it.cardId).toDomain(),
                    it.answer?.let(Answer::valueOf),
                    it.answeredAt?.let(Instant::ofEpochMilli),
                    it.localDate?.let(LocalDate::parse),
                    it.attempt,
                    undoAvailable = it.undoSnapshot != null,
                )
            },
            nextSlot,
        )
    }

    private companion object {
        const val DIRECTION = "EN_TO_RU"
    }
}

private fun CardProgressEntity.toDomain() =
    CardProgress(
        Instant.ofEpochMilli(seenAt),
        excluded,
        reviewLevel,
        dueAt?.let(Instant::ofEpochMilli),
        Instant.ofEpochMilli(lastSeenAt),
        lastRating?.let(Answer::valueOf),
    )

private fun CardProgress.toEntity(
    deckId: String,
    cardId: String,
) = CardProgressEntity(
    deckId,
    cardId,
    "EN_TO_RU",
    seenAt.toEpochMilli(),
    excluded,
    reviewLevel,
    dueAt?.toEpochMilli(),
    lastSeenAt.toEpochMilli(),
    lastRating?.name,
)
