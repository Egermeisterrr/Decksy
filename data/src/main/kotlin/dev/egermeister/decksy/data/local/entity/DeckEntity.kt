package dev.egermeister.decksy.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "decks")
internal data class DeckEntity(
    @PrimaryKey val deckId: String,
    val contentVersion: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
)
