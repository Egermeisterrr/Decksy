package dev.egermeister.decksy.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "study_days")
internal data class StudyDayEntity(
    @PrimaryKey val localDate: String,
    val goalSnapshot: Int?,
    val creditedCount: Int,
    val remindedAt: Long?,
)
