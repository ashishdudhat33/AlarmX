package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Alarm
import com.example.ui.viewmodel.AlarmViewModel
import com.example.ui.viewmodel.StopwatchLap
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring

enum class Tab {
    Alarms,
    WorldClock,
    Stopwatch,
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
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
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

    // Tab state selection via swipe pager
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { Tab.values().size })
    val currentTab = remember(pagerState.currentPage) { Tab.values()[pagerState.currentPage] }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var isAddCityOpen by remember { mutableStateOf(false) }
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
                            text = when (currentTab) {
                                Tab.Alarms -> "AlarmX"
                                Tab.WorldClock -> "World Clock"
                                Tab.Stopwatch -> "Stopwatch"
                                Tab.Notes -> "Annotations"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            letterSpacing = (-0.5).sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when (currentTab) {
                                Tab.Alarms -> "Never Miss a Moment"
                                Tab.WorldClock -> "Global Times & Differences"
                                Tab.Stopwatch -> "Precision Timekeeping"
                                Tab.Notes -> "Notes & Thoughts"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            letterSpacing = 0.3.sp
                        )
                    }
                },
                actions = {
                    val context = LocalContext.current
                    Box(modifier = Modifier.padding(end = 8.dp)) {
                        IconButton(
                            onClick = { showSettingsMenu = true },
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings Menu Options",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        DropdownMenu(
                            expanded = showSettingsMenu,
                            onDismissRequest = { showSettingsMenu = false },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surface)
                                .testTag("settings_dropdown_menu")
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                text = {
                                    Column {
                                        Text("App Settings", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Themes, presets & mode", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                    }
                                },
                                onClick = {
                                    showSettingsMenu = false
                                    onNavigateToSettings()
                                },
                                modifier = Modifier.testTag("app_settings_option")
                            )

                            if (currentTab == Tab.Alarms) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    text = {
                                        Column {
                                            Text("Device Sound Settings", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("Ringtones, volumes & alarms", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                        }
                                    },
                                    onClick = {
                                        showSettingsMenu = false
                                        try {
                                            val intent = android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS).apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            try {
                                                val intent = android.content.Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                                Toast.makeText(context, "Opening main settings as fallback", Toast.LENGTH_SHORT).show()
                                            } catch (ex: Exception) {
                                                Toast.makeText(context, "Unable to launch system settings", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("device_settings_option")
                                )
                            }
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
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(Tab.Alarms.ordinal)
                        }
                    },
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
                    selected = currentTab == Tab.WorldClock,
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(Tab.WorldClock.ordinal)
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = "World Clock Tab"
                        )
                    },
                    label = { Text("World Clock", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("world_clock_tab_button")
                )
                NavigationBarItem(
                    selected = currentTab == Tab.Stopwatch,
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(Tab.Stopwatch.ordinal)
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Stopwatch Tab"
                        )
                    },
                    label = { Text("Stopwatch", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("stopwatch_tab_button")
                )
                NavigationBarItem(
                    selected = currentTab == Tab.Notes,
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(Tab.Notes.ordinal)
                        }
                    },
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
            if (currentTab != Tab.Stopwatch) {
                FloatingActionButton(
                    onClick = {
                        if (currentTab == Tab.Alarms) {
                            editAlarmTarget = null
                            isEditing = true
                        } else if (currentTab == Tab.WorldClock) {
                            isAddCityOpen = true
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
            }
        },
        containerColor = Color.Transparent
    ) { paddingValues ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) { page ->
            when (Tab.values()[page]) {
                Tab.Alarms -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // A1. Sync state notification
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

                        // A2. Real-time Clock and Greeting Header
                        item {
                            val hourOfDay = currentTime.get(Calendar.HOUR_OF_DAY)
                            val seconds = currentTime.get(Calendar.SECOND)
                            val greeting = when (hourOfDay) {
                                in 5..11 -> "Good morning"
                                in 12..17 -> "Good afternoon"
                                in 18..21 -> "Good evening"
                                else -> "Good night"
                            }
                            val greetingIcon = when (hourOfDay) {
                                in 5..11 -> Icons.Default.WbSunny
                                in 12..17 -> Icons.Default.WbSunny
                                in 18..21 -> Icons.Default.WbTwilight
                                else -> Icons.Default.NightsStay
                            }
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
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = greetingIcon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = greeting.uppercase(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 1.5.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = hourFormatter.format(currentTime.time),
                                            fontSize = 58.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            letterSpacing = (-1.5).sp
                                        )

                                        val colonAlpha = if (seconds % 2 == 0) 1f else 0.25f
                                        Text(
                                            text = ":",
                                            fontSize = 58.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = colonAlpha),
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )

                                        Text(
                                            text = minuteFormatter.format(currentTime.time),
                                            fontSize = 58.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            letterSpacing = (-1.5).sp
                                        )

                                        Spacer(modifier = Modifier.width(6.dp))

                                        Column(
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.Start,
                                            modifier = Modifier.padding(start = 2.dp)
                                        ) {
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

                        // A3. Next Alarm Hero Card (Editorial Aesthetic layout)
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

                        // A4. Active Alarm Cards list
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
                                    isDarkTheme = isDarkTheme,
                                    onToggle = { viewModel.toggleAlarm(alarm) },
                                    onEdit = {
                                        editAlarmTarget = alarm
                                        isEditing = true
                                    },
                                    onDelete = { viewModel.deleteAlarm(alarm) }
                                )
                            }
                        }
                    }
                }
                Tab.WorldClock -> {
                    WorldClockTab(
                        viewModel = viewModel,
                        currentTime = currentTime,
                        isDarkTheme = isDarkTheme,
                        onAddCityClick = { isAddCityOpen = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Tab.Stopwatch -> {
                    StopwatchTab(
                        viewModel = viewModel,
                        isDarkTheme = isDarkTheme,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Tab.Notes -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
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
            }
        }
    }

        // Overlay dialog container launcher
        if (isAddCityOpen) {
            AddCityDialog(
                viewModel = viewModel,
                onDismiss = { isAddCityOpen = false }
            )
        }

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
                val isKeyboardVisible = WindowInsets.isImeVisible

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

                    // Unified Scrollable Writer Canvas
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .imePadding()
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .padding(bottom = if (isKeyboardVisible) 16.dp else 150.dp), // Dynamic padding based on keyboard state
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
                                .heightIn(min = 320.dp) // Large minimum height ensures scrollability even with small text
                                .testTag("note_edit_content")
                        )
                    }
                }

                // 2. Bottom Swatch Panel (drawn absolutely at bottom, safe and proper padding)
                if (!isKeyboardVisible) {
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
}

@Composable
fun AlarmCardItem(
    alarm: Alarm,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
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

    // High contrast monochrome styling (Black/White) to bypass dynamic colorful themes for readability
    val timeDigitsColor = if (alarm.enabled) {
        if (isDarkTheme) Color.White else Color(0xFF121212)
    } else {
        (if (isDarkTheme) Color.White else Color(0xFF121212)).copy(alpha = 0.45f)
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
                        fontWeight = FontWeight.Bold,
                        color = timeDigitsColor
                    )
                    if (amPmString.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = amPmString,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = timeDigitsColor.copy(alpha = 0.6f),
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

// ==========================================
// WORLD CLOCK COMPONENT IMPLEMENTATIONS
// ==========================================

data class CityClock(
    val name: String,
    val country: String,
    val timeZoneId: String,
    val flag: String = ""
)

val supportedCities = listOf(
    CityClock("Amsterdam", "Netherlands", "Europe/Amsterdam", "🇳🇱"),
    CityClock("Athens", "Greece", "Europe/Athens", "🇬🇷"),
    CityClock("Auckland", "New Zealand", "Pacific/Auckland", "🇳🇿"),
    CityClock("Bangkok", "Thailand", "Asia/Bangkok", "🇹🇭"),
    CityClock("Beijing", "China", "Asia/Shanghai", "🇨🇳"),
    CityClock("Berlin", "Germany", "Europe/Berlin", "🇩🇪"),
    CityClock("Cairo", "Egypt", "Africa/Cairo", "🇪🇬"),
    CityClock("Cape Town", "South Africa", "Africa/Johannesburg", "🇿🇦"),
    CityClock("Chicago", "United States", "America/Chicago", "🇺🇸"),
    CityClock("Dubai", "United Arab Emirates", "Asia/Dubai", "🇦🇪"),
    CityClock("Hong Kong", "China", "Asia/Hong_Kong", "🇭🇰"),
    CityClock("Istanbul", "Turkey", "Europe/Istanbul", "🇹🇷"),
    CityClock("Jakarta", "Indonesia", "Asia/Jakarta", "🇮🇩"),
    CityClock("Jerusalem", "Israel", "Asia/Jerusalem", "🇮🇱"),
    CityClock("Karachi", "Pakistan", "Asia/Karachi", "🇵🇰"),
    CityClock("Lagos", "Nigeria", "Africa/Lagos", "🇳🇬"),
    CityClock("London", "United Kingdom", "Europe/London", "🇬🇧"),
    CityClock("Los Angeles", "United States", "America/Los_Angeles", "🇺🇸"),
    CityClock("Madrid", "Spain", "Europe/Madrid", "🇪🇸"),
    CityClock("Manila", "Philippines", "Asia/Manila", "🇵🇭"),
    CityClock("Mexico City", "Mexico", "America/Mexico_City", "🇲🇽"),
    CityClock("Moscow", "Russia", "Europe/Moscow", "🇷🇺"),
    CityClock("Mumbai", "India", "Asia/Kolkata", "🇮🇳"),
    CityClock("Nairobi", "Kenya", "Africa/Nairobi", "🇰🇪"),
    CityClock("New Delhi", "India", "Asia/Kolkata", "🇮🇳"),
    CityClock("New York", "United States", "America/New_York", "🇺🇸"),
    CityClock("Paris", "France", "Europe/Paris", "🇫🇷"),
    CityClock("Reykjavik", "Iceland", "Atlantic/Reykjavik", "🇮🇸"),
    CityClock("Rio de Janeiro", "Brazil", "America/Sao_Paulo", "🇧🇷"),
    CityClock("Rome", "Italy", "Europe/Rome", "🇮🇹"),
    CityClock("San Francisco", "United States", "America/Los_Angeles", "🇺🇸"),
    CityClock("São Paulo", "Brazil", "America/Sao_Paulo", "🇧🇷"),
    CityClock("Seoul", "South Korea", "Asia/Seoul", "🇰🇷"),
    CityClock("Shanghai", "China", "Asia/Shanghai", "🇨🇳"),
    CityClock("Singapore", "Singapore", "Asia/Singapore", "🇸🇬"),
    CityClock("Sydney", "Australia", "Australia/Sydney", "🇦🇺"),
    CityClock("Tokyo", "Japan", "Asia/Tokyo", "🇯🇵"),
    CityClock("Toronto", "Canada", "America/Toronto", "🇨🇦"),
    CityClock("Vancouver", "Canada", "America/Vancouver", "🇨🇦"),
    CityClock("Vienna", "Austria", "Europe/Vienna", "🇦🇹"),
    CityClock("Zurich", "Switzerland", "Europe/Zurich", "🇨🇭")
).sortedBy { it.name }

@Composable
fun AnalogClock(
    calendar: Calendar,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    modifier: Modifier = Modifier
) {
    val outlineColor = MaterialTheme.colorScheme.primary
    val handColor = if (isDarkTheme) Color.White else Color(0xFF121212)
    val secondHandColor = MaterialTheme.colorScheme.primary

    val paint = remember(isDarkTheme, handColor) {
        android.graphics.Paint().apply {
            color = handColor.toArgb()
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
    }

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val radius = kotlin.math.min(width, height) / 2f
        val center = androidx.compose.ui.geometry.Offset(width / 2f, height / 2f)

        // Draw Clock Face Background Circle
        drawCircle(
            color = outlineColor.copy(alpha = 0.05f),
            radius = radius,
            center = center
        )

        // Draw Border
        drawCircle(
            color = outlineColor.copy(alpha = 0.25f),
            radius = radius - 4f,
            center = center,
            style = Stroke(width = 4f)
        )

        // Draw 12 Hour Ticks (Inner, shorter ones)
        for (i in 0 until 12) {
            val angle = i * 30.0
            val angleRad = Math.toRadians(angle)
            val isMain = i % 3 == 0
            val tickLength = if (isMain) radius * 0.10f else radius * 0.05f
            val tickWidth = if (isMain) 4f else 2f

            val startX = center.x + (radius - 12f) * kotlin.math.sin(angleRad).toFloat()
            val startY = center.y - (radius - 12f) * kotlin.math.cos(angleRad).toFloat()
            val endX = center.x + (radius - 12f - tickLength) * kotlin.math.sin(angleRad).toFloat()
            val endY = center.y - (radius - 12f - tickLength) * kotlin.math.cos(angleRad).toFloat()

            drawLine(
                color = handColor.copy(alpha = if (isMain) 0.6f else 0.3f),
                start = androidx.compose.ui.geometry.Offset(startX, startY),
                end = androidx.compose.ui.geometry.Offset(endX, endY),
                strokeWidth = tickWidth
            )
        }

        // Draw numbers beautiful design
        paint.textSize = radius * 0.17f
        for (hour in 1..12) {
            val angle = hour * 30.0
            val angleRad = Math.toRadians(angle)
            val textDistance = radius * 0.72f // Beautiful position inside dial
            val x = center.x + textDistance * kotlin.math.sin(angleRad).toFloat()
            val y = center.y - textDistance * kotlin.math.cos(angleRad).toFloat() + (paint.textSize / 3.4f)

            drawContext.canvas.nativeCanvas.drawText(
                hour.toString(),
                x,
                y,
                paint
            )
        }

        val hours = calendar.get(Calendar.HOUR)
        val minutes = calendar.get(Calendar.MINUTE)
        val seconds = calendar.get(Calendar.SECOND)

        val hourHandLength = radius * 0.45f
        val minuteHandLength = radius * 0.68f
        val secondHandLength = radius * 0.80f

        val secondAngle = seconds * 6.0
        val minuteAngle = (minutes + seconds / 60.0) * 6.0
        val hourAngle = (hours + minutes / 60.0) * 30.0

        // Hour Hand
        val hourRad = Math.toRadians(hourAngle)
        val hourEndX = center.x + hourHandLength * kotlin.math.sin(hourRad).toFloat()
        val hourEndY = center.y - hourHandLength * kotlin.math.cos(hourRad).toFloat()
        drawLine(
            color = handColor,
            start = center,
            end = androidx.compose.ui.geometry.Offset(hourEndX, hourEndY),
            strokeWidth = 8f,
            cap = StrokeCap.Round
        )

        // Minute Hand
        val minuteRad = Math.toRadians(minuteAngle)
        val minuteEndX = center.x + minuteHandLength * kotlin.math.sin(minuteRad).toFloat()
        val minuteEndY = center.y - minuteHandLength * kotlin.math.cos(minuteRad).toFloat()
        drawLine(
            color = handColor,
            start = center,
            end = androidx.compose.ui.geometry.Offset(minuteEndX, minuteEndY),
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )

        // Second Hand
        val secondRad = Math.toRadians(secondAngle)
        val secondEndX = center.x + secondHandLength * kotlin.math.sin(secondRad).toFloat()
        val secondEndY = center.y - secondHandLength * kotlin.math.cos(secondRad).toFloat()
        drawLine(
            color = secondHandColor,
            start = center,
            end = androidx.compose.ui.geometry.Offset(secondEndX, secondEndY),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )

        // Pin Hub Center
        drawCircle(
            color = outlineColor,
            radius = 6f,
            center = center
        )
    }
}

@Composable
fun WorldClockTab(
    viewModel: AlarmViewModel,
    currentTime: Calendar,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    onAddCityClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val addedTimeZones by viewModel.addedCities.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()

    val localTz = TimeZone.getDefault()
    val tzDisplayName = remember(localTz) {
        localTz.getDisplayName(localTz.inDaylightTime(Date()), TimeZone.LONG, Locale.getDefault())
    }
    val tzShortName = remember(localTz) {
        localTz.getDisplayName(localTz.inDaylightTime(Date()), TimeZone.SHORT, Locale.getDefault())
    }

    val timeFormatDigital = remember { SimpleDateFormat("hh:mm", Locale.getDefault()) }
    val amPmFormat = remember { SimpleDateFormat("a", Locale.getDefault()) }
    val secondsFormat = remember { SimpleDateFormat(":ss", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEEE, MMMM dd", Locale.getDefault()) }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val scrollStateDp = with(density) { scrollState.value.toDp() }
    
    // Smooth custom interpolation parameters for collapsing local clock header (transition done over 140.dp range)
    val transitionLimitDp = 140.dp
    val scrollProgress = (scrollStateDp / transitionLimitDp).coerceIn(0f, 1f)
    
    val headerHeight = 280.dp - (190.dp * scrollProgress) // smoothly collapses from 280.dp down to 90.dp

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Scrollable List Content (drawn underneath the fixed header)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Anchor Spacer representing full header height at expanded position
            Spacer(modifier = Modifier.height(280.dp))

            Spacer(modifier = Modifier.height(16.dp))

            // Header title for Added cities
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "WORLDWATCH LIST",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "${addedTimeZones.size} cities",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Added cities rows
            if (addedTimeZones.isEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Your list is empty",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap the plus button below to add global timezone watches.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                addedTimeZones.forEach { cityId ->
                    val cityInfo = remember(cityId) { 
                        supportedCities.firstOrNull { it.name == cityId || it.timeZoneId == cityId } 
                    }
                    if (cityInfo != null) {
                        WorldCityCard(
                            city = cityInfo,
                            currentTime = currentTime,
                            isDarkTheme = isDarkTheme,
                            onRemove = { viewModel.removeCity(cityId) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(100.dp))
        }

        // 2. Collapsible Header (drawn on top of the scrolling list to eliminate overlap visual glitch)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight),
            color = MaterialTheme.colorScheme.background,
            shadowElevation = if (scrollProgress > 0f) 4.dp else 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Expanded Content (Analog Clock, timezone long-name, date)
                if (scrollProgress < 0.99f) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = 1f - scrollProgress
                                scaleX = 1f - (scrollProgress * 0.15f)
                                scaleY = 1f - (scrollProgress * 0.15f)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .size(140.dp)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AnalogClock(
                                calendar = currentTime,
                                isDarkTheme = isDarkTheme,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "$tzDisplayName ($tzShortName)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dateFormat.format(currentTime.time),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Collapsed Content (Sleek horizontal Digital clock & short standard abbreviation)
                if (scrollProgress > 0.01f) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .align(Alignment.BottomCenter)
                            .graphicsLayer {
                                alpha = scrollProgress
                            }
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = tzShortName,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Local Time",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = timeFormatDigital.format(currentTime.time),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = secondsFormat.format(currentTime.time),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = amPmFormat.format(currentTime.time).uppercase(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                // Dynamic, smooth bottom divider fading to separate content
                if (scrollProgress > 0f) {
                    HorizontalDivider(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = scrollProgress * 0.4f),
                        thickness = 1.dp
                    )
                }
            }
        }
    }
}

@Composable
fun WorldCityCard(
    city: CityClock,
    currentTime: Calendar,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cityCalendar = remember(currentTime, city.timeZoneId) {
        val cal = Calendar.getInstance(TimeZone.getTimeZone(city.timeZoneId))
        cal.timeInMillis = currentTime.timeInMillis
        cal
    }

    val timeFormat = remember { SimpleDateFormat("hh:mm", Locale.getDefault()) }
    timeFormat.timeZone = TimeZone.getTimeZone(city.timeZoneId)

    val amPmFormat = remember { SimpleDateFormat("a", Locale.getDefault()) }
    amPmFormat.timeZone = TimeZone.getTimeZone(city.timeZoneId)

    val dateFormat = remember { SimpleDateFormat("EEE, d MMM", Locale.getDefault()) }
    dateFormat.timeZone = TimeZone.getTimeZone(city.timeZoneId)

    val diffString = remember(currentTime, city.timeZoneId) {
        val localTz = TimeZone.getDefault()
        val targetTz = TimeZone.getTimeZone(city.timeZoneId)
        val now = currentTime.timeInMillis
        val diffMs = targetTz.getOffset(now) - localTz.getOffset(now)
        val diffHours = diffMs / 3600000.0

        if (diffHours == 0.0) {
            null
        } else {
            val sign = if (diffHours > 0) "+" else ""
            val formattedHours = if (diffHours % 1.0 == 0.0) {
                diffHours.toInt().toString()
            } else {
                String.format(Locale.US, "%.1f", diffHours)
            }
            "${sign}${formattedHours}h"
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("world_city_card_${city.name}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left content: Flag + Details
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = city.flag.ifEmpty { "🌐" },
                            fontSize = 22.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = city.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (diffString != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = diffString,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Text(
                        text = "${city.country} • ${dateFormat.format(cityCalendar.time)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right content: Time (aligned perfectly to the end)
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(start = 12.dp)
            ) {
                val timeDigitsColor = if (isDarkTheme) Color.White else Color(0xFF121212)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeFormat.format(cityCalendar.time),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        color = timeDigitsColor
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = amPmFormat.format(cityCalendar.time).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = timeDigitsColor.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCityDialog(
    viewModel: AlarmViewModel,
    onDismiss: () -> Unit
) {
    val addedTimeZones by viewModel.addedCities.collectAsStateWithLifecycle()
    var searchFilter by remember { mutableStateOf("") }

    val filteredCities = remember(searchFilter) {
        if (searchFilter.isBlank()) {
            supportedCities
        } else {
            supportedCities.filter {
                it.name.contains(searchFilter, ignoreCase = true) ||
                it.country.contains(searchFilter, ignoreCase = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(8.dp)
                .testTag("add_city_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Add World Watch",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss Add Watch Dialog",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    placeholder = { Text("Filter by city or country") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Icon") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_search_input"),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredCities.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No matching cities or countries",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                        }
                    } else {
                        items(filteredCities) { city ->
                            val isAdded = addedTimeZones.contains(city.name) || addedTimeZones.contains(city.timeZoneId)
                            CitySelectionRow(
                                city = city,
                                isAlreadyAdded = isAdded,
                                onSelect = {
                                    if (isAdded) {
                                        val keyToRemove = if (addedTimeZones.contains(city.name)) city.name else city.timeZoneId
                                        viewModel.removeCity(keyToRemove)
                                    } else {
                                        viewModel.addCity(city.name)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CitySelectionRow(
    city: CityClock,
    isAlreadyAdded: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("select_city_${city.name}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isAlreadyAdded) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
            }
        ),
        border = if (isAlreadyAdded) {
            androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            )
        } else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = city.flag.ifEmpty { "🌐" },
                    fontSize = 20.sp,
                    modifier = Modifier.padding(end = 12.dp)
                )
                Column {
                    Text(
                        text = city.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = city.country,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }

            Icon(
                imageVector = if (isAlreadyAdded) Icons.Default.CheckCircle else Icons.Default.AddCircleOutline,
                contentDescription = if (isAlreadyAdded) "Selected" else "Click to add",
                tint = if (isAlreadyAdded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// -------------------------------------------------------------
// COHESIVE REAL-TIME STOPWATCH TAB DESIGN WITH LAP HIGHLIGHTS
// -------------------------------------------------------------
@Composable
fun StopwatchTab(
    viewModel: AlarmViewModel,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    modifier: Modifier = Modifier
) {
    val stopwatchTime by viewModel.stopwatchTimeInMillis.collectAsStateWithLifecycle()
    val isRunning by viewModel.isStopwatchRunning.collectAsStateWithLifecycle()
    val laps by viewModel.stopwatchLaps.collectAsStateWithLifecycle()

    // Centiseconds resolution calculations
    val totalMs = stopwatchTime
    val hours = (totalMs / 3600000)
    val minutes = (totalMs % 3600000) / 60000
    val seconds = (totalMs % 60000) / 1000
    val centiseconds = (totalMs % 1000) / 10

    val timeText = if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
    val centisText = String.format(Locale.getDefault(), ".%02d", centiseconds)

    val numberPaint = remember(isDarkTheme) {
        android.graphics.Paint().apply {
            color = if (isDarkTheme) {
                Color.White.copy(alpha = 0.45f).toArgb()
            } else {
                Color.Black.copy(alpha = 0.35f).toArgb()
            }
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            isAntiAlias = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Large Premium Sweep Dial Container with Mechanical Notches
        Box(
            modifier = Modifier
                .size(280.dp)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            // LAYER 1: Analog Clock Dial Face (Background circle, notches, ticks)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val strokeWidthVal = 6f
                val dialRadius = radius - strokeWidthVal

                // Render aesthetic background Track
                drawCircle(
                    color = if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                    radius = dialRadius,
                    style = Stroke(width = strokeWidthVal)
                )

                // Draw aesthetic fine-grained tick marks representing mechanical clock notches
                val numTicks = 60
                val tickColor = if (isDarkTheme) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.12f)
                val accentTickColor = if (isRunning) Color(0xFF00E676).copy(alpha = 0.5f) else Color(0xFFFFB300).copy(alpha = 0.5f)
                
                for (i in 0 until numTicks) {
                    val angleInDegrees = i * 6f - 90f // Convert index to degrees, offset by -90 for vertical alignment
                    val angleInRadians = Math.toRadians(angleInDegrees.toDouble())
                    val isMajor = i % 5 == 0
                    
                    val tickLength = if (isMajor) 12f else 6f
                    val tickWidth = if (isMajor) 3f else 1.5f
                    val currentTickColor = if (isMajor) accentTickColor else tickColor
                    
                    val startX = center.x + (dialRadius - strokeWidthVal - 2f) * Math.cos(angleInRadians).toFloat()
                    val startY = center.y + (dialRadius - strokeWidthVal - 2f) * Math.sin(angleInRadians).toFloat()
                    
                    val endX = center.x + (dialRadius - strokeWidthVal - 2f - tickLength) * Math.cos(angleInRadians).toFloat()
                    val endY = center.y + (dialRadius - strokeWidthVal - 2f - tickLength) * Math.sin(angleInRadians).toFloat()
                    
                    drawLine(
                        color = currentTickColor,
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = tickWidth
                    )
                }

                // Draw active visual indicator arc (soft transparent background arc)
                val startAngle = -90f
                val sweepAngle = ((totalMs % 60000) / 60000f) * 360f

                drawArc(
                    color = if (isRunning) {
                        Color(0xFF00E676).copy(alpha = 0.2f)
                    } else {
                        Color(0xFFFFB300).copy(alpha = 0.2f)
                    },
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    style = Stroke(width = strokeWidthVal + 2f, cap = StrokeCap.Round)
                )

                // Add numbers to stopwatch dial
                numberPaint.textSize = radius * 0.11f
                for (sec in 5..60 step 5) {
                    val secIndex = if (sec == 60) 0 else sec
                    val angleInDegrees = secIndex * 6f - 90f
                    val angleInRadians = Math.toRadians(angleInDegrees.toDouble())
                    val textDistance = dialRadius * 0.81f
                    
                    val x = center.x + textDistance * Math.cos(angleInRadians).toFloat()
                    val y = center.y + textDistance * Math.sin(angleInRadians).toFloat() + (numberPaint.textSize / 3.4f)
                    
                    drawContext.canvas.nativeCanvas.drawText(
                        sec.toString(),
                        x,
                        y,
                        numberPaint
                    )
                }
            }

            // LAYER 2: Real-Time formatted digits at center (BEHIND the sweeping needle/hand)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeText,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = if (isDarkTheme) Color.White.copy(alpha = 0.85f) else Color(0xFF121212).copy(alpha = 0.85f)
                    )
                    Text(
                        text = centisText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        modifier = Modifier.padding(bottom = 4.dp, start = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isRunning) "RUNNING" else if (totalMs > 0) "PAUSED" else "READY",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isRunning) Color(0xFF00E676) else if (totalMs > 0) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    letterSpacing = 1.2.sp
                )
            }

            // LAYER 3: Physical Sweeping Second Hand (Needle) & Pivot Hub (Drawn in foreground)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val strokeWidthVal = 6f
                val dialRadius = radius - strokeWidthVal

                val handAngle = ((totalMs % 60000) / 60000f) * 360f - 90f
                val angleInRadians = Math.toRadians(handAngle.toDouble())
                val handLength = dialRadius - 16f

                val endX = center.x + handLength * Math.cos(angleInRadians).toFloat()
                val endY = center.y + handLength * Math.sin(angleInRadians).toFloat()

                val needleColor = if (isRunning) Color(0xFFFF3D00) else Color(0xFFFF9100)

                // Draw elegant main needle line pointing to current progression
                drawLine(
                    color = needleColor,
                    start = center,
                    end = Offset(endX, endY),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )

                // Draw central pivot base hub
                drawCircle(
                    color = needleColor,
                    radius = 5f,
                    center = center
                )
                drawCircle(
                    color = if (isDarkTheme) Color.Black else Color.White,
                    radius = 2f,
                    center = center
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Dynamic Symmetrical Controls Button Row
        val isNeutral = totalMs == 0L

        // Offset animation progress: 0f means centered, 1f means expanded outwards
        val buttonOffsetAnimProgress by animateFloatAsState(
            targetValue = if (isNeutral) 0f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            ),
            label = "buttonOffset"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxOffsetDp = 80.dp // distance from center to side
            val currentOffsetDp = maxOffsetDp * buttonOffsetAnimProgress

            // 1. LAP / RESET Button (Moves to the left: negative offset)
            val leftButtonAlpha = buttonOffsetAnimProgress
            val leftButtonScale = 0.5f + (0.5f * buttonOffsetAnimProgress)

            if (buttonOffsetAnimProgress > 0.01f) {
                val leftButtonBgColor = if (isRunning) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                } else {
                    Color(0xFFFF5252).copy(alpha = 0.12f) // red tone for Reset when paused
                }
                val leftButtonContentColor = if (isRunning) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color(0xFFFF5252) // red text for Reset
                }
                val leftButtonBorderColor = leftButtonContentColor.copy(alpha = 0.4f)

                Box(
                    modifier = Modifier
                        .offset(x = -currentOffsetDp)
                        .size(76.dp)
                        .graphicsLayer {
                            alpha = leftButtonAlpha
                            scaleX = leftButtonScale
                            scaleY = leftButtonScale
                        }
                        .clip(CircleShape)
                        .background(leftButtonBgColor)
                        .border(1.5.dp, leftButtonBorderColor, CircleShape)
                        .clickable {
                            if (isRunning) {
                                viewModel.addLap()
                            } else {
                                viewModel.resetStopwatch()
                            }
                        }
                        .testTag("lap_reset_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Crossfade(
                        targetState = isRunning,
                        label = "leftButtonContent"
                    ) { running ->
                        if (running) {
                            // Flag icon instead of lap text
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = "Lap",
                                tint = leftButtonContentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Text(
                                text = "Reset",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = leftButtonContentColor
                            )
                        }
                    }
                }
            }

            // 2. START / PAUSE Button (Moves to the right: positive offset)
            val rightButtonBgColor = if (isRunning) {
                Color(0xFFFF5252).copy(alpha = 0.15f)
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
            val rightButtonContentColor = if (isRunning) {
                Color(0xFFFF5252)
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            val rightButtonBorderColor = if (isRunning) {
                Color(0xFFFF5252).copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            }

            Box(
                modifier = Modifier
                    .offset(x = currentOffsetDp)
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(rightButtonBgColor)
                    .border(2.dp, rightButtonBorderColor, CircleShape)
                    .clickable {
                        if (isRunning) {
                            viewModel.pauseStopwatch()
                        } else {
                            viewModel.startStopwatch()
                        }
                    }
                    .testTag("start_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(
                    targetState = isRunning,
                    label = "rightButtonContent"
                ) { running ->
                    Icon(
                        imageVector = if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (running) "Pause stopwatch timer" else "Start stopwatch timer",
                        tint = rightButtonContentColor,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            thickness = 1.dp
        )

        // Continuous lap splits log screen list
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("laps_list"),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (laps.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Empty stopwatch laps log",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Laps Logged",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Text(
                            text = "Log lap times dynamically during countdown tracking",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            } else {
                val fastestNumber = if (laps.size >= 2) {
                    laps.minByOrNull { it.lapTime }?.lapNumber
                } else null
                val slowestNumber = if (laps.size >= 2) {
                    laps.maxByOrNull { it.lapTime }?.lapNumber
                } else null

                items(laps, key = { it.lapNumber }) { lap ->
                    val isFastest = lap.lapNumber == fastestNumber
                    val isSlowest = lap.lapNumber == slowestNumber

                    val accentColor = when {
                        isFastest -> Color(0xFF00E676)
                        isSlowest -> Color(0xFFFF5252)
                        else -> MaterialTheme.colorScheme.primary
                    }

                    val cardBorderColor = when {
                        isFastest -> Color(0xFF00E676).copy(alpha = 0.4f)
                        isSlowest -> Color(0xFFFF5252).copy(alpha = 0.4f)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                    }

                    val badgeBgColor = when {
                        isFastest -> Color(0xFF00E676).copy(alpha = 0.12f)
                        isSlowest -> Color(0xFFFF5252).copy(alpha = 0.12f)
                        else -> Color.Transparent
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("lap_item_card_${lap.lapNumber}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            cardBorderColor
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Lap specific dynamic leading icon indicator (flag/timer)
                                val leadingIconColor = when {
                                    isFastest -> Color(0xFF00E676)
                                    isSlowest -> Color(0xFFFF5252)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                                Icon(
                                    imageVector = if (isFastest) Icons.Default.Flag else if (isSlowest) Icons.Default.Timer else Icons.Default.Flag,
                                    contentDescription = "Lap Icon indicator",
                                    tint = leadingIconColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = String.format(Locale.getDefault(), "Lap %02d", lap.lapNumber),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isFastest) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "FASTEST",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 9.sp,
                                        color = Color(0xFF00E676),
                                        modifier = Modifier
                                            .background(badgeBgColor, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                if (isSlowest) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "SLOWEST",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 9.sp,
                                        color = Color(0xFFFF5252),
                                        modifier = Modifier
                                            .background(badgeBgColor, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                val lapMin = (lap.lapTime / 60000)
                                val lapSec = (lap.lapTime % 60000) / 1000
                                val lapCs = (lap.lapTime % 1000) / 10
                                val lapStr = String.format(Locale.getDefault(), "+%02d:%02d.%02d", lapMin, lapSec, lapCs)

                                val cumMin = (lap.cumulativeTime / 60000)
                                val cumSec = (lap.cumulativeTime % 60000) / 1000
                                val cumCs = (lap.cumulativeTime % 1000) / 10
                                val cumStr = String.format(Locale.getDefault(), "%02d:%02d.%02d", cumMin, cumSec, cumCs)

                                Text(
                                    text = lapStr,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 15.sp,
                                    color = accentColor
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = cumStr,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
