package dev.egermeister.decksy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "study_sessions",
    foreignKeys = [ForeignKey(entity = DeckEntity::class, parentColumns = ["deckId"], childColumns = ["deckId"])],
    indices = [Index(value = ["deckId", "direction", "status"]), Index(value = ["sessionId", "deckId"], unique = true)],
)
internal data class StudySessionEntity(
    @PrimaryKey val sessionId: String,
    val deckId: String,
    val direction: String,
    val status: String,
    val nextSlot: Int,
    val startedAt: Long,
    val finishedAt: Long?,
)
