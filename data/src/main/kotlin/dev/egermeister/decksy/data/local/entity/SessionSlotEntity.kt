package dev.egermeister.decksy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "session_slots",
    primaryKeys = ["sessionId", "slotIndex"],
    foreignKeys = [
        ForeignKey(
            entity = StudySessionEntity::class,
            parentColumns = ["sessionId", "deckId"],
            childColumns = ["sessionId", "deckId"],
        ),
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["deckId", "cardId"],
            childColumns = ["deckId", "cardId"],
        ),
    ],
    indices = [
        Index(value = ["undoSnapshot"]),
        Index(value = ["sessionId", "deckId"]),
        Index(value = ["deckId", "cardId"]),
        Index(value = ["sessionId", "cardId"], unique = true),
    ],
)
internal data class SessionSlotEntity(
    val sessionId: String,
    val slotIndex: Int,
    val deckId: String,
    val cardId: String,
    val originallyNew: Boolean,
    val answer: String?,
    val answeredAt: Long?,
    val localDate: String?,
    val undoSnapshot: String?,
    @ColumnInfo(defaultValue = "0") val attempt: Long = 0,
    @ColumnInfo(defaultValue = "EN_TO_RU") val direction: String = "EN_TO_RU",
    @ColumnInfo(defaultValue = "0") val hintRevealed: Boolean = false,
)
