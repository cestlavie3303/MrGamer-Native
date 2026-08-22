package com.mrgamer.app

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MrGamerApp(
    repository: AppRepository,
    settings: AppSettings,
    shift: ShiftState
) {
    val state = MrGamerState.create(repository)
    val activeTab by state.activeTab.collectAsState()
    val currentTimeStr by state.currentTimeStr.collectAsState()
    var showSyncDialog by remember { mutableStateOf(false) }
    val devices by state.devices.collectAsState()
    val products by state.products.collectAsState()
    val expenses by state.expenses.collectAsState()
    val logs by state.logs.collectAsState()
    val currentSettings by state.settings.collectAsState()
    val currentShift by state.shift.collectAsState()

    // Live clock
    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            val hour24 = SimpleDateFormat("HH", Locale.US).format(now).toInt()
            val period = if (hour24 >= 12) "م" else "ص"
            var hour12 = hour24 % 12
            if (hour12 == 0) hour12 = 12
            val timeStr = String.format(Locale.US, "%02d:%02d:%02d %s",
                hour12,
                SimpleDateFormat("mm", Locale.US).format(now).toInt(),
                SimpleDateFormat("ss", Locale.US).format(now).toInt(),
                period
            )
            state._currentTimeStr.value = timeStr
            delay(1000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Logo
                        Text(
                            text = "Mr.Gamer",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black
                        )

            // Sync Button + Clock
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Sync button
                IconButton(
                    onClick = { showSyncDialog = true },
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFFEEF2FF), RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        Icons.Filled.Sync,
                        contentDescription = "مزامنة",
                        modifier = Modifier.size(16.dp),
                        tint = Color(0xFF4F46E5)
                    )
                }

                // Clock
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = currentTimeStr,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                }
            }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                val items = listOf(
                    NavItem("dashboard", "الأجهزة", Icons.Filled.Gamepad, Icons.Outlined.Gamepad),
                    NavItem("logs", "السجلات", Icons.Filled.History, Icons.Outlined.History),
                    NavItem("expenses", "المخزن والمصروفات", Icons.Filled.Inventory, Icons.Outlined.Inventory),
                    NavItem("reports", "التقارير المالية", Icons.Filled.TrendingUp, Icons.Outlined.TrendingUp),
                    NavItem("settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
                )

                items.forEach { item ->
                    val isSelected = activeTab == item.id
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { state.setActiveTab(item.id) },
                        icon = {
                            Icon(
                                if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = {
                            Text(
                                text = item.label,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.padding(paddingValues)) {
            when (activeTab) {
                "dashboard" -> DashboardScreen(
                    state = state,
                    settings = currentSettings,
                    shift = currentShift
                )
                "logs" -> LogsScreen(
                    logs = logs,
                    expenses = expenses,
                    shiftDate = currentShift.currentDate
                )
                "expenses" -> ExpensesScreen(
                    products = products,
                    expenses = expenses,
                    shiftDate = currentShift.currentDate,
                    repository = repository
                )
                "reports" -> ReportsScreen(
                    logs = logs,
                    expenses = expenses,
                    shiftDate = currentShift.currentDate
                )
                "settings" -> SettingsScreen(
                    settings = currentSettings,
                    onSaveSettings = { newSettings ->
                        state.saveSettings(newSettings)
                    },
                    repository = repository
                )
            }
        }
    }

    // Sync Dialog
    if (showSyncDialog) {
        SyncScreen(
            repository = repository,
            onSyncReceived = { result ->
                // Refresh data after sync
                showSyncDialog = false
            },
            onDismiss = { showSyncDialog = false }
        )
    }
}

data class NavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)
