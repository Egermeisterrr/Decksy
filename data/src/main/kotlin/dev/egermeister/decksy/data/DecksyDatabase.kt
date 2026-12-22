package dev.egermeister.decksy.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "decks")
internal data class DeckEntity(
    @PrimaryKey val deckId: String,
    val contentVersion: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
)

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
)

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
)

@Entity(tableName = "study_days")
internal data class StudyDayEntity(
    @PrimaryKey val localDate: String,
    val goalSnapshot: Int?,
    val creditedCount: Int,
    val remindedAt: Long?,
)

@Dao
internal interface DeckDao {
    @Query("SELECT * FROM decks WHERE deckId = :deckId")
    suspend fun findDeck(deckId: String): DeckEntity?

    @Upsert
    suspend fun upsertDeck(deck: DeckEntity)

    @Query("UPDATE cards SET retired = 1 WHERE deckId = :deckId AND retired = 0")
    suspend fun retireActiveCards(deckId: String)

    @Upsert
    suspend fun upsertCards(cards: List<CardEntity>)

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND retired = 0 ORDER BY ordinal")
    fun observeActiveCards(deckId: String): Flow<List<CardEntity>>
}

@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        CardProgressEntity::class,
        StudySessionEntity::class,
        SessionSlotEntity::class,
        StudyDayEntity::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
    exportSchema = true,
)
internal abstract class DecksyDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    abstract fun trainingDao(): TrainingDao

    abstract fun deckDao(): DeckDao
}
