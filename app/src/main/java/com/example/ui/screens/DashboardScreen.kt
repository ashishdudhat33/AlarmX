package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Alarm
import com.example.ui.viewmodel.AlarmViewModel
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

enum class Tab {
    Alarms,
    Notes
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: AlarmViewModel,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 1. Reactive flow gathers
    val alarms by viewModel.allAlarms.collectAsStateWithLifecycle()
    val notesState by viewModel.allNotes.collectAsStateWithLifecycle()
    val countdownText by viewModel.nextAlarmCountdown.collectAsStateWithLifecycle()
    val nextAlarm by viewModel.nextAlarm.collectAsStateWithLifecycle()
    
    val isSyncing by viewModel.isSyncingWithFirestore.collectAsStateWithLifecycle()
    val syncText by viewModel.firestoreSyncStatus.collectAsStateWithLifecycle()

    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val userInitials = remember(userName) {
        val trimmed = userName.trim()
        val parts = trimmed.split("\\s+".toRegex())
        if (parts.size >= 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) {
            "${parts[0].take(1)}${parts[1].take(1)}".uppercase()
        } else if (trimmed.isNotEmpty()) {
            trimmed.take(2).uppercase()
        } else {
            "JD"
        }
    }

    // Tab state selection
    var currentTab by remember { mutableStateOf(Tab.Alarms) }
    var searchText by remember { mutableStateOf("") }
    var editingNoteTarget by remember { mutableStateOf<com.example.data.database.NoteEntity?>(null) }
    var isNoteEditing by remember { mutableStateOf(false) }
    var viewingNoteTarget by remember { mutableStateOf<com.example.data.database.NoteEntity?>(null) }
    var isNoteViewing by remember { mutableStateOf(false) }

    // Sort alarms by hour and minute as requested
    val sortedAlarms = remember(alarms) {
        alarms.sortedWith(compareBy({ it.hour }, { it.minute }))
    }

    // Filter notes based on search text input
    val filteredNotes = remember(notesState, searchText) {
        if (searchText.isBlank()) {
            notesState
        } else {
            notesState.filter {
                it.title.contains(searchText, ignoreCase = true) ||
                it.content.contains(searchText, ignoreCase = true)
            }
        }
    }

    // Modal popup state
    var editAlarmTarget by remember { mutableStateOf<Alarm?>(null) }
    var isEditing by remember { mutableStateOf(false) }

    // Live ticking header clock
    var currentTime by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = Calendar.getInstance()
            kotlinx.coroutines.delay(1000)
        }
    }

    val hourFormatter = remember { SimpleDateFormat("h", Locale.getDefault()) }
    val minuteFormatter = remember { SimpleDateFormat("mm", Locale.getDefault()) }
    val secondsFormatter = remember { SimpleDateFormat("ss", Locale.getDefault()) }
    val amPmFormatter = remember { SimpleDateFormat("a", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("EEEE, MMMM dd", Locale.getDefault()) }

    // Dynamic timezone sync for device/country compatibility
    val defaultTimeZone = TimeZone.getDefault()
    hourFormatter.timeZone = defaultTimeZone
    minuteFormatter.timeZone = defaultTimeZone
    secondsFormatter.timeZone = defaultTimeZone
    amPmFormatter.timeZone = defaultTimeZone
    dateFormatter.timeZone = defaultTimeZone

    val scaffoldBg = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        )
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(scaffoldBg),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (currentTab == Tab.Alarms) "AlarmX" else "Annotations",
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            letterSpacing = (-0.5).sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (currentTab == Tab.Alarms) "Never Miss a Moment" else "Notes & Thoughts",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            letterSpacing = 0.3.sp
                        )
                    }
                },
                actions = {
                    Surface(
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onNavigateToSettings() }
                            .testTag("settings_button"),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = userInitials,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 14.sp
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                tonalElevation = 8.dp,
                modifier = Modifier.testTag("bottom_tab_navigation")
            ) {
                NavigationBarItem(
                    selected = currentTab == Tab.Alarms,
                    onClick = { currentTab = Tab.Alarms },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Alarms Tab"
                        )
                    },
                    label = { Text("Alarms", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("alarms_tab_button")
                )
                NavigationBarItem(
                    selected = currentTab == Tab.Notes,
                    onClick = { currentTab = Tab.Notes },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Notes Tab"
                        )
                    },
                    label = { Text("Notes", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("notes_tab_button")
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (currentTab == Tab.Alarms) {
                        editAlarmTarget = null
                        isEditing = true
                    } else {
                        editingNoteTarget = null
                        isNoteEditing = true
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .padding(16.dp)
                    .testTag("create_button_fab"),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Create fresh element"
                )
            }
        },
        containerColor = Color.Transparent
    ) { paddingValues ->
        // Main container scrolling
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Firestore status indicators
            item {
                AnimatedVisibility(visible = isSyncing) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = syncText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            if (currentTab == Tab.Alarms) {
                // Real-time Clock and Greeting Header
                item {
                    val hourOfDay = currentTime.get(Calendar.HOUR_OF_DAY)
                    val seconds = currentTime.get(Calendar.SECOND)
                    val greeting = when (hourOfDay) {
                        in 5..11 -> "Good morning"
                        in 12..17 -> "Good afternoon"
                        in 18..21 -> "Good evening"
                        else -> "Good night"
                    }
                    val greetingText = if (userName.isNotBlank()) "$greeting, $userName" else greeting
                    val elegantDate = dateFormatter.format(currentTime.time)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .testTag("greeting_clock_card"),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Friendly visual status badge or Greeting
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = greetingText.uppercase(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 1.5.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Elegant Ticking Clock UI
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                // Hours
                                Text(
                                    text = hourFormatter.format(currentTime.time),
                                    fontSize = 58.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    letterSpacing = (-1.5).sp
                                )

                                // Colon blinks gracefully with every second to indicate live ticking
                                val colonAlpha = if (seconds % 2 == 0) 1f else 0.25f
                                Text(
                                    text = ":",
                                    fontSize = 58.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = colonAlpha),
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )

                                // Minutes
                                Text(
                                    text = minuteFormatter.format(currentTime.time),
                                    fontSize = 58.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    letterSpacing = (-1.5).sp
                                )

                                // Spacer before seconds
                                Spacer(modifier = Modifier.width(6.dp))

                                // Seconds and AM/PM Column
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.Start,
                                    modifier = Modifier.padding(start = 2.dp)
                                ) {
                                    // Live Ticking Seconds Indicator with a blinking colon preceding the seconds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ":",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = colonAlpha),
                                            modifier = Modifier.padding(end = 1.dp)
                                        )
                                        Text(
                                            text = secondsFormatter.format(currentTime.time),
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 0.5.sp
                                        )
                                    }

                                    // AM/PM Marker
                                    Text(
                                        text = amPmFormatter.format(currentTime.time).uppercase(),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        letterSpacing = 1.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Custom Day and Date display
                            Text(
                                text = elegantDate,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }

                // A. Next Alarm Hero Card (Editorial Aesthetic layout)
                item {
                    val hasNextAlarm = nextAlarm != null
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .testTag("countdown_card"),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "NEXT ALARM",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 2.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                
                                if (hasNextAlarm) {
                                    val alarmTimeStr = nextAlarm!!.getFormattedTime()
                                    val timeParts = alarmTimeStr.split(" ")
                                    val timeDigits = timeParts.getOrNull(0) ?: alarmTimeStr
                                    val amPm = timeParts.getOrNull(1) ?: ""
                                    
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = timeDigits,
                                            fontSize = 44.sp,
                                            fontWeight = FontWeight.Light,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        if (amPm.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = amPm,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                                modifier = Modifier.padding(bottom = 6.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "--:--",
                                        fontSize = 44.sp,
                                        fontWeight = FontWeight.Light,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f)
                                    )
                                }
                            }
                            
                            Row(
                                modifier = Modifier.fillMaxWidth().testTag("next_alarm_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = countdownText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.weight(1f)
                                )
                                
                                Spacer(modifier = Modifier.width(8.dp))
                                
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (hasNextAlarm) MaterialTheme.colorScheme.primary 
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (hasNextAlarm) "ACTIVE" else "OFF",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasNextAlarm) MaterialTheme.colorScheme.onPrimary 
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // B. Active Alarm Cards list
                if (sortedAlarms.isEmpty()) {
                    item {
                        // Empty state visual layout
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 60.dp)
                                .testTag("empty_state_container"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(80.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Empty Moon Indicator",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No Alarms Hooked Up",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Enjoy quiet, peaceful nights! Create one with + below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp)
                            )
                        }
                    }
                } else {
                    items(sortedAlarms, key = { it.id }) { alarm ->
                        AlarmCardItem(
                            alarm = alarm,
                            onToggle = { viewModel.toggleAlarm(alarm) },
                            onEdit = {
                                editAlarmTarget = alarm
                                isEditing = true
                            },
                            onDelete = { viewModel.deleteAlarm(alarm) }
                        )
                    }
                }
            } else {
                // Notes Tab Rendering
                item {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        placeholder = { Text("Search notes") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Icon") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .testTag("note_search_input"),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                        )
                    )
                }

                if (filteredNotes.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 60.dp)
                                .testTag("empty_notes_container"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(80.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Empty notes symbol",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Empty Annotations Board",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Jot down reminders, alarm descriptions, or annotations. Tap + to begin.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp)
                            )
                        }
                    }
                } else {
                    items(filteredNotes, key = { it.id }) { note ->
                        NoteListItem(
                            note = note,
                            onClick = {
                                viewingNoteTarget = note
                                isNoteViewing = true
                            },
                            onDelete = { viewModel.deleteNote(note) }
                        )
                    }
                }
            }
        }

        // Overlay dialog container launcher
        if (isEditing) {
            EditAlarmDialog(
                alarm = editAlarmTarget,
                onDismiss = { isEditing = false },
                onSave = { updated ->
                    if (editAlarmTarget == null) {
                        viewModel.createAlarm(updated)
                    } else {
                        viewModel.updateAlarm(updated)
                    }
                    isEditing = false
                }
            )
        }

        // Overlay dialog container for notes
        if (isNoteEditing) {
            EditNoteDialog(
                note = editingNoteTarget,
                onDismiss = { isNoteEditing = false },
                onSave = { title, content, colorHex ->
                    if (editingNoteTarget == null) {
                        viewModel.createNote(title = title, content = content, colorHex = colorHex)
                    } else {
                        viewModel.updateNote(editingNoteTarget!!.copy(title = title, content = content, colorHex = colorHex))
                    }
                    isNoteEditing = false
                }
            )
        }

        // Overlay dialog container for viewing notes
        if (isNoteViewing && viewingNoteTarget != null) {
            ViewNoteDialog(
                note = viewingNoteTarget!!,
                onDismiss = { isNoteViewing = false },
                onEdit = {
                    isNoteViewing = false
                    editingNoteTarget = viewingNoteTarget
                    isNoteEditing = true
                },
                onDelete = {
                    viewModel.deleteNote(viewingNoteTarget!!)
                    isNoteViewing = false
                }
            )
        }
    }
}

@Composable
fun NoteListItem(
    note: com.example.data.database.NoteEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardColor = remember(note.colorHex) {
        try {
            Color(android.graphics.Color.parseColor(note.colorHex))
        } catch (e: Exception) {
            Color(0xFFFFF9C4) // fallback soft yellow
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("note_card_${note.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = note.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color(0xFF1C1B1F),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("delete_note_button_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete annotation",
                        tint = Color(0xFF1C1B1F).copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            Text(
                text = note.content,
                fontSize = 14.sp,
                color = Color(0xFF1C1B1F).copy(alpha = 0.82f),
                maxLines = 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth()
            )
            
            Spacer(modifier = Modifier.height(10.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = SimpleDateFormat("MMM dd, yyyy · HH:mm", Locale.getDefault()).format(Date(note.createdAt)),
                    fontSize = 11.sp,
                    color = Color(0xFF1C1B1F).copy(alpha = 0.55f),
                    fontWeight = FontWeight.SemiBold
                )
                
                val hasLink = remember(note.content) {
                    note.content.contains("http://", ignoreCase = true) ||
                    note.content.contains("https://", ignoreCase = true) ||
                    note.content.contains("www.", ignoreCase = true)
                }
                if (hasLink) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Has URL links indicator icon",
                            tint = Color(0xFF006699),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "URL Link",
                            fontSize = 11.sp,
                            color = Color(0xFF006699),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LinkifiedText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) {
    val uriHandler = LocalUriHandler.current
    val urlRegex = "(https?://[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/[^\\s]*)?|www\\.[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/[^\\s]*)?)".toRegex(RegexOption.IGNORE_CASE)
    
    val annotatedString = buildAnnotatedString {
        var lastIndex = 0
        val matches = urlRegex.findAll(text)
        for (match in matches) {
            if (match.range.first > lastIndex) {
                append(text.substring(lastIndex, match.range.first))
            }
            
            val url = match.value
            val fullUrl = if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                "https://$url"
            } else {
                url
            }
            
            pushStringAnnotation(tag = "URL", annotation = fullUrl)
            
            withStyle(
                style = SpanStyle(
                    color = Color(0xFF006699),
                    textDecoration = TextDecoration.Underline,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(url)
            }
            
            pop()
            lastIndex = match.range.last + 1
        }
        
        if (lastIndex < text.length) {
            append(text.substring(lastIndex))
        }
    }
    
    androidx.compose.foundation.text.ClickableText(
        text = annotatedString,
        style = style.copy(color = color),
        modifier = modifier,
        onClick = { offset ->
            annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { annotation ->
                    try {
                        uriHandler.openUri(annotation.item)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewNoteDialog(
    note: com.example.data.database.NoteEntity,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardColor = remember(note.colorHex) {
        try {
            Color(android.graphics.Color.parseColor(note.colorHex))
        } catch (e: Exception) {
            Color(0xFFFFF9C4)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = cardColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Elegant top-bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp).testTag("close_view_note")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Go back",
                            tint = Color(0xFF1C1B1F).copy(alpha = 0.8f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    
                    Text(
                        text = "View Annotation",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF1C1B1F)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(48.dp).testTag("note_view_quick_edit")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Note",
                                tint = Color(0xFF1C1B1F).copy(alpha = 0.8f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(48.dp).testTag("note_view_quick_delete")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Note",
                                tint = Color(0xFF1C1B1F).copy(alpha = 0.8f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Main Body (Generous Padding, High Readability)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    // Large Header Title
                    Text(
                        text = note.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        lineHeight = 36.sp,
                        color = Color(0xFF1C1B1F),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Beautifully designed stamp chip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.05f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = "Created date",
                            tint = Color(0xFF1C1B1F).copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = SimpleDateFormat("EEEE, MMMM dd, yyyy · hh:mm a", Locale.getDefault()).format(Date(note.createdAt)),
                            fontSize = 12.sp,
                            color = Color(0xFF1C1B1F).copy(alpha = 0.7f),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Elegant Subtle Divider Line
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF1C1B1F).copy(alpha = 0.08f))
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Scrollable content with improved readability
                    LinkifiedText(
                        text = note.content,
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = 18.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color(0xFF1C1B1F).copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_view_content")
                    )
                }


            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditNoteDialog(
    note: com.example.data.database.NoteEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, colorHex: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var title by remember { mutableStateOf(note?.title ?: "") }
    var content by remember { mutableStateOf(note?.content ?: "") }
    var selectedColor by remember { mutableStateOf(note?.colorHex ?: "#FFF9C4") }

    val colorOptions = listOf(
        Pair("Yellow", "#FFF9C4"),
        Pair("Peach", "#FFCDD2"),
        Pair("Green", "#C8E6C9"),
        Pair("Blue", "#B3E5FC"),
        Pair("Purple", "#E1BEE7")
    )

    val pageColor = remember(selectedColor) {
        try {
            Color(android.graphics.Color.parseColor(selectedColor))
        } catch (e: Exception) {
            Color(0xFFFFF9C4)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = pageColor
        ) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Editor Workspace
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    // Top Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(48.dp).testTag("note_cancel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel and close editor",
                                    tint = Color(0xFF1C1B1F).copy(alpha = 0.8f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = if (note == null) "New Note" else "Edit Note",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = Color(0xFF1C1B1F)
                            )
                        }

                        // Top Right Save Action Button
                        Button(
                            onClick = {
                                if (title.isNotBlank()) {
                                    onSave(title, content, selectedColor)
                                }
                            },
                            enabled = title.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1C1B1F),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF1C1B1F).copy(alpha = 0.3f),
                                disabledContentColor = Color.White.copy(alpha = 0.6f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("note_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save Annotation",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Scrollable Writer Canvas
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .imePadding()
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .padding(bottom = 120.dp), // Leaves precise non-overlapping space for Swatch Panel when keyboard is hidden
                        verticalArrangement = Arrangement.Top
                    ) {
                        // Minimalistic Borderless Title
                        TextField(
                            value = title,
                            onValueChange = { title = it },
                            placeholder = { 
                                Text(
                                    "Title of your note...", 
                                    fontSize = 26.sp, 
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1C1B1F).copy(alpha = 0.4f)
                                ) 
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1C1B1F)
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                errorContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_edit_title"),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Separator Line
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color(0xFF1C1B1F).copy(alpha = 0.1f))
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Minimalistic Writer pad for Content Details
                        TextField(
                            value = content,
                            onValueChange = { content = it },
                            placeholder = { 
                                Text(
                                    "Start typing your note details here...", 
                                    fontSize = 18.sp,
                                    color = Color(0xFF1C1B1F).copy(alpha = 0.35f)
                                ) 
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 18.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF1C1B1F).copy(alpha = 0.85f)
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                errorContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("note_edit_content")
                        )
                    }
                }

                // 2. Bottom Swatch Panel (drawn absolutely at bottom, safe and proper padding)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding() // Ensures proper spacing above bottom navigation pill!
                        .padding(bottom = 28.dp) // Slide the color panel up so it is fully visible and not cut off
                        .background(Color.White.copy(alpha = 0.45f), shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)) // Soft rounded container for beautiful floating aesthetics
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    Text(
                        text = "STICKY COLOR BACKGROUND",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1C1B1F).copy(alpha = 0.5f),
                        letterSpacing = 1.2.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        colorOptions.forEach { (_, hex) ->
                            val optionColor = Color(android.graphics.Color.parseColor(hex))
                            val isSelected = selectedColor == hex
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(optionColor)
                                    .clickable { selectedColor = hex }
                                    .padding(2.dp)
                                    .testTag("color_preset_$hex")
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected Preset Icon",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlarmCardItem(
    alarm: Alarm,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayColor = if (alarm.enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    }

    val timeParts = remember(alarm) {
        val formatted = alarm.getFormattedTime()
        val parts = formatted.split(" ")
        if (parts.size >= 2) {
            Pair(parts[0], parts[1])
        } else {
            Pair(formatted, "")
        }
    }
    val timeDigits = timeParts.first
    val amPmString = timeParts.second

    val daysOfWeek = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .testTag("alarm_card_${alarm.id}"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (alarm.enabled) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // Hour Min Digital (Editorial split baseline style)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeDigits,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Light,
                        color = displayColor
                    )
                    if (amPmString.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = amPmString,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            color = displayColor.copy(alpha = 0.6f),
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(4.dp))

                // Heading / Title label
                Text(
                    text = alarm.label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        color = if (alarm.enabled) MaterialTheme.colorScheme.primary else displayColor
                    )
                )

                if (alarm.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = alarm.note,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Normal,
                            color = displayColor.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.testTag("alarm_note_${alarm.id}")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Days & Settings display block
                if (alarm.isOneTime || alarm.repeatDays.isEmpty()) {
                    Text(
                        text = "One-time",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = displayColor.copy(alpha = 0.5f)
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        daysOfWeek.forEachIndexed { index, dayName ->
                            val isActive = alarm.repeatDays.contains(dayName)
                            Text(
                                text = dayLetters[index],
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive && alarm.enabled) {
                                    MaterialTheme.colorScheme.primary
                                } else if (isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            // Slider / Control panel
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.testTag("alarm_switch_${alarm.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF381E72),
                        checkedTrackColor = Color(0xFFD0BCFF),
                        uncheckedThumbColor = Color(0xFFE6E1E5),
                        uncheckedTrackColor = Color(0xFF49454F),
                        uncheckedBorderColor = Color.Transparent
                    )
                )
                
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_alarm_button_${alarm.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove alarm directly",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
