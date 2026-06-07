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
import com.example.data.AuthService
import com.example.data.AuthResult
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import android.os.SystemClock

data class StopwatchLap(
    val lapNumber: Int,
    val lapTime: Long,
    val cumulativeTime: Long
)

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
    private val _currentTheme = MutableStateFlow(sharedPrefs.getString("app_theme", "Black & White") ?: "Black & White")
    val currentTheme: StateFlow<String> = _currentTheme.asStateFlow()

    // World Clock States
    private val _addedCities = MutableStateFlow<List<String>>(
        sharedPrefs.getString("added_world_cities", "Europe/London,Asia/Tokyo")?.split(",")?.filter { it.isNotEmpty() } ?: listOf("Europe/London", "Asia/Tokyo")
    )
    val addedCities: StateFlow<List<String>> = _addedCities.asStateFlow()

    fun addCity(timeZoneId: String) {
        val currentList = _addedCities.value.toMutableList()
        if (!currentList.contains(timeZoneId)) {
            currentList.add(timeZoneId)
            sharedPrefs.edit().putString("added_world_cities", currentList.joinToString(",")).apply()
            _addedCities.value = currentList
        }
    }

    fun removeCity(timeZoneId: String) {
        val currentList = _addedCities.value.toMutableList()
        if (currentList.contains(timeZoneId)) {
            currentList.remove(timeZoneId)
            sharedPrefs.edit().putString("added_world_cities", currentList.joinToString(",")).apply()
            _addedCities.value = currentList
        }
    }

    // Light vs Dark Theme Selection toggle
    private val _isDarkTheme = MutableStateFlow(sharedPrefs.getBoolean("is_dark_theme", false))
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

        // Trigger silent activation of anonymous sync or offline local baseline profile automatically on app boot
        viewModelScope.launch {
            try {
                val hasSession = sharedPrefs.getBoolean("is_logged_in", false)
                if (!hasSession) {
                    val result = authService.signInAnonymouslyIfNeeded()
                    if (result is AuthResult.Success) {
                        saveSession(result.userEmail, result.displayName)
                    } else {
                        // Fallback to beautiful local guest profile if Firebase is offline or deactivated
                        saveSession("ashishdudhat1995@gmail.com", "Ashish Dudhat")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("AlarmViewModel", "Silent account setup exception: ${e.message}")
            }
        }
    }

    private val authService = AuthService.getInstance(getApplication())
    val isAuthSandboxMode: Boolean get() = authService.isSandboxMode

    fun forceSandboxMode(enable: Boolean) {
        sharedPrefs.edit().putBoolean("force_offline_sandbox", enable).apply()
        authService.refreshMode()
    }

    suspend fun sendFirebaseEmailVerification(): Boolean {
        return authService.sendFirebaseEmailVerification()
    }

    suspend fun checkFirebaseEmailVerified(): Boolean {
        return authService.checkFirebaseEmailVerified()
    }

    fun saveSession(email: String, name: String) {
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
        viewModelScope.launch {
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

    // Google Authentication handles
    fun signInWithGoogle(email: String, name: String) {
        viewModelScope.launch {
            saveSession(email, name)
        }
    }

    suspend fun manualSignUp(email: String, name: String, password: String): AuthResult {
        val result = authService.signUpWithEmail(email, name, password)
        if (result is AuthResult.Success) {
            saveSession(result.userEmail, name.ifBlank { result.displayName })
        }
        return result
    }

    suspend fun manualLogin(email: String, password: String): AuthResult {
        val result = authService.loginWithEmail(email, password)
        if (result is AuthResult.Success) {
            saveSession(result.userEmail, result.displayName)
        }
        return result
    }

    suspend fun linkGoogleCredential(idToken: String): AuthResult {
        val result = authService.signInWithGoogleCredential(idToken)
        if (result is AuthResult.Success) {
            saveSession(result.userEmail, result.displayName)
        }
        return result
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

    // Stopwatch logic
    private val _stopwatchTimeInMillis = MutableStateFlow(0L)
    val stopwatchTimeInMillis: StateFlow<Long> = _stopwatchTimeInMillis.asStateFlow()

    private val _isStopwatchRunning = MutableStateFlow(false)
    val isStopwatchRunning: StateFlow<Boolean> = _isStopwatchRunning.asStateFlow()

    private val _stopwatchLaps = MutableStateFlow<List<StopwatchLap>>(emptyList())
    val stopwatchLaps: StateFlow<List<StopwatchLap>> = _stopwatchLaps.asStateFlow()

    private var stopwatchJob: kotlinx.coroutines.Job? = null
    private var lastStartTime = 0L
    private var baseElapsedTime = 0L

    fun startStopwatch() {
        if (_isStopwatchRunning.value) return
        _isStopwatchRunning.value = true
        lastStartTime = SystemClock.elapsedRealtime()
        baseElapsedTime = _stopwatchTimeInMillis.value

        stopwatchJob = viewModelScope.launch {
            while (_isStopwatchRunning.value) {
                val now = SystemClock.elapsedRealtime()
                _stopwatchTimeInMillis.value = baseElapsedTime + (now - lastStartTime)
                kotlinx.coroutines.delay(10)
            }
        }
    }

    fun pauseStopwatch() {
        if (!_isStopwatchRunning.value) return
        _isStopwatchRunning.value = false
        stopwatchJob?.cancel()
        stopwatchJob = null
        val now = SystemClock.elapsedRealtime()
        _stopwatchTimeInMillis.value = baseElapsedTime + (now - lastStartTime)
    }

    fun resetStopwatch() {
        pauseStopwatch()
        _stopwatchTimeInMillis.value = 0L
        _stopwatchLaps.value = emptyList()
    }

    fun addLap() {
        val totalTime = _stopwatchTimeInMillis.value
        val lapsList = _stopwatchLaps.value
        val lastCumulative = lapsList.firstOrNull()?.cumulativeTime ?: 0L
        val lapDuration = totalTime - lastCumulative
        val newLap = StopwatchLap(
            lapNumber = lapsList.size + 1,
            lapTime = lapDuration,
            cumulativeTime = totalTime
        )
        _stopwatchLaps.value = listOf(newLap) + lapsList
    }
}
