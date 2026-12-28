package dev.egermeister.decksy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "decks")
internal data class DeckEntity(
    @PrimaryKey val deckId: String,
    val contentVersion: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    @ColumnInfo(defaultValue = "EN_TO_RU") val practiceMode: String = "EN_TO_RU",
    @ColumnInfo(defaultValue = "0") val personal: Boolean = false,
    @ColumnInfo(defaultValue = "0") val selected: Boolean = false,
)
