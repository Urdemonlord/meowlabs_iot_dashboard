package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import androidx.compose.ui.res.painterResource
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Navigation screens state machine enum
enum class ActiveScreen {
    DASHBOARD,
    DEVICE_DETAIL,
    CONNECTIONS,
    ALERTS_LOG,
    SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppContainer(
    repository: DeviceRepository,
    database: AppDatabase,
    themePref: String = "system",
    onThemeChange: (String) -> Unit = {}
) {
    var currentScreen by remember { mutableStateOf(ActiveScreen.DASHBOARD) }
    var selectedDeviceId by remember { mutableStateOf<String?>(null) }

    // Core Data collections binding cleanly with collectAsState
    val devices by repository.allDevices.collectAsState(initial = emptyList())
    val alertsHistory by repository.alertHistory.collectAsState(initial = emptyList())
    val profiles by repository.connectionProfiles.collectAsState(initial = emptyList())
    val pendingCommands by repository.pendingCommands.collectAsState(initial = emptyList())
    val alertRules by repository.alertRules.collectAsState(initial = emptyList())

    val unacknowledgedAlertsCount = alertsHistory.count { !it.isAcknowledged }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = currentScreen == ActiveScreen.DASHBOARD || currentScreen == ActiveScreen.DEVICE_DETAIL,
                    onClick = { currentScreen = ActiveScreen.DASHBOARD },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                    label = { Text("Overview") }
                )
                NavigationBarItem(
                    selected = currentScreen == ActiveScreen.ALERTS_LOG,
                    onClick = { currentScreen = ActiveScreen.ALERTS_LOG },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (unacknowledgedAlertsCount > 0) {
                                    Badge(containerColor = AlertCritical) {
                                        Text(unacknowledgedAlertsCount.toString(), color = Color.White)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Alerts")
                        }
                    },
                    label = { Text("Alerts") }
                )
                NavigationBarItem(
                    selected = currentScreen == ActiveScreen.CONNECTIONS,
                    onClick = { currentScreen = ActiveScreen.CONNECTIONS },
                    icon = {
                        BadgedBox(
                            badge = {
                                val offline = profiles.none { it.isActive }
                                if (offline) {
                                    Badge(containerColor = AlertWarning) {
                                        Text("OFFLINE", fontSize = 8.sp, color = MaterialTheme.colorScheme.background, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Build, contentDescription = "Networks")
                        }
                    },
                    label = { Text("Sources") }
                )
                NavigationBarItem(
                    selected = currentScreen == ActiveScreen.SETTINGS,
                    onClick = { currentScreen = ActiveScreen.SETTINGS },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Config") }
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(paddingValues)
        ) {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
                },
                label = "ScreenTransitions"
            ) { targetScreen ->
                when (targetScreen) {
                    ActiveScreen.DASHBOARD -> DashboardScreen(
                        devices = devices,
                        repository = repository,
                        onDeviceClicked = { id ->
                            selectedDeviceId = id
                            currentScreen = ActiveScreen.DEVICE_DETAIL
                        }
                    )
                    ActiveScreen.DEVICE_DETAIL -> {
                        val device = devices.find { it.deviceId == selectedDeviceId }
                        if (device != null) {
                            DeviceDetailScreen(
                                device = device,
                                repository = repository,
                                database = database,
                                onBack = { currentScreen = ActiveScreen.DASHBOARD }
                            )
                        } else {
                            currentScreen = ActiveScreen.DASHBOARD
                        }
                    }
                    ActiveScreen.ALERTS_LOG -> AlertsHistoryScreen(
                        alerts = alertsHistory,
                        repository = repository
                    )
                    ActiveScreen.CONNECTIONS -> ConnectionsScreen(
                        profiles = profiles,
                        pendingCommands = pendingCommands,
                        repository = repository
                    )
                    ActiveScreen.SETTINGS -> SettingsScreen(
                        context = context,
                        repository = repository,
                        devices = devices,
                        themePref = themePref,
                        onThemeChange = onThemeChange
                    )
                }
            }
        }
    }
}

// ==========================================
// A. DASHBOARD VIEW (HOME GRID)
// ==========================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    devices: List<DeviceEntity>,
    repository: DeviceRepository,
    onDeviceClicked: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterChip by remember { mutableStateOf("All") } // "All", "Online", "Offline", "Alerts"
    var isImportDialogOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Filter list logic
    val filteredDevices = devices.filter { dev ->
        val matchesSearch = dev.deviceName.contains(searchQuery, ignoreCase = true) ||
                dev.deviceType.contains(searchQuery, ignoreCase = true) ||
                dev.location.contains(searchQuery, ignoreCase = true)

        val matchesChip = when (selectedFilterChip) {
            "Online" -> dev.status == "online"
            "Offline" -> dev.status == "offline"
            "Alerts" -> {
                // If device metrics currently trigger warnings
                dev.fieldsJson.contains("warning") || dev.fieldsJson.contains("critical")
            }
            else -> true
        }
        matchesSearch && matchesChip
    }

    // Grouping by Room/Zone for nested visual collapsing sections
    val rooms = filteredDevices.groupBy { it.groupId }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Dashboard Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_meowlabs_logo_inline),
                        contentDescription = "MeowLabs logo",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "meow",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            )
                            Text(
                                text = "labs",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            )
                        }
                        Text(
                            text = "IOT DASHBOARD",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.5.sp
                        )
                    }
                }
                IconButton(onClick = {
                    Toast.makeText(context, "Refreshing database...", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync refresh", tint = Color(0xFF38BDF8))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Robust Search Bar (Section 5.4)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search location, model code...", color = TechTextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search icon", tint = TechTextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TechBlue,
                    unfocusedBorderColor = TechSurfaceHover,
                    focusedContainerColor = TechSurface,
                    unfocusedContainerColor = TechSurface
                ),
                shape = RoundedCornerShape(24.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Filter Chips Bar (Section 5.4)
            val chips = listOf("All", "Online", "Offline", "Alerts")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chips.forEach { chipName ->
                    val isSelected = selectedFilterChip == chipName
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilterChip = chipName },
                        label = { Text(chipName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TechSurfaceHover,
                            selectedLabelColor = Color(0xFF001D36),
                            containerColor = TechSurface,
                            labelColor = TechTextMuted
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            borderColor = if (isSelected) TechSurfaceHover else TechSurfaceHover.copy(alpha = 0.5f),
                            enabled = true,
                            selected = isSelected
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredDevices.isEmpty()) {
                // Polished Empty State with icon
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "No devices found",
                            tint = TechTextMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No metrics matched filters",
                            color = TechTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Clear search query or import device bundle",
                            color = TechTextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                // Collapse rooms view / layout sections
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    rooms.forEach { (roomName, mDevices) ->
                        item {
                            Column {
                                Text(
                                    text = "ZONE: ${roomName.uppercase()}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TechIndigo,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                Divider(color = TechSurfaceHover, thickness = 1.dp)
                            }
                        }

                        items(mDevices) { device ->
                            DeviceCardItem(
                                device = device,
                                repository = repository,
                                onClicked = { onDeviceClicked(device.deviceId) }
                            )
                        }
                    }
                }
            }
        }

        // FAB to import device configurations bundle (Section 5.4 / 5.6)
        FloatingActionButton(
            onClick = { isImportDialogOpen = true },
            containerColor = TechBlue,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "Import device JSON config")
        }

        if (isImportDialogOpen) {
            ImportBundleFileDialog(
                onDismiss = { isImportDialogOpen = false },
                onImported = { isImported ->
                    isImportDialogOpen = false
                    if (isImported) {
                        Toast.makeText(context, "Device config blueprint registered!", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Failed to validate descriptor payload.", Toast.LENGTH_SHORT).show()
                    }
                },
                repository = repository
            )
        }
    }
}

// Renderable Device Card displaying summary / live status
@Composable
fun DeviceCardItem(
    device: DeviceEntity,
    repository: DeviceRepository,
    onClicked: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClicked() }
            .border(
                1.dp,
                if (device.isPinned) TechBlue.copy(alpha = 0.5f) else TechSurfaceHover,
                RoundedCornerShape(16.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = TechSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = device.deviceName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TechTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (device.isPinned) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Pinned",
                                tint = TechBlue,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = "${device.deviceType} · ${device.location}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TechTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Online status chip badge - fixed width constraint prevention
                val isOnline = device.status == "online"
                val statusColor = if (isOnline) AlertNormal else TechTextMuted
                Box(
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .border(1.dp, statusColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = device.status.uppercase(),
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Adaptive Summary metrics rendering (shows up to 2 key fields)
            val converters = Converters()
            val fields = converters.toFieldsList(device.fieldsJson).take(2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                fields.forEach { field ->
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .border(0.5.dp, TechSurfaceHover, RoundedCornerShape(12.dp)),
                        colors = CardDefaults.cardColors(containerColor = TechDarkBg.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = field.label,
                                fontSize = 10.sp,
                                color = TechTextMuted,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when (field.widget_type) {
                                    "toggle" -> if (field.value == 1.0) "CLOSE" else "OPEN"
                                    "map_pin" -> "RADAR"
                                    "log_feed" -> "${(field.string_value ?: "").split(";").size} entries"
                                    else -> "${field.value ?: "--"}${field.unit ?: ""}"
                                },
                                color = TechBlue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Footer pinning actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        scope.launch { repository.togglePinState(device.deviceId, device.isPinned) }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(
                        imageVector = if (device.isPinned) Icons.Default.Star else Icons.Default.Star,
                        contentDescription = "Pin toggler",
                        modifier = Modifier.size(14.dp),
                        tint = if (device.isPinned) TechBlue else TechTextMuted
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (device.isPinned) "Unpin" else "Pin",
                        fontSize = 11.sp,
                        color = if (device.isPinned) TechBlue else TechTextMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                TextButton(
                    onClick = {
                        scope.launch { repository.hideDevice(device.deviceId) }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Hide controller",
                        modifier = Modifier.size(14.dp),
                        tint = AlertCritical
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hide", fontSize = 11.sp, color = AlertCritical)
                }
            }
        }
    }
}

// ==========================================
// B. DEVICE EXPANDED DETAILS (RULES BUILDER)
// ==========================================

@Composable
fun DeviceDetailScreen(
    device: DeviceEntity,
    repository: DeviceRepository,
    database: AppDatabase,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val converters = Converters()
    val fields = converters.toFieldsList(device.fieldsJson)

    var showRuleBuilderDialog by remember { mutableStateOf(false) }

    // State for setting custom rule
    var targetFieldId by remember { mutableStateOf("") }
    var alertAboveLimit by remember { mutableStateOf("") }
    var alertBelowLimit by remember { mutableStateOf("") }
    var severityOption by remember { mutableStateOf("warning") } // info, warning, critical

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Upper Navigation bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Return home", tint = TechBlue)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = device.deviceName,
                    style = MaterialTheme.typography.titleLarge,
                    color = TechTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ID: ${device.deviceId} · Area: ${device.location}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TechTextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Device Status Box Panel
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TechSurfaceHover, RoundedCornerShape(8.dp)),
            colors = CardDefaults.cardColors(containerColor = TechSurface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Active Connection Node", fontSize = 11.sp, color = TechTextMuted)
                    Text(
                        text = if (device.status == "online") "Nominal Streaming Links OK" else "Device offline. Retaining queue.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (device.status == "online") AlertNormal else AlertWarning
                    )
                }

                Button(
                    onClick = { showRuleBuilderDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = TechIndigo),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add alert rule", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Set Alert", fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Large List of Adaptive Telemetry Field Widgets containing rolling history flows
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(fields) { field ->
                // Bind rolling time-series telemetry specifically to this widget (Section 5.2/5.3)
                val telemetryHistory by repository.getTelemetryFlow(device.deviceId, field.field_id)
                    .collectAsState(initial = emptyList())

                AdaptiveWidgetSelector(
                    field = field,
                    historyList = telemetryHistory,
                    onCommandSent = { newValue ->
                        scope.launch {
                            repository.sendDeviceCommand(device.deviceId, field.field_id, newValue)
                        }
                    }
                )
            }
        }
    }

    if (showRuleBuilderDialog) {
        Dialog(onDismissRequest = { showRuleBuilderDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TechSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Build Custom Rule",
                        style = MaterialTheme.typography.titleMedium,
                        color = TechBlue,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Field Select Dropdown (simplified as checkboxes or row listing)
                    Text("Choose sensor variable module:", fontSize = 11.sp, color = TechTextMuted)
                    Spacer(modifier = Modifier.height(4.dp))

                    fields.forEach { f ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { targetFieldId = f.field_id }
                                .background(
                                    if (targetFieldId == f.field_id) TechIndigo.copy(alpha = 0.3f) else Color.Transparent,
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = targetFieldId == f.field_id, onClick = { targetFieldId = f.field_id })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(f.label, fontSize = 12.sp, color = TechTextPrimary)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Above limit threshold field
                    OutlinedTextField(
                        value = alertAboveLimit,
                        onValueChange = { alertAboveLimit = it },
                        label = { Text("Alarm if value goes above:") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TechBlue, unfocusedBorderColor = TechSurfaceHover),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Severity Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Severity Channel:", fontSize = 11.sp, color = TechTextMuted)
                        val severities = listOf("info", "warning", "critical")
                        Row {
                            severities.forEach { s ->
                                TextButton(
                                    onClick = { severityOption = s },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = if (severityOption == s) TechBlue else TechTextMuted
                                    )
                                ) {
                                    Text(s.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showRuleBuilderDialog = false }) {
                            Text("Cancel", color = AlertCritical)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = {
                                if (targetFieldId.isNotEmpty()) {
                                    val limit = alertAboveLimit.toDoubleOrNull()
                                    scope.launch {
                                        repository.addAlertRule(
                                            AlertRuleEntity(
                                                id = "${device.deviceId}-$targetFieldId",
                                                deviceId = device.deviceId,
                                                fieldId = targetFieldId,
                                                label = "Limit for variable $targetFieldId",
                                                aboveValue = limit,
                                                severity = severityOption,
                                                isActive = true
                                            )
                                        )
                                        showRuleBuilderDialog = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TechBlue, contentColor = TechDarkBg)
                        ) {
                            Text("Save Rule")
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// C. ALERTS CENTER LOGS SCREEN
// ==========================================

@Composable
fun AlertsHistoryScreen(
    alerts: List<AlertHistoryEntity>,
    repository: DeviceRepository
) {
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "ALERTS AUDIT LOG",
                    style = MaterialTheme.typography.titleLarge,
                    color = AlertCritical,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Historical logs of local threshold breaches",
                    style = MaterialTheme.typography.bodySmall,
                    color = TechTextMuted
                )
            }

            Row {
                IconButton(onClick = { scope.launch { repository.acknowledgeAllAlerts() } }) {
                    Icon(Icons.Default.Check, contentDescription = "Acknowledge all alerts logs", tint = AlertNormal)
                }
                IconButton(onClick = { scope.launch { repository.clearAlertHistory() } }) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear absolute logs list", tint = TechTextMuted)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (alerts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Safe bounds icon",
                        tint = AlertNormal,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Baseline Optimal States", fontWeight = FontWeight.Bold, color = TechTextPrimary)
                    Text("No sensor thresholds exceeded baseline parameters.", fontSize = 12.sp, color = TechTextMuted)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(alerts) { alert ->
                    val colorSev = when (alert.severity) {
                        "critical" -> AlertCritical
                        "warning" -> AlertWarning
                        else -> TechBlue
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (alert.isAcknowledged) TechSurfaceHover else colorSev.copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp)
                            ),
                        colors = CardDefaults.cardColors(
                            containerColor = if (alert.isAcknowledged) TechSurface.copy(alpha = 0.6f) else TechSurface
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(colorSev, RoundedCornerShape(50))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = alert.deviceName,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (alert.isAcknowledged) TechTextMuted else TechTextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = alert.severity.uppercase(),
                                        color = colorSev,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 9.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = "${alert.fieldLabel} breached and went ${alert.condition}: current reading ${alert.value}",
                                    fontSize = 11.sp,
                                    color = if (alert.isAcknowledged) TechTextMuted else TechTextPrimary
                                )
                            }

                            if (!alert.isAcknowledged) {
                                IconButton(onClick = { scope.launch { repository.acknowledgeAlert(alert.id) } }) {
                                    Icon(Icons.Default.Check, contentDescription = "Acknowledge singular breach notification", tint = AlertNormal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// D. CONNECTION MANAGEMENT SOURCE SCREEN
// ==========================================

@Composable
fun ConnectionsScreen(
    profiles: List<ConnectionProfileEntity>,
    pendingCommands: List<PendingCommandEntity>,
    repository: DeviceRepository
) {
    val scope = rememberCoroutineScope()
    var showWizardDialog by remember { mutableStateOf(false) }

    // State parameters for connection config
    var inputProfName by remember { mutableStateOf("") }
    var inputHost by remember { mutableStateOf("192.168.1.100") }
    var inputPort by remember { mutableStateOf("1883") }
    var inputTopic by remember { mutableStateOf("sensors/#") }
    var selectedProtocol by remember { mutableStateOf("MQTT") } // "MQTT", "HTTP_POLL"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "CONNECTION SOURCES",
                    style = MaterialTheme.typography.titleLarge,
                    color = TechBlue,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Manage external cloud brokers & polling hubs",
                    style = MaterialTheme.typography.bodySmall,
                    color = TechTextMuted
                )
            }

            IconButton(onClick = { showWizardDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Configure connection wizard", tint = TechBlue)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Connection profiles list
        Text("Active Protocols Pipelines", fontSize = 11.sp, color = TechTextMuted, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.weight(1.5f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(profiles) { profile ->
                val isActive = profile.isActive
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isActive) AlertNormal.copy(alpha = 0.5f) else TechSurfaceHover,
                            RoundedCornerShape(8.dp)
                        ),
                    colors = CardDefaults.cardColors(containerColor = TechSurface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    profile.name,
                                    fontWeight = FontWeight.Bold,
                                    color = TechTextPrimary,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = profile.protocol,
                                    fontSize = 10.sp,
                                    color = TechBlue,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(TechBlue.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Target: ${profile.host}:${profile.port} @ Topic: ${profile.topicOrPath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TechTextMuted
                            )
                        }

                        // Toggle protocol pipeline online/offline instantly (Section 5.3 / 5.6 offline simulation)
                        Switch(
                            checked = isActive,
                            onCheckedChange = { isToggled ->
                                scope.launch {
                                    repository.addProfile(profile.copy(isActive = isToggled))
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AlertNormal,
                                checkedTrackColor = AlertNormal.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Outbound offline commands queue monitor (Section 5.3)
        Text("Command Transmission Backlog Buffer Queue", fontSize = 11.sp, color = TechTextMuted, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))

        if (pendingCommands.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(TechSurface, RoundedCornerShape(8.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Outbound queue empty. Commands fully synchronized.",
                    fontSize = 12.sp,
                    color = TechTextMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(pendingCommands) { cmd ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TechSurfaceHover),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "DEVICE: ${cmd.deviceId}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = TechTextPrimary
                                )
                                Text(
                                    text = "Send metric: ${cmd.fieldId} -> value ${cmd.commandValue}",
                                    fontSize = 10.sp,
                                    color = TechTextMuted
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .padding(end = 4.dp),
                                    strokeWidth = 1.5.dp,
                                    color = AlertWarning
                                )
                                Text(
                                    text = cmd.status.uppercase(),
                                    color = AlertWarning,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWizardDialog) {
        Dialog(onDismissRequest = { showWizardDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TechSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "External Pipeline Wizard",
                        style = MaterialTheme.typography.titleMedium,
                        color = TechBlue,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = inputProfName,
                        onValueChange = { inputProfName = it },
                        label = { Text("Profile Alias Name:") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TechBlue, unfocusedBorderColor = TechSurfaceHover),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Transport:", fontSize = 11.sp, color = TechTextMuted)
                        Row {
                            listOf("MQTT", "HTTP_POLL").forEach { p ->
                                Button(
                                    onClick = { selectedProtocol = p },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedProtocol == p) TechBlue else TechSurfaceHover,
                                        contentColor = if (selectedProtocol == p) TechDarkBg else TechTextMuted
                                    ),
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(p, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = inputHost,
                        onValueChange = { inputHost = it },
                        label = { Text("Broker Server Host IP:") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TechBlue, unfocusedBorderColor = TechSurfaceHover),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = inputPort,
                        onValueChange = { inputPort = it },
                        label = { Text("Port Offset Number:") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TechBlue, unfocusedBorderColor = TechSurfaceHover),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = inputTopic,
                        onValueChange = { inputTopic = it },
                        label = { Text("Topic Scope Endpoint:") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TechBlue, unfocusedBorderColor = TechSurfaceHover),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showWizardDialog = false }) {
                            Text("Dismiss", color = AlertCritical)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = {
                                if (inputProfName.isNotEmpty()) {
                                    scope.launch {
                                        repository.addProfile(
                                            ConnectionProfileEntity(
                                                id = "prof-${System.currentTimeMillis()}",
                                                name = inputProfName,
                                                protocol = selectedProtocol,
                                                host = inputHost,
                                                port = inputPort.toIntOrNull() ?: 1883,
                                                topicOrPath = inputTopic,
                                                pollingIntervalSec = 5,
                                                isActive = true
                                            )
                                        )
                                        showWizardDialog = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TechBlue, contentColor = TechDarkBg)
                        ) {
                            Text("Link Hub")
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// E. SETTINGS & telemetry DATA EXPORT SCREEN
// ==========================================

@Composable
fun SettingsScreen(
    context: Context,
    repository: DeviceRepository,
    devices: List<DeviceEntity>,
    themePref: String = "system",
    onThemeChange: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val hiddenCount = devices.count { it.isHidden }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "SYSTEM CONFIG & UTILITY",
                style = MaterialTheme.typography.titleLarge,
                color = TechBlue,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Text(
                text = "Configure visual profiles and offline exports",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Display Customization Section (New Theme Selection)
        Text("Display Customization", fontSize = 11.sp, color = TechIndigo, fontWeight = FontWeight.Bold)

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = borderStroke()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Visual Theme Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Choose between the fresh clinical Light theme, the ultra-premium Dark theme, or let the app follow your Android system default setting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val options = listOf(
                        "system" to "System Default (Dynamic)",
                        "light" to "Always Light Theme",
                        "dark" to "Always Dark Theme"
                    )
                    options.forEach { (key, label) ->
                        val isSelected = themePref == key
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onThemeChange(key) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onThemeChange(key) },
                                colors = RadioButtonDefaults.colors(selectedColor = TechBlue)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        // Section header
        Text("Local Storage Parameters", fontSize = 11.sp, color = TechIndigo, fontWeight = FontWeight.Bold)

        // Telemetry exporting buttons (Section 5.7)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = borderStroke()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Telemetry Export Terminal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Extract absolute local database history into portable flat structure CSV charts for reporting analysis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        scope.launch {
                            val uri = repository.exportTelemetryToCsv()
                            if (uri != null) {
                                // Open Android Share Intent Sheet seamlessly
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "IoT Dashboard Telemetry Logs Export")
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                val chooser = Intent.createChooser(intent, "Share Telemetry Database Export CSV")
                                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(chooser)
                            } else {
                                Toast.makeText(context, "No local measurements data logged in history caches.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TechBlue, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = "CSV File export", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Telemetry CSV Logs")
                }
            }
        }

        // Recover Hidden Controllers Panel
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = borderStroke()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Device Layout Visibility",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Restore hidden system controller metrics back on the main grid screen tabs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Currently hidden: $hiddenCount nodes",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )

                    if (hiddenCount > 0) {
                        TextButton(onClick = {
                            scope.launch {
                                devices.forEach {
                                    if (it.isHidden) {
                                        repository.unhideDevice(it.deviceId)
                                    }
                                }
                            }
                        }) {
                            Text("Unhide All", color = TechBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // App Information Box
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = borderStroke()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_meowlabs_logo_inline),
                    contentDescription = "MeowLabs logo",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("meow", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp)
                    Text("labs", fontWeight = FontWeight.ExtraBold, color = Color(0xFF38BDF8), fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("IoT Core Engine", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Version 1.2.5 (High-Performance Client)", fontSize = 11.sp, color = TechTextMuted)
                Text("Real-Time Network-Ready SQLite Engine Active", fontSize = 11.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ==========================================
// F. HELPERS / DIALOG BLUEPRINT LOADER
// ==========================================

@Composable
fun ImportBundleFileDialog(
    onDismiss: () -> Unit,
    onImported: (Boolean) -> Unit,
    repository: DeviceRepository
) {
    val scope = rememberCoroutineScope()
    var pastedJsonText by remember { mutableStateOf("") }

    // Industrial templated payloads to load instantly
    val industrialBoilerPayload = """
    {
      "device_id": "boiler-room-99",
      "device_name": "Steam Boiler Phase 3",
      "device_type": "Boiler Actuator Sensor",
      "location": "Building C / Floor 1",
      "status": "online",
      "fields": [
        {
          "field_id": "boiler_pressure",
          "label": "Steam Output Pressure",
          "widget_type": "gauge",
          "value": 4.25,
          "unit": "Bar",
          "value_range": { "min": 0, "max": 10 },
          "thresholds": [{ "level": "warning", "above": 8.0 }]
        },
        {
          "field_id": "exhaust_air",
          "label": "CO2 Concentration Level",
          "widget_type": "sparkline",
          "value": 310.0,
          "unit": "ppm",
          "value_range": { "min": 0, "max": 1000 }
        }
      ]
    }
    """.trimIndent()

    val environmentalStationPayload = """
    {
      "device_id": "weather-node-03",
      "device_name": "Roof Meteorological Rig",
      "device_type": "Weather Sensor Rig",
      "location": "Astro-Dome Roof Structure",
      "status": "online",
      "fields": [
        {
          "field_id": "wind_velocity",
          "label": "Anemometer Wind Velocity",
          "widget_type": "gauge",
          "value": 18.5,
          "unit": "km/h",
          "value_range": { "min": 0, "max": 120 },
          "thresholds": [{ "level": "warning", "above": 45.0 }]
        },
        {
          "field_id": "uv_radiation",
          "label": "UV Radiation Level Index",
          "widget_type": "bar",
          "value": 3.8,
          "unit": "index",
          "value_range": { "min": 0, "max": 12 }
        }
      ]
    }
    """.trimIndent()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = TechSurface),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Import Device Configuration Schema",
                    style = MaterialTheme.typography.titleMedium,
                    color = TechBlue,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Paste any Device Descriptor JSON package to automatically generate a tailored widgets controller card.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TechTextMuted
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Helper triggers to paste preset templates instantly
                Text("Select Sample Blueprints:", fontSize = 10.sp, color = TechIndigo, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { pastedJsonText = industrialBoilerPayload },
                        colors = ButtonDefaults.buttonColors(containerColor = TechSurfaceHover, contentColor = TechBlue),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Boiler Node", fontSize = 10.sp)
                    }
                    Button(
                        onClick = { pastedJsonText = environmentalStationPayload },
                        colors = ButtonDefaults.buttonColors(containerColor = TechSurfaceHover, contentColor = TechBlue),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Weather Node", fontSize = 10.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = pastedJsonText,
                    onValueChange = { pastedJsonText = it },
                    placeholder = { Text("Paste descriptor JSON schema...", color = TechTextMuted) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TechTextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TechBlue,
                        unfocusedBorderColor = TechSurfaceHover
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Discard", color = AlertCritical)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = {
                            if (pastedJsonText.isNotEmpty()) {
                                scope.launch {
                                    val result = repository.importDeviceFromJson(pastedJsonText)
                                    onImported(result)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TechBlue, contentColor = TechDarkBg)
                    ) {
                        Text("Generate Card")
                    }
                }
            }
        }
    }
}

@Composable
private fun borderStroke() = androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
