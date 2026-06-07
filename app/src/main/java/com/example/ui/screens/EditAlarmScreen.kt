package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Alarm
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAlarmDialog(
    alarm: Alarm?, // If null, we are creating a new alarm
    onDismiss: () -> Unit,
    onSave: (Alarm) -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Alarm properties state holding
    var hour by remember { mutableStateOf(alarm?.hour ?: 7) }
    var minute by remember { mutableStateOf(alarm?.minute ?: 30) }
    var label by remember { mutableStateOf(alarm?.label ?: "Alarm") }
    var isOneTime by remember { mutableStateOf(alarm?.isOneTime ?: true) }
    var selectedDays by remember { mutableStateOf((alarm?.repeatDays ?: emptyList()).toSet()) }
    var ringtone by remember { mutableStateOf(alarm?.ringtone ?: "Default Synth") }
    var snoozeMinutes by remember { mutableStateOf(alarm?.snoozeMinutes ?: 5) }
    var note by remember { mutableStateOf(alarm?.note ?: "") }

    // Weekday constants
    val weekdaysList = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    // Dropdown expanded states
    var ringtoneExpanded by remember { mutableStateOf(false) }
    var snoozeExpanded by remember { mutableStateOf(false) }

    // Dropdown menus options
    val ringtonesList = listOf("Default Synth", "Forest Birds", "Digital Beep", "Gentle Harp")
    val snoozeOptions = listOf(5, 10, 15)

    // Format for time button displays
    val formattedTimeText = remember(hour, minute) {
        val amPm = if (hour >= 12) "PM" else "AM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        String.format("%02d:%02d %s", displayHour, minute, amPm)
    }

    // Native Material Time Picker Dialog Launch wrapper
    val timePickerDialog = remember {
        TimePickerDialog(
            context,
            { _, sHour, sMinute ->
                hour = sHour
                minute = sMinute
            },
            hour,
            minute,
            false // Am-Pm format preference
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (alarm == null) "Create New Alarm" else "Edit Alarm Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Time Select Display Button
                Column {
                    Text(
                        text = "Time Selection",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { timePickerDialog.show() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("time_select_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Time wheel icon",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formattedTimeText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 2. Alarm custom text details input
                Column {
                    Text(
                        text = "Label",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        placeholder = { Text("e.g. Work, Gym, Pills") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("label_text_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                // 2b. Alarm purpose or note field
                Column {
                    Text(
                        text = "Purpose / Note",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = { Text("e.g. Briefing about the project") },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_text_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                // 3. Repeat Toggle Layout
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Repeat Alarm",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Schedule for recurring weekdays",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Switch(
                            checked = !isOneTime,
                            onCheckedChange = { isOneTime = !it },
                            modifier = Modifier.testTag("repeat_toggle_switch")
                        )
                    }

                    // Weekdays selection grid shown if enabled
                    if (!isOneTime) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            weekdaysList.forEach { dayName ->
                                val active = selectedDays.contains(dayName)
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable {
                                            selectedDays = if (active) {
                                                selectedDays - dayName
                                            } else {
                                                selectedDays + dayName
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        modifier = Modifier.fillMaxSize(),
                                        color = if (active) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = dayName.take(1),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Ringtone list selector
                Column {
                    Text(
                        text = "Ringtone Sound",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedCard(
                            onClick = { ringtoneExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ringtone,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Drop icon"
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = ringtoneExpanded,
                            onDismissRequest = { ringtoneExpanded = false },
                            modifier = Modifier.fillMaxWidth(0.7f)
                        ) {
                            ringtonesList.forEach { sound ->
                                DropdownMenuItem(
                                    text = { Text(sound) },
                                    onClick = {
                                        ringtone = sound
                                        ringtoneExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // 5. Snooze Option segment selector
                Column {
                    Text(
                        text = "Snooze Length",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedCard(
                            onClick = { snoozeExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$snoozeMinutes minutes",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Drop icon"
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = snoozeExpanded,
                            onDismissRequest = { snoozeExpanded = false },
                            modifier = Modifier.fillMaxWidth(0.7f)
                        ) {
                            snoozeOptions.forEach { mins ->
                                DropdownMenuItem(
                                    text = { Text("$mins minutes") },
                                    onClick = {
                                        snoozeMinutes = mins
                                        snoozeExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalAlarm = Alarm(
                        id = alarm?.id ?: 0,
                        hour = hour,
                        minute = minute,
                        label = label.ifBlank { "Alarm" },
                        enabled = true,
                        isOneTime = isOneTime,
                        repeatDays = if (isOneTime) emptyList() else selectedDays.toList(),
                        ringtone = ringtone,
                        snoozeMinutes = snoozeMinutes,
                        createdAt = alarm?.createdAt ?: System.currentTimeMillis(),
                        note = note
                    )
                    onSave(finalAlarm)
                },
                modifier = Modifier.testTag("save_alarm_button")
            ) {
                Text("Save Alarm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("cancel_alarm_button")) {
                Text("Cancel")
            }
        }
    )
}
