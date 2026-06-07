package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Alarm
import com.example.data.model.AlarmHistory
import com.example.data.database.NoteEntity
import com.example.data.repository.AlarmRepository
import com.example.receiver.AlarmScheduler
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

class AlarmViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AlarmRepository.getRepository(application)
    private val sharedPrefs: SharedPreferences = application.getSharedPreferences("AlarmPrefs", Context.MODE_PRIVATE)

    // Alarms flow from Room
    val allAlarms: StateFlow<List<Alarm>> = repository.allAlarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Notes flow from Room
    val allNotes: StateFlow<List<NoteEntity>> = repository.allNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // History logs flow
    val alarmHistory: StateFlow<List<AlarmHistory>> = repository.alarmHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Theme selector
    private val _currentTheme = MutableStateFlow(sharedPrefs.getString("app_theme", "Deep Slate") ?: "Deep Slate")
    val currentTheme: StateFlow<String> = _currentTheme.asStateFlow()

    // Light vs Dark Theme Selection toggle
    private val _isDarkTheme = MutableStateFlow(sharedPrefs.getBoolean("is_dark_theme", true))
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    fun toggleDarkTheme() {
        val nextVal = !_isDarkTheme.value
        sharedPrefs.edit().putBoolean("is_dark_theme", nextVal).apply()
        _isDarkTheme.value = nextVal
    }

    // Authentication session state (Google session persistence)
    private val _isUserLoggedIn = MutableStateFlow(sharedPrefs.getBoolean("is_logged_in", false))
    val isUserLoggedIn: StateFlow<Boolean> = _isUserLoggedIn.asStateFlow()

    private val _userName = MutableStateFlow(sharedPrefs.getString("user_name", "Ashish Dudhat") ?: "Ashish Dudhat")
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _userEmail = MutableStateFlow(sharedPrefs.getString("user_email", "ashishdudhat1995@gmail.com") ?: "ashishdudhat1995@gmail.com")
    val userEmail: StateFlow<String> = _userEmail.asStateFlow()

    private val _userPhoto = MutableStateFlow(sharedPrefs.getString("user_photo", "https://api.dicebear.com/7.x/avataaars/svg?seed=ashish") ?: "https://api.dicebear.com/7.x/avataaars/svg?seed=ashish")
    val userPhoto: StateFlow<String> = _userPhoto.asStateFlow()

    // Firestore Sync Indicators
    val isSyncingWithFirestore: StateFlow<Boolean> = repository.isSyncingWithFirestore
    val firestoreSyncStatus: StateFlow<String> = repository.firestoreSyncStatus

    // Countdown and Next Alarm tracking states
    private val _nextAlarmCountdown = MutableStateFlow("No upcoming alarms scheduled")
    val nextAlarmCountdown: StateFlow<String> = _nextAlarmCountdown.asStateFlow()

    private val _nextAlarm = MutableStateFlow<Alarm?>(null)
    val nextAlarm: StateFlow<Alarm?> = _nextAlarm.asStateFlow()

    init {
        // Automatically compute upcoming countdown periodically
        viewModelScope.launch {
            allAlarms.collect { alarms ->
                updateNextAlarmCountdown(alarms)
            }
        }

        // Live ticking of countdown text every minute
        viewModelScope.launch {
            while (true) {
                updateNextAlarmCountdown(allAlarms.value)
                kotlinx.coroutines.delay(60000) // update once every minute
            }
        }
    }

    // Google Authentication Mock handlers
    fun signInWithGoogle(email: String, name: String) {
        viewModelScope.launch {
            sharedPrefs.edit().apply {
                putBoolean("is_logged_in", true)
                putString("user_name", name)
                putString("user_email", email)
                putString("user_photo", "https://api.dicebear.com/7.x/avataaars/svg?seed=${name.trim()}")
                apply()
            }
            _isUserLoggedIn.value = true
            _userName.value = name
            _userEmail.value = email
            _userPhoto.value = "https://api.dicebear.com/7.x/avataaars/svg?seed=${name.trim()}"
            
            // Log authentication history entry
            repository.insertHistory(
                AlarmHistory(
                    alarmId = -999,
                    alarmLabel = "Authentication",
                    alarmTime = "--:--",
                    actionTaken = "Logged in as $name"
                )
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            sharedPrefs.edit().apply {
                putBoolean("is_logged_in", false)
                apply()
            }
            _isUserLoggedIn.value = false
            
            // Log logout history
            repository.insertHistory(
                AlarmHistory(
                    alarmId = -999,
                    alarmLabel = "Authentication",
                    alarmTime = "--:--",
                    actionTaken = "Logged out"
                )
            )
        }
    }

    // Theme Switcher API
    fun changeTheme(themeName: String) {
        sharedPrefs.edit().putString("app_theme", themeName).apply()
        _currentTheme.value = themeName
    }

    // Alarms Operations
    fun createAlarm(alarm: Alarm) {
        viewModelScope.launch {
            val newId = repository.insertAlarm(alarm)
            val insertedAlarm = alarm.copy(id = newId)
            
            // Trigger scheduling via AlarmManager
            AlarmScheduler.scheduleAlarm(getApplication(), insertedAlarm)
            
            // Recalculate countdown
            updateNextAlarmCountdown(allAlarms.value)
        }
    }

    fun updateAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repository.updateAlarm(alarm)
            
            // Re-schedule or cancel in AlarmManager based on enabled state
            if (alarm.enabled) {
                AlarmScheduler.scheduleAlarm(getApplication(), alarm)
            } else {
                AlarmScheduler.cancelAlarm(getApplication(), alarm)
            }
            
            // Recalculate countdown
            updateNextAlarmCountdown(allAlarms.value)
        }
    }

    fun toggleAlarm(alarm: Alarm) {
        val updated = alarm.copy(enabled = !alarm.enabled)
        updateAlarm(updated)
    }

    fun deleteAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repository.deleteAlarm(alarm)
            AlarmScheduler.cancelAlarm(getApplication(), alarm)
            updateNextAlarmCountdown(allAlarms.value)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    // Notes Handlers
    fun createNote(title: String, content: String, colorHex: String) {
        viewModelScope.launch {
            repository.insertNote(NoteEntity(title = title, content = content, colorHex = colorHex))
        }
    }

    fun updateNote(note: NoteEntity) {
        viewModelScope.launch {
            repository.updateNote(note)
        }
    }

    fun deleteNote(note: NoteEntity) {
        viewModelScope.launch {
            repository.deleteNote(note)
        }
    }

    // Calculations for nearest upcoming alarm
    private fun updateNextAlarmCountdown(alarms: List<Alarm>) {
        val activeAlarms = alarms.filter { it.enabled }
        if (activeAlarms.isEmpty()) {
            _nextAlarm.value = null
            _nextAlarmCountdown.value = "No active alarms scheduled"
            return
        }

        var nearestAlarm: Alarm? = null
        var minTriggerTime = Long.MAX_VALUE

        for (alarm in activeAlarms) {
            val triggerTime = AlarmScheduler.calculateNextTriggerTime(alarm)
            if (triggerTime < minTriggerTime) {
                minTriggerTime = triggerTime
                nearestAlarm = alarm
            }
        }

        _nextAlarm.value = nearestAlarm
        if (minTriggerTime != Long.MAX_VALUE) {
            _nextAlarmCountdown.value = AlarmScheduler.getCountdownText(minTriggerTime)
        } else {
            _nextAlarmCountdown.value = "Active alarms scheduled"
        }
    }
}
