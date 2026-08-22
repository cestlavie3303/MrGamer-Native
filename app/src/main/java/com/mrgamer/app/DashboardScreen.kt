package com.mrgamer.app

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    state: MrGamerState,
    settings: AppSettings,
    shift: ShiftState
) {
    val devices by state.devices.collectAsState()
    val products by state.products.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var selectedDevice by remember { mutableStateOf<DeviceEntity?>(null) }
    var showStartDialog by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var showEndDayDialog by remember { mutableStateOf(false) }

    // Low stock warning
    val lowStockProducts = products.filter { it.currentStock <= it.minStockThreshold }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10B981))
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "اللوحة الرئيسية",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Button(
                onClick = { showEndDayDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE11D48)
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("إنهاء الوردية", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Shift date
        Text(
            text = "الوردية: ${shift.currentDate}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )

        // Low Stock Warning
        if (lowStockProducts.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = Color(0xFFD97706))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("تنبيه المخزون المنخفض", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                        Text(
                            text = lowStockProducts.joinToString("، ") { "${it.name} (${it.currentStock})" },
                            fontSize = 10.sp,
                            color = Color(0xFFA16207)
                        )
                    }
                }
            }
        }

        // Devices Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(devices) { device ->
                DeviceCard(
                    device = device,
                    settings = settings,
                    onClick = {
                        selectedDevice = device
                        if (device.status == "available") {
                            showStartDialog = true
                        } else {
                            showDetailsDialog = true
                        }
                    },
                    onPauseResume = { isPause ->
                        coroutineScope.launch {
                            // TODO: Implement pause/resume logic
                        }
                    }
                )
            }
        }
    }

    // Start Session Dialog
    if (showStartDialog && selectedDevice != null) {
        StartSessionDialog(
            device = selectedDevice!!,
            settings = settings,
            onDismiss = { showStartDialog = false },
            onStart = { sessionData ->
                coroutineScope.launch {
                    // TODO: Start session
                    showStartDialog = false
                }
            }
        )
    }

    // End Day Dialog
    if (showEndDayDialog) {
        EndDayDialog(
            onDismiss = { showEndDayDialog = false },
            onConfirm = { password ->
                val success = state.endDay(password)
                showEndDayDialog = false
                success
            }
        )
    }
}

@Composable
fun DeviceCard(
    device: DeviceEntity,
    settings: AppSettings,
    onClick: () -> Unit,
    onPauseResume: (Boolean) -> Unit
) {
    val isActive = device.status == "active"
    val isPaused = device.status == "paused"
    val isAvailable = device.status == "available"
    val session = device.activeSessionJson?.let {
        try {
            com.google.gson.Gson().fromJson(it, ActiveSession::class.java)
        } catch (e: Exception) { null }
        } ?: run { null }

    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isActive, isPaused) {
        while (isActive || isPaused) {
            currentTime = System.currentTimeMillis()
            delay(200)
        }
    }

    val playCost = if (session != null) Calculations.calculatePlayCost(session, currentTime) else 0.0
    val playtimeMs = if (session != null) Calculations.calculateActivePlaytimeMs(session, currentTime) else 0L
    val currentPlayersCount = session?.segments?.lastOrNull()?.playersCount ?: 0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = when {
                isAvailable -> MaterialTheme.colorScheme.surface
                isActive -> Color(0xFFEEF2FF)
                isPaused -> Color(0xFFFFFBEB)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isActive -> Color(0xFF6366F1)
                isPaused -> Color(0xFFFBBF24)
                else -> Color(0xFFE5E7EB)
            }
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (device.type == DeviceType.PLAYSTATION) Icons.Filled.Gamepad else Icons.Filled.Computer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = when {
                            isActive -> Color(0xFF6366F1)
                            isPaused -> Color(0xFFF59E0B)
                            else -> Color(0xFF9CA3AF)
                        }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = device.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.type.value,
                            fontSize = 8.sp,
                            color = Color(0xFF9CA3AF)
                        )
                    }
                }

                // Status badge
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = when {
                        isActive -> Color(0xFFD1FAE5)
                        isPaused -> Color(0xFFFEF3C7)
                        else -> Color(0xFFF3F4F6)
                    }
                ) {
                    Text(
                        text = when {
                            isActive -> "نشط"
                            isPaused -> "مؤقت"
                            else -> "متاح"
                        },
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = when {
                            isActive -> Color(0xFF059669)
                            isPaused -> Color(0xFFD97706)
                            else -> Color(0xFF6B7280)
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (isActive || isPaused) {
                // Customer info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = session?.customerName ?: "زبون",
                        fontSize = 9.sp,
                        color = Color(0xFF6B7280),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$currentPlayersCount لاعب",
                        fontSize = 8.sp,
                        color = Color(0xFF4F46E5),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Timer and Cost
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF9FAFB), RoundedCornerShape(6.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Calculations.formatDuration(playtimeMs),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = if (isPaused) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = Calculations.formatCurrency(playCost),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF059669)
                    )
                }

                // Progress bar (if timed session)
                if (session != null && session.selectedDurationMinutes > 0) {
                    val targetMs = session.selectedDurationMinutes * 60 * 1000L
                    val progress = (playtimeMs.toFloat() / targetMs).coerceIn(0f, 1f)
                    val remainingMs = (targetMs - playtimeMs).coerceAtLeast(0)
                    val remainingStr = Calculations.formatDuration(remainingMs)

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("متبقي: $remainingStr", fontSize = 8.sp, color = Color(0xFFE11D48), fontWeight = FontWeight.Bold)
                            Text("${(progress * 100).toInt()}%", fontSize = 8.sp, color = Color(0xFF6B7280))
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .clip(RoundedCornerShape(1.dp)),
                            color = if (remainingMs < 5 * 60 * 1000) Color(0xFFE11D48) else Color(0xFF4F46E5)
                        )
                    }
                }

                // Pause/Resume button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = { onPauseResume(isPaused) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (isPaused) "استئناف" else "إيقاف مؤقت",
                            modifier = Modifier.size(16.dp),
                            tint = if (isPaused) Color(0xFF059669) else Color(0xFFD97706)
                        )
                    }
                }
            } else {
                // Available state
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("جاهز ومتاح", fontSize = 9.sp, color = Color(0xFF9CA3AF))
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFECFDF5)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFF059669))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("بدء الجلسة", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF059669))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartSessionDialog(
    device: DeviceEntity,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onStart: (Map<String, Any>) -> Unit
) {
    var customerName by remember { mutableStateOf("") }
    var playersCount by remember { mutableIntStateOf(if (device.type == DeviceType.PLAYSTATION) 2 else 1) }
    var sessionType by remember { mutableStateOf(SessionType.ONE_HOUR) }
    var customMinutes by remember { mutableStateOf("") }
    var paidAmount by remember { mutableStateOf("") }
    var isPlayPrepaid by remember { mutableStateOf(false) }

    val hourlyRate = Calculations.getHourlyRate(device.type, playersCount, settings)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .maxHeight(0.85f),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column {
                // Header
                Surface(
                    color = Color(0xFF111827),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Gamepad, contentDescription = null, tint = Color(0xFF34D399))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("بدء جلسة: ${device.name}", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color(0xFF9CA3AF))
                        }
                    }
                }

                // Form
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Customer Name
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("اسم الزبون (اختياري)") },
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    // Players Count
                    Text("عدد اللاعبين", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4).forEach { num ->
                            FilterChip(
                                selected = playersCount == num,
                                onClick = { playersCount = num },
                                label = { Text("$num لاعب${if (num > 1) "ين" else ""}") }
                            )
                        }
                    }

                    // Hourly Rate
                    Surface(
                        color = Color(0xFFF9FAFB),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("سعر الساعة:", fontSize = 12.sp, color = Color(0xFF6B7280))
                            Text(
                                text = "${Calculations.formatCurrency(hourlyRate)} / ساعة",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Session Type
                    Text("مدة الجلسة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                SessionType.HALF_HOUR to "نصف ساعة",
                                SessionType.ONE_HOUR to "ساعة",
                                SessionType.TWO_HOURS to "ساعتين"
                            ).forEach { (type, label) ->
                                FilterChip(
                                    selected = sessionType == type,
                                    onClick = { sessionType = type },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                SessionType.OPEN to "مفتوح",
                                SessionType.CUSTOM to "مخصص",
                                SessionType.BY_AMOUNT to "حسب المبلغ"
                            ).forEach { (type, label) ->
                                FilterChip(
                                    selected = sessionType == type,
                                    onClick = { sessionType = type },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Custom time input
                    if (sessionType == SessionType.CUSTOM) {
                        OutlinedTextField(
                            value = customMinutes,
                            onValueChange = { customMinutes = it },
                            label = { Text("الوقت بالدقائق") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    // By amount input
                    if (sessionType == SessionType.BY_AMOUNT) {
                        OutlinedTextField(
                            value = paidAmount,
                            onValueChange = { paidAmount = it },
                            label = { Text("المبلغ المدفوع (ل.س)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        val amount = paidAmount.toDoubleOrNull() ?: 0.0
                        val minutes = if (hourlyRate > 0) (amount / hourlyRate * 60).toInt() else 0
                        Text("الوقت المقابل: $minutes دقيقة", fontSize = 10.sp, color = Color(0xFF6B7280))
                    }

                    // Prepaid toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("مدفوع مسبقاً", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Switch(
                            checked = isPlayPrepaid,
                            onCheckedChange = { isPlayPrepaid = it }
                        )
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تراجع")
                    }
                    Button(
                        onClick = {
                            var durationMinutes = 60
                            when (sessionType) {
                                SessionType.HALF_HOUR -> durationMinutes = 30
                                SessionType.ONE_HOUR -> durationMinutes = 60
                                SessionType.TWO_HOURS -> durationMinutes = 120
                                SessionType.OPEN -> durationMinutes = -1
                                SessionType.CUSTOM -> durationMinutes = customMinutes.toIntOrNull() ?: 30
                                SessionType.BY_AMOUNT -> {
                                    val amount = paidAmount.toDoubleOrNull() ?: 1.0
                                    durationMinutes = ((amount / hourlyRate) * 60).toInt()
                                }
                            }
                            onStart(mapOf(
                                "customerName" to (customerName.ifBlank { "زبون مجهول" }),
                                "sessionType" to sessionType,
                                "selectedDurationMinutes" to durationMinutes,
                                "initialPlayersCount" to playersCount,
                                "isPlayPrepaid" to isPlayPrepaid
                            ))
                        },
                        modifier = Modifier.weight(2f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("بدء الجلسة الآن", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun EndDayDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean
) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("إنهاء الوردية", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("أدخل كلمة المرور لإنهاء اليوم المالي", fontSize = 12.sp, color = Color(0xFF6B7280))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("كلمة المرور") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (error.isNotEmpty()) {
                    Text(error, color = Color(0xFFE11D48), fontSize = 11.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = {
                            val success = onConfirm(password)
                            if (!success) {
                                error = if (password != "0000") "كلمة المرور غير صحيحة" else "تأكد من إغلاق كل الأجهزة"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
                    ) {
                        Text("إنهاء")
                    }
                }
            }
        }
    }
}
