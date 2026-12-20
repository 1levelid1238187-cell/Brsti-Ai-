package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "memory_preferences")
data class MemoryPreferenceEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val scheduleText: String,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val isFromUser: Boolean,
    val mediaType: String? = null, // "IMAGE" | "VIDEO" | null
    val mediaUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "SENT", // "SENT" | "PENDING" | "FAILED"
    val secondaryMediaUri: String? = null,
    val forcePhotoEdit: Boolean = false,
    val sessionId: String = "default"
)

@Entity(tableName = "smart_notes")
data class SmartNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String = "",
    val category: String = "NOTE", // "NOTE" | "SHOPPING" | "TASK"
    val isChecked: Boolean = false,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface MemoryPreferenceDao {
    @Query("SELECT * FROM memory_preferences ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MemoryPreferenceEntity>>

    @Query("SELECT * FROM memory_preferences ORDER BY updatedAt DESC")
    suspend fun getAll(): List<MemoryPreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MemoryPreferenceEntity)

    @Query("DELETE FROM memory_preferences WHERE key = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM memory_preferences")
    suspend fun clearAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY createdAt DESC")
    suspend fun getAll(): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Query("UPDATE reminders SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatSessionDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    suspend fun getAll(): List<ChatSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ChatSessionEntity)

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTitle(id: String, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY id ASC")
    fun observeForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY id DESC LIMIT 20")
    suspend fun getRecent(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY id DESC LIMIT 20")
    suspend fun getRecentForSession(sessionId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE isFromUser = 1 AND syncStatus = 'PENDING' ORDER BY id ASC")
    suspend fun getPendingUserMessages(): List<ChatMessageEntity>

    @Query("SELECT COUNT(*) FROM chat_messages WHERE isFromUser = 1 AND syncStatus = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE chat_messages SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, status: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface SmartNoteDao {
    @Query("SELECT * FROM smart_notes ORDER BY isPinned DESC, isChecked ASC, updatedAt DESC")
    fun observeAll(): Flow<List<SmartNoteEntity>>

    @Query("SELECT * FROM smart_notes ORDER BY isPinned DESC, isChecked ASC, updatedAt DESC")
    suspend fun getAll(): List<SmartNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: SmartNoteEntity): Long

    @Query("UPDATE smart_notes SET isChecked = :checked, updatedAt = :now WHERE id = :id")
    suspend fun setChecked(id: Long, checked: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE smart_notes SET isPinned = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM smart_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM smart_notes WHERE isChecked = 1")
    suspend fun clearChecked()
}

@Database(
    entities = [
        MemoryPreferenceEntity::class,
        ReminderEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        SmartNoteEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class BrstiDatabase : RoomDatabase() {
    abstract fun memoryPreferenceDao(): MemoryPreferenceDao
    abstract fun reminderDao(): ReminderDao
    abstract fun chatSessionDao(): ChatSessionDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun smartNoteDao(): SmartNoteDao

    companion object {
        @Volatile
        private var INSTANCE: BrstiDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        text TEXT NOT NULL,
                        isFromUser INTEGER NOT NULL,
                        mediaType TEXT,
                        mediaUri TEXT,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS smart_notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        category TEXT NOT NULL,
                        isChecked INTEGER NOT NULL,
                        isPinned INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'SENT'")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN secondaryMediaUri TEXT")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN forcePhotoEdit INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_sessions (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                val now = System.currentTimeMillis()
                db.execSQL(
                    "INSERT OR IGNORE INTO chat_sessions (id, title, createdAt, updatedAt) VALUES ('default', 'Main Conversation', $now, $now)"
                )
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN sessionId TEXT NOT NULL DEFAULT 'default'")
            }
        }

        fun getInstance(context: Context): BrstiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrstiDatabase::class.java,
                    "brsti_assistant.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { INSTANCE = it }
            }
        }
    }
}

class MemoryAndReminderRepository(private val database: BrstiDatabase) {
    private val memoryDao = database.memoryPreferenceDao()
    private val reminderDao = database.reminderDao()
    private val chatSessionDao = database.chatSessionDao()
    private val chatDao = database.chatMessageDao()
    private val smartNoteDao = database.smartNoteDao()

    val memories: Flow<List<MemoryPreferenceEntity>> = memoryDao.observeAll()
    val reminders: Flow<List<ReminderEntity>> = reminderDao.observeAll()
    val chatSessions: Flow<List<ChatSessionEntity>> = chatSessionDao.observeAll()
    val chatMessages: Flow<List<ChatMessageEntity>> = chatDao.observeAll()
    val pendingChatCount: Flow<Int> = chatDao.observePendingCount()
    val smartNotes: Flow<List<SmartNoteEntity>> = smartNoteDao.observeAll()

    suspend fun getMemoriesSnapshot(): List<MemoryPreferenceEntity> = memoryDao.getAll()

    suspend fun getRemindersSnapshot(): List<ReminderEntity> = reminderDao.getAll()

    suspend fun saveMemory(key: String, value: String) {
        memoryDao.upsert(MemoryPreferenceEntity(key = key.trim(), value = value.trim()))
    }

    suspend fun deleteMemory(key: String) = memoryDao.deleteByKey(key)

    suspend fun clearMemories() = memoryDao.clearAll()

    suspend fun addReminder(title: String, scheduleText: String): Long {
        return reminderDao.insert(ReminderEntity(title = title.trim(), scheduleText = scheduleText.trim()))
    }

    suspend fun toggleReminder(id: Long, completed: Boolean) = reminderDao.setCompleted(id, completed)

    suspend fun deleteReminder(id: Long) = reminderDao.deleteById(id)

    fun observeChatMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>> =
        chatDao.observeForSession(sessionId)

    suspend fun ensureDefaultChatSession() {
        val existing = chatSessionDao.getAll()
        if (existing.isEmpty()) {
            val now = System.currentTimeMillis()
            chatSessionDao.upsert(ChatSessionEntity(id = "default", title = "Main Conversation", createdAt = now, updatedAt = now))
        }
    }

    suspend fun createChatSession(title: String = "New Chat"): ChatSessionEntity {
        val now = System.currentTimeMillis()
        val session = ChatSessionEntity(
            id = "chat_${now}_${(100..999).random()}",
            title = title.trim().ifBlank { "New Chat" },
            createdAt = now,
            updatedAt = now
        )
        chatSessionDao.upsert(session)
        return session
    }

    suspend fun renameChatSessionIfDefault(sessionId: String, firstUserText: String) {
        val clean = firstUserText.trim().take(34)
        if (clean.isBlank()) return
        val existing = chatSessionDao.getAll().firstOrNull { it.id == sessionId }
        if (existing != null && (existing.title == "Main Conversation" || existing.title == "New Chat")) {
            chatSessionDao.updateTitle(sessionId, clean)
        } else {
            chatSessionDao.touch(sessionId)
        }
    }

    suspend fun deleteChatSession(sessionId: String) {
        chatDao.clearSession(sessionId)
        chatSessionDao.deleteById(sessionId)
    }

    suspend fun getRecentChatHistory(sessionId: String? = null): List<ChatMessageEntity> =
        if (sessionId.isNullOrBlank()) chatDao.getRecent().reversed() else chatDao.getRecentForSession(sessionId).reversed()

    suspend fun getPendingUserMessages(): List<ChatMessageEntity> = chatDao.getPendingUserMessages()

    suspend fun updateChatSyncStatus(id: Long, status: String) = chatDao.updateSyncStatus(id, status)

    suspend fun addChatMessage(
        text: String,
        isFromUser: Boolean,
        mediaType: String? = null,
        mediaUri: String? = null,
        syncStatus: String = "SENT",
        secondaryMediaUri: String? = null,
        forcePhotoEdit: Boolean = false,
        sessionId: String = "default"
    ): Long {
        val now = System.currentTimeMillis()
        chatSessionDao.upsert(
            ChatSessionEntity(
                id = sessionId,
                title = chatSessionDao.getAll().firstOrNull { it.id == sessionId }?.title ?: "Main Conversation",
                createdAt = now,
                updatedAt = now
            )
        )
        return chatDao.insert(
            ChatMessageEntity(
                text = text.trim(),
                isFromUser = isFromUser,
                mediaType = mediaType,
                mediaUri = mediaUri,
                createdAt = now,
                syncStatus = syncStatus,
                secondaryMediaUri = secondaryMediaUri,
                forcePhotoEdit = forcePhotoEdit,
                sessionId = sessionId
            )
        )
    }

    suspend fun clearChatHistory(sessionId: String? = null) {
        if (sessionId.isNullOrBlank()) {
            chatDao.clearAll()
        } else {
            chatDao.clearSession(sessionId)
        }
    }

    suspend fun getSmartNotesSnapshot(): List<SmartNoteEntity> = smartNoteDao.getAll()

    suspend fun addSmartNote(title: String, content: String = "", category: String = "NOTE"): Long {
        val now = System.currentTimeMillis()
        return smartNoteDao.insert(
            SmartNoteEntity(
                title = title.trim(),
                content = content.trim(),
                category = category.uppercase().ifBlank { "NOTE" },
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun toggleSmartNoteChecked(id: Long, checked: Boolean) = smartNoteDao.setChecked(id, checked)

    suspend fun toggleSmartNotePinned(id: Long, pinned: Boolean) = smartNoteDao.setPinned(id, pinned)

    suspend fun deleteSmartNote(id: Long) = smartNoteDao.deleteById(id)

    suspend fun clearCheckedSmartNotes() = smartNoteDao.clearChecked()
}
