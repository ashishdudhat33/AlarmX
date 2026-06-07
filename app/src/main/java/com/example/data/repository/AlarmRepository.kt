package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.database.AlarmDao
import com.example.data.database.AlarmDatabase
import com.example.data.database.AlarmEntity
import com.example.data.database.AlarmHistoryDao
import com.example.data.database.AlarmHistoryEntity
import com.example.data.database.NoteDao
import com.example.data.database.NoteEntity
import com.example.data.model.Alarm
import com.example.data.model.AlarmHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.Timestamp

class AlarmRepository(
    private val alarmDao: AlarmDao,
    private val historyDao: AlarmHistoryDao,
    private val noteDao: NoteDao,
    private val context: Context
) {
    // Reactive alarm list
    val allAlarms: Flow<List<Alarm>> = alarmDao.getAllAlarmsFlow().map { entities ->
        entities.map { it.toDomain() }
    }

    // Reactive notes list
    val allNotes: Flow<List<NoteEntity>> = noteDao.getAllNotesFlow()

    // Reactive alarm history
    val alarmHistory: Flow<List<AlarmHistory>> = historyDao.getAllHistoryFlow().map { entities ->
        entities.map { it.toDomain() }
    }

    // Mock Firestore sync state to represent syncing status to users
    private val _isSyncingWithFirestore = MutableStateFlow(false)
    val isSyncingWithFirestore: StateFlow<Boolean> = _isSyncingWithFirestore.asStateFlow()

    private val _firestoreSyncStatus = MutableStateFlow("Synced with Firestore")
    val firestoreSyncStatus: StateFlow<String> = _firestoreSyncStatus.asStateFlow()

    suspend fun getAlarmById(id: Int): Alarm? = withContext(Dispatchers.IO) {
        alarmDao.getAlarmById(id)?.toDomain()
    }

    suspend fun insertAlarm(alarm: Alarm): Int = withContext(Dispatchers.IO) {
        val entity = AlarmEntity.fromDomain(alarm)
        val newId = alarmDao.insertAlarm(entity).toInt()
        triggerFirestoreSync("insert", alarm.copy(id = newId))
        newId
    }

    suspend fun updateAlarm(alarm: Alarm) = withContext(Dispatchers.IO) {
        val entity = AlarmEntity.fromDomain(alarm)
        alarmDao.updateAlarm(entity)
        triggerFirestoreSync("update", alarm)
    }

    suspend fun deleteAlarm(alarm: Alarm) = withContext(Dispatchers.IO) {
        val entity = AlarmEntity.fromDomain(alarm)
        alarmDao.deleteAlarm(entity)
        triggerFirestoreSync("delete", alarm)
    }

    suspend fun insertHistory(history: AlarmHistory) = withContext(Dispatchers.IO) {
        val entity = AlarmHistoryEntity.fromDomain(history)
        historyDao.insertHistory(entity)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        historyDao.clearHistory()
    }

    // Notes CRUD operations
    suspend fun insertNote(note: NoteEntity): Int = withContext(Dispatchers.IO) {
        noteDao.insertNote(note).toInt()
    }

    suspend fun updateNote(note: NoteEntity) = withContext(Dispatchers.IO) {
        noteDao.updateNote(note)
    }

    suspend fun deleteNote(note: NoteEntity) = withContext(Dispatchers.IO) {
        noteDao.deleteNote(note)
    }

    // High performance exact Alarm schedule finder
    suspend fun getAllEnabledAlarms(): List<Alarm> = withContext(Dispatchers.IO) {
        alarmDao.getAllAlarms().map { it.toDomain() }.filter { it.enabled }
    }

    // Actual Firestore syncing (schema: users/{userId}/alarms/{alarmId})
    private suspend fun triggerFirestoreSync(action: String, alarm: Alarm) {
        _isSyncingWithFirestore.value = true
        _firestoreSyncStatus.value = "Saving alarm log to Cloud..."

        var finalStatus = "Synced with Local Offline Cache"
        try {
            // Retrieve actual FirebaseAuth instance
            val auth = FirebaseAuth.getInstance()
            val user = auth.currentUser
            if (user != null) {
                _firestoreSyncStatus.value = "Uploading to Cloud Firestore (users/${user.uid}/alarms/${alarm.id})..."
                val db = FirebaseFirestore.getInstance()
                val docRef = db.collection("users")
                    .document(user.uid)
                    .collection("alarms")
                    .document(alarm.id.toString())

                if (action == "delete") {
                    docRef.delete().await()
                } else {
                    val payload = hashMapOf(
                        "id" to alarm.id,
                        "hour" to alarm.hour,
                        "minute" to alarm.minute,
                        "label" to alarm.label,
                        "enabled" to alarm.enabled,
                        "repeatDays" to alarm.repeatDays,
                        "ringtone" to alarm.ringtone,
                        "snoozeMinutes" to alarm.snoozeMinutes,
                        "createdAt" to Timestamp.now()
                    )
                    docRef.set(payload).await()
                }
                Log.d("FirestoreSync", "Successfully synced path users/${user.uid}/alarms/${alarm.id} (action: $action)")
                finalStatus = "Synced with Cloud Firestore (users/${user.uid.take(6)}.../alarms/${alarm.id})"
            } else {
                Log.d("FirestoreSync", "Offline mode: No authenticated user. Stored to local Room Cache.")
                finalStatus = "Saved Locally (Please sign in to enable Cloud Sync)"
            }
        } catch (e: Exception) {
            Log.e("FirestoreSync", "Firestore sync exception: ${e.message}", e)
            finalStatus = "Cloud Sync Suspended (Database has not been initialized in Firebase Console yet)"
        }

        _isSyncingWithFirestore.value = false
        _firestoreSyncStatus.value = finalStatus
    }

    companion object {
        @Volatile
        private var INSTANCE: AlarmRepository? = null

        fun getRepository(context: Context): AlarmRepository {
            return INSTANCE ?: synchronized(this) {
                val db = AlarmDatabase.getDatabase(context)
                val repository = AlarmRepository(db.alarmDao(), db.alarmHistoryDao(), db.noteDao(), context)
                INSTANCE = repository
                repository
            }
        }
    }
}
