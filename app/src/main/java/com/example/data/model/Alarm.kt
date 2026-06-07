package com.example.data.model

import java.io.Serializable

data class Alarm(
    val id: Int = 0,
    val hour: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean,
    val repeatDays: List<String> = emptyList(), // e.g., ["Mon", "Wed", "Fri"]
    val ringtone: String = "Default Synth",
    val snoozeMinutes: Int = 5,
    val isOneTime: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val note: String = ""
) : Serializable {
    fun getFormattedTime(): String {
        val amPm = if (hour >= 12) "PM" else "AM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format("%02d:%02d %s", displayHour, minute, amPm)
    }

    fun getRepeatDaysSummary(): String {
        if (isOneTime) return "One-time"
        if (repeatDays.size == 7) return "Every day"
        if (repeatDays.isEmpty()) return "One-time"
        
        // Check for weekdays / weekends
        val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri")
        val weekends = listOf("Sat", "Sun")
        if (repeatDays.containsAll(weekdays) && repeatDays.size == 5) return "Weekdays"
        if (repeatDays.containsAll(weekends) && repeatDays.size == 2) return "Weekends"
        
        return repeatDays.joinToString(", ")
    }
}

data class AlarmHistory(
    val id: Int = 0,
    val alarmId: Int,
    val alarmLabel: String,
    val alarmTime: String,
    val triggerTime: Long = System.currentTimeMillis(),
    val actionTaken: String // "Triggered", "Snoozed", "Dismissed"
)
