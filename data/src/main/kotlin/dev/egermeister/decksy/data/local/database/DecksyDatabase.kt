package dev.egermeister.decksy.data.local.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import dev.egermeister.decksy.data.local.dao.DeckDao
import dev.egermeister.decksy.data.local.dao.DeckManagementDao
import dev.egermeister.decksy.data.local.dao.SessionDao
import dev.egermeister.decksy.data.local.dao.TrainingDao
import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.CardProgressEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.data.local.entity.SessionSlotEntity
import dev.egermeister.decksy.data.local.entity.StudyDayEntity
import dev.egermeister.decksy.data.local.entity.StudySessionEntity

@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        CardProgressEntity::class,
        StudySessionEntity::class,
        SessionSlotEntity::class,
        StudyDayEntity::class,
    ],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
    exportSchema = true,
)
internal abstract class DecksyDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    abstract fun trainingDao(): TrainingDao

    abstract fun deckDao(): DeckDao

    abstract fun deckManagementDao(): DeckManagementDao
}
