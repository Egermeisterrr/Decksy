package dev.egermeister.decksy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "card_progress",
    primaryKeys = ["deckId", "cardId", "direction"],
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["deckId", "cardId"],
            childColumns = ["deckId", "cardId"],
        ),
    ],
    indices = [Index(value = ["deckId", "direction", "excluded", "dueAt"])],
)
@kotlinx.serialization.Serializable
internal data class CardProgressEntity(
    val deckId: String,
    val cardId: String,
    val direction: String,
    val seenAt: Long,
    val excluded: Boolean,
    val reviewLevel: Int?,
    val dueAt: Long?,
    val lastSeenAt: Long,
    val lastRating: String?,
)
