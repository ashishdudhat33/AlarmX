package com.example.data.database

import android.content.Context
import androidx.room.*
import com.example.data.model.Alarm
import com.example.data.model.AlarmHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val hour: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean,
    val repeatDays: String, // Comma-separated: "Mon,Wed,Fri"
    val ringtone: String,
    val snoozeMinutes: Int,
    val isOneTime: Boolean,
    val createdAt: Long,
    val note: String = ""
) {
    fun toDomain(): Alarm {
        return Alarm(
            id = id,
            hour = hour,
            minute = minute,
            label = label,
            enabled = enabled,
            repeatDays = if (repeatDays.isEmpty()) emptyList() else repeatDays.split(","),
            ringtone = ringtone,
            snoozeMinutes = snoozeMinutes,
            isOneTime = isOneTime,
            createdAt = createdAt,
            note = note
        )
    }

    companion object {
        fun fromDomain(alarm: Alarm): AlarmEntity {
            return AlarmEntity(
                id = alarm.id,
                hour = alarm.hour,
                minute = alarm.minute,
                label = alarm.label,
                enabled = alarm.enabled,
                repeatDays = alarm.repeatDays.joinToString(","),
                ringtone = alarm.ringtone,
                snoozeMinutes = alarm.snoozeMinutes,
                isOneTime = alarm.isOneTime,
                createdAt = alarm.createdAt,
                note = alarm.note
            )
        }
    }
}

@Entity(tableName = "alarm_history")
data class AlarmHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val alarmId: Int,
    val alarmLabel: String,
    val alarmTime: String,
    val triggerTime: Long,
    val actionTaken: String // "Triggered", "Snoozed", "Dismissed"
) {
    fun toDomain(): AlarmHistory {
        return AlarmHistory(
            id = id,
            alarmId = alarmId,
            alarmLabel = alarmLabel,
            alarmTime = alarmTime,
            triggerTime = triggerTime,
            actionTaken = actionTaken
        )
    }

    companion object {
        fun fromDomain(history: AlarmHistory): AlarmHistoryEntity {
            return AlarmHistoryEntity(
                id = history.id,
                alarmId = history.alarmId,
                alarmLabel = history.alarmLabel,
                alarmTime = history.alarmTime,
                triggerTime = history.triggerTime,
                actionTaken = history.actionTaken
            )
        }
    }
}

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    fun getAllAlarmsFlow(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    suspend fun getAllAlarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getAlarmById(id: Int): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Delete
    suspend fun deleteAlarm(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: Int)
}

@Dao
interface AlarmHistoryDao {
    @Query("SELECT * FROM alarm_history ORDER BY triggerTime DESC")
    fun getAllHistoryFlow(): Flow<List<AlarmHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: AlarmHistoryEntity)

    @Query("DELETE FROM alarm_history")
    suspend fun clearHistory()
}

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val content: String,
    val colorHex: String = "#FFD54F",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun getAllNotesFlow(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Int): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: Int)
}

@Database(entities = [AlarmEntity::class, AlarmHistoryEntity::class, NoteEntity::class], version = 3, exportSchema = false)
abstract class AlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmHistoryDao(): AlarmHistoryDao
    abstract fun noteDao(): NoteDao

    companion object {
        @Volatile
        private var INSTANCE: AlarmDatabase? = null

        fun getDatabase(context: Context): AlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AlarmDatabase::class.java,
                    "alarm_clock_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
