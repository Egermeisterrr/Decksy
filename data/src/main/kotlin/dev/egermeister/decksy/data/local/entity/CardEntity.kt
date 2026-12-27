package dev.egermeister.decksy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "cards",
    primaryKeys = ["deckId", "cardId"],
    foreignKeys = [ForeignKey(entity = DeckEntity::class, parentColumns = ["deckId"], childColumns = ["deckId"])],
    indices = [Index(value = ["deckId", "retired", "ordinal"])],
)
internal data class CardEntity(
    val deckId: String,
    val cardId: String,
    val term: String,
    val translation: String,
    val example: String,
    val highlight: String,
    val partOfSpeech: String,
    val level: String,
    val ordinal: Int,
    val retired: Boolean = false,
    val reverseHint: String? = null,
)
