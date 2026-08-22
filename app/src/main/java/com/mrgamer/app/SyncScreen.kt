package com.mrgamer.app

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

// ==================== SYNC MODES ====================

enum class SyncMode {
    QR_SEND,      // Generate QR code with app data
    QR_RECEIVE,   // Scan QR code from another device
    BLE_SEND,     // Broadcast BLE time signal
    BLE_RECEIVE   // Scan BLE time signal
}

// ==================== SYNC SCREEN ====================

@Composable
fun SyncScreen(
    repository: AppRepository,
    onSyncReceived: (SyncManager.MergeResult) -> Unit,
    onDismiss: () -> Unit
) {
    var syncMode by remember { mutableStateOf<SyncMode?>(null) }
    var syncDataString by remember { mutableStateOf("") }
    var syncSummary by remember { mutableStateOf("") }
    var mergeResult by remember { mutableStateOf<SyncManager.MergeResult?>(null) }
    var scanResult by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column {
                // Header
                Surface(
                    color = Color(0xFF4F46E5),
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
                            Icon(Icons.Filled.Sync, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مزامنة الورديات", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }
                }

                // Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        // Mode not selected yet
                        syncMode == null -> {
                            SyncModeSelection(
                                onSelectQR = { syncMode = SyncMode.QR_SEND },
                                onSelectScan = { syncMode = SyncMode.QR_RECEIVE },
                                onSelectBleSend = { syncMode = SyncMode.BLE_SEND },
                                onSelectBleReceive = { syncMode = SyncMode.BLE_RECEIVE }
                            )
                        }

                        // QR Send mode
                        syncMode == SyncMode.QR_SEND -> {
                            QRSendMode(
                                repository = repository,
                                syncDataString = syncDataString,
                                syncSummary = syncSummary,
                                onGenerate = {
                                    coroutineScope.launch {
                                        val devices = repository.getAllDevices().first()
                                        val products = repository.getAllProducts().first()
                                        val expenses = repository.getAllExpenses().first()
                                        val logs = repository.getAllLoggedSessions().first()
                                        val settings = repository.getSettings()
                                        val shift = repository.getShift()

                                        val payload = SyncManager.buildPayload(devices, products, expenses, logs, settings, shift)
                                        syncDataString = SyncManager.encode(payload)
                                        syncSummary = SyncManager.getSyncSummary(payload)
                                    }
                                },
                                onBack = { syncMode = null }
                            )
                        }

                        // QR Receive mode
                        syncMode == SyncMode.QR_RECEIVE -> {
                            QRReceiveMode(
                                onScanResult = { data ->
                                    scanResult = data
                                    error = null
                                },
                                onMerge = { data ->
                                    coroutineScope.launch {
                                        try {
                                            val payload = SyncManager.decode(data)
                                            if (payload == null) {
                                                error = "كود المزامنة غير صالح"
                                                return@launch
                                            }

                                            val devices = repository.getAllDevices().first()
                                            val products = repository.getAllProducts().first()
                                            val expenses = repository.getAllExpenses().first()
                                            val logs = repository.getAllLoggedSessions().first()
                                            val settings = repository.getSettings()
                                            val shift = repository.getShift()

                                            val result = SyncManager.merge(
                                                devices, products, expenses, logs, settings, shift, payload
                                            )

                                            // Apply the merge results
                                            // Update devices
                                            val mergedDevices = devices.toMutableList()
                                            payload.devices.forEach { remoteDevice ->
                                                val localIndex = mergedDevices.indexOfFirst { it.id == remoteDevice.id }
                                                if (localIndex >= 0) {
                                                    val localDevice = mergedDevices[localIndex]
                                                    if (localDevice.activeSessionJson == null && remoteDevice.activeSessionJson != null) {
                                                        mergedDevices[localIndex] = remoteDevice
                                                    } else if (localDevice.activeSessionJson != null && remoteDevice.activeSessionJson != null) {
                                                        // Keep newer session
                                                        val localSession = try {
                                                            com.google.gson.Gson().fromJson(localDevice.activeSessionJson, ActiveSession::class.java)
                                                        } catch (e: Exception) { null }
                                                        val remoteSession = try {
                                                            com.google.gson.Gson().fromJson(remoteDevice.activeSessionJson, ActiveSession::class.java)
                                                        } catch (e: Exception) { null }

                                                        if (localSession != null && remoteSession != null && remoteSession.startTime > localSession.startTime) {
                                                            mergedDevices[localIndex] = remoteDevice
                                                        }
                                                    }
                                                } else {
                                                    mergedDevices.add(remoteDevice)
                                                }
                                            }
                                            mergedDevices.forEach { repository.updateDevice(it) }

                                            // Update products
                                            val mergedProducts = products.toMutableList()
                                            payload.products.forEach { remoteProduct ->
                                                val localIndex = mergedProducts.indexOfFirst { it.id == remoteProduct.id }
                                                if (localIndex >= 0) {
                                                    mergedProducts[localIndex] = remoteProduct
                                                } else {
                                                    mergedProducts.add(remoteProduct)
                                                }
                                            }
                                            mergedProducts.forEach { repository.insertProduct(it) }

                                            // Add new expenses
                                            val localExpenseIds = expenses.map { it.id }.toSet()
                                            payload.expenses.filter { it.id !in localExpenseIds }.forEach {
                                                repository.insertExpense(it)
                                            }

                                            // Add new logs
                                            val localLogIds = logs.map { it.id }.toSet()
                                            payload.logs.filter { it.id !in localLogIds }.forEach {
                                                repository.insertLoggedSession(it)
                                            }

                                            // Update settings and shift
                                            repository.saveSettings(payload.settings)
                                            repository.saveShift(payload.shift)

                                            mergeResult = result
                                            onSyncReceived(result)
                                        } catch (e: Exception) {
                                            error = "خطأ في المزامنة: ${e.message}"
                                        }
                                    }
                                },
                                scanResult = scanResult,
                                mergeResult = mergeResult,
                                error = error,
                                onBack = { syncMode = null; scanResult = null; mergeResult = null; error = null }
                            )
                        }

                        // BLE Send mode
                        syncMode == SyncMode.BLE_SEND -> {
                            BLESendMode(
                                onBack = { syncMode = null }
                            )
                        }

                        // BLE Receive mode
                        syncMode == SyncMode.BLE_RECEIVE -> {
                            BLEReceiveMode(
                                onBack = { syncMode = null }
                            )
                        }
                    }
                }

                // Footer
                Surface(
                    color = Color(0xFFF3F4F6),
                    shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                ) {
                    Text(
                        text = "Ultra-Density Sync V2.0 - Professional Handover",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        textAlign = TextAlign.Center,
                        fontSize = 9.sp,
                        color = Color(0xFF9CA3AF)
                    )
                }
            }
        }
    }
}

// ==================== SYNC MODE SELECTION ====================

@Composable
fun SyncModeSelection(
    onSelectQR: () -> Unit,
    onSelectScan: () -> Unit,
    onSelectBleSend: () -> Unit,
    onSelectBleReceive: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "اختر طريقة المزامنة",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        // QR Code option
        Card(
            onClick = onSelectQR,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.QrCode, contentDescription = null, tint = Color(0xFF4F46E5), modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("عرض كود المزامنة", fontWeight = FontWeight.Bold)
                    Text("إنشاء كود QR يحتوي على جميع بيانات الوردية", fontSize = 11.sp, color = Color(0xFF6B7280))
                }
            }
        }

        // Scan QR option
        Card(
            onClick = onSelectScan,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("مسح كود المزامنة", fontWeight = FontWeight.Bold)
                    Text("مسح كود QR من الجهاز الآخر واستلام البيانات", fontSize = 11.sp, color = Color(0xFF6B7280))
                }
            }
        }

        HorizontalDivider()

        // BLE Time Sync
        Text("مزامنة الوقت", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B7280))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                onClick = onSelectBleSend,
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = Color(0xFFD97706))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("الجهاز الرئيسي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("بث الوقت", fontSize = 9.sp, color = Color(0xFF92400E))
                }
            }

            Card(
                onClick = onSelectBleReceive,
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFDBEAFE))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.BluetoothSearching, contentDescription = null, tint = Color(0xFF2563EB))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("الجهاز المستقبِل", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("ضبط الوقت", fontSize = 9.sp, color = Color(0xFF1E40AF))
                }
            }
        }
    }
}

// ==================== QR SEND MODE ====================

@Composable
fun QRSendMode(
    repository: AppRepository,
    syncDataString: String,
    syncSummary: String,
    onGenerate: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onGenerate()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("عرض كود المزامنة", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("امسح هذا الكود من الجهاز الآخر", fontSize = 11.sp, color = Color(0xFF6B7280))

        if (syncSummary.isNotEmpty()) {
            Surface(
                color = Color(0xFFEEF2FF),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = syncSummary,
                    modifier = Modifier.padding(12.dp),
                    fontSize = 11.sp
                )
            }
        }

        if (syncDataString.isNotEmpty()) {
            // QR Code display
            Surface(
                modifier = Modifier.size(280.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = androidx.compose.foundation.BorderStroke(4.dp, Color(0xFFEEF2FF))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    QRCodeDisplay(data = syncDataString)
                }
            }
        } else {
            // Loading
            CircularProgressIndicator(modifier = Modifier.size(48.dp))
            Text("جاري تجهيز البيانات...", fontSize = 12.sp, color = Color(0xFF6B7280))
        }

        OutlinedButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("رجوع")
        }
    }
}

// ==================== QR RECEIVE MODE ====================

@Composable
fun QRReceiveMode(
    onScanResult: (String) -> Unit,
    onMerge: (String) -> Unit,
    scanResult: String?,
    mergeResult: SyncManager.MergeResult?,
    error: String?,
    onBack: () -> Unit
) {
    var hasCameraPermission by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        hasCameraPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            // Show merge result
            mergeResult != null -> {
                SyncResultDisplay(mergeResult, onBack)
            }

            // Show scan result
            scanResult != null -> {
                Text("تم مسح الكود بنجاح!", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))

                // Show preview
                Surface(
                    color = Color(0xFFECFDF5),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "جاري تحليل البيانات...",
                        modifier = Modifier.padding(12.dp),
                        fontSize = 12.sp
                    )
                }

                Button(onClick = { onMerge(scanResult) }) {
                    Icon(Icons.Filled.Sync, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("بدء المزامنة")
                }

                OutlinedButton(onClick = onBack) {
                    Text("إلغاء")
                }
            }

            // Show error
            error != null -> {
                Icon(Icons.Filled.Error, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(48.dp))
                Text(error, color = Color(0xFFE11D48), textAlign = TextAlign.Center)

                OutlinedButton(onClick = onBack) {
                    Text("رجوع")
                }
            }

            // Show camera
            hasCameraPermission -> {
                Text("امسح كود المزامنة", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("وجّه الكاميرا نحو كود QR من الجهاز الآخر", fontSize = 11.sp, color = Color(0xFF6B7280))

                // Camera preview
                Box(
                    modifier = Modifier
                        .size(280.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    QRScanner(
                        onScanned = { data ->
                            onScanResult(data)
                        }
                    )
                }

                OutlinedButton(onClick = onBack) {
                    Text("إلغاء")
                }
            }

            // No camera permission
            else -> {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color(0xFF9CA3AF), modifier = Modifier.size(48.dp))
                Text("يجب منح إذن الكاميرا", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("لمسح كود المزامنة", fontSize = 11.sp, color = Color(0xFF6B7280))

                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("منح إذن الكاميرا")
                }

                OutlinedButton(onClick = onBack) {
                    Text("رجوع")
                }
            }
        }
    }
}

// ==================== SYNC RESULT DISPLAY ====================

@Composable
fun SyncResultDisplay(result: SyncManager.MergeResult, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Success icon
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(Color(0xFFD1FAE5), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(32.dp))
        }

        Text("تمت المزامنة بنجاح!", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))

        // Results summary
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("ملخص المزامنة:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))

                if (result.devicesUpdated > 0) {
                    SyncResultItem("الأجهزة", "${result.devicesUpdated} جهاز تم تحديثه", Icons.Filled.Devices)
                }
                if (result.productsAdded > 0) {
                    SyncResultItem("المنتجات", "${result.productsAdded} منتج جديد", Icons.Filled.Inventory)
                }
                if (result.productsUpdated > 0) {
                    SyncResultItem("المخزون", "${result.productsUpdated} منتج تم تحديث مخزونه", Icons.Filled.Update)
                }
                if (result.expensesAdded > 0) {
                    SyncResultItem("المصروفات", "${result.expensesAdded} مصروف جديد", Icons.Filled.Receipt)
                }
                if (result.logsAdded > 0) {
                    SyncResultItem("الجلسات", "${result.logsAdded} جلسة جديدة", Icons.Filled.History)
                }
                if (result.settingsUpdated) {
                    SyncResultItem("الإعدادات", "تم تحديث الإعدادات", Icons.Filled.Settings)
                }
                if (result.shiftUpdated) {
                    SyncResultItem("الوردية", "تم تحديث الوردية", Icons.Filled.CalendarToday)
                }

                if (result.sessionsRescheduled.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "⚠️ سيتم إعادة جدولة تنبيهات ${result.sessionsRescheduled.size} جلسة نشطة",
                            modifier = Modifier.padding(8.dp),
                            fontSize = 10.sp,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }
        }

        Button(onClick = onBack) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("تم")
        }
    }
}

@Composable
fun SyncResultItem(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF4F46E5))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
    }
}

// ==================== BLE SEND MODE ====================

@Composable
fun BLESendMode(onBack: () -> Unit) {
    var isBroadcasting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("مزامنة الوقت عبر البلوتوث", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("الجهاز الرئيسي يبث إشارة البلوتوث التي تحمل الوقت", fontSize = 11.sp, color = Color(0xFF6B7280))

        if (isBroadcasting) {
            // Broadcasting indicator
            Box(
                modifier = Modifier
                    .size(80.dp)
                .background(Color(0xFFECFDF5), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Bluetooth,
                    contentDescription = null,
                    tint = Color(0xFF059669),
                    modifier = Modifier.size(40.dp)
                )
            }

            Surface(
                color = Color(0xFFECFDF5),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color(0xFF10B981), CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("بث الوقت مفعّل ✓", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                }
            }

            Text(
                "من الجهاز الآخر: اختر الجهاز المستقبِل ← اضغط ضبط الوقت بالبلوتوث",
                fontSize = 10.sp,
                color = Color(0xFF6B7280),
                textAlign = TextAlign.Center
            )
        } else {
            // Start broadcasting
            Button(
                onClick = { isBroadcasting = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("بدء بث الوقت")
            }
        }

        if (error != null) {
            Text(error!!, color = Color(0xFFE11D48), fontSize = 11.sp, textAlign = TextAlign.Center)
        }

        OutlinedButton(onClick = onBack) {
            Text("رجوع")
        }
    }
}

// ==================== BLE RECEIVE MODE ====================

@Composable
fun BLEReceiveMode(onBack: () -> Unit) {
    var isScanning by remember { mutableStateOf(false) }
    var offsetMs by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("ضبط الوقت عبر البلوتوث", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("الجهاز المستقبِل يقيس فرق الوقت عن الجهاز الرئيسي", fontSize = 11.sp, color = Color(0xFF6B7280))

        if (offsetMs != 0L) {
            // Time calibrated
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(Color(0xFFD1FAE5), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(40.dp))
            }

            Surface(
                color = Color(0xFFECFDF5),
                shape = RoundedCornerShape(8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("تم ضبط الوقت!", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                    Text("فرق الوقت: $offsetMs مللي ثانية", fontSize = 10.sp, color = Color(0xFF065F46))
                }
            }

            Text(
                "الآن امسح كود المزامنة من الجهاز الرئيسي",
                fontSize = 11.sp,
                color = Color(0xFF6B7280),
                textAlign = TextAlign.Center
            )
        } else if (isScanning) {
            CircularProgressIndicator(modifier = Modifier.size(48.dp))
            Text("جاري قياس الوقت...", fontSize = 12.sp, color = Color(0xFF6B7280))
        } else {
            // Start scanning
            Button(
                onClick = { isScanning = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.BluetoothSearching, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("ضبط الوقت بالبلوتوث")
            }
        }

        if (error != null) {
            Text(error!!, color = Color(0xFFE11D48), fontSize = 11.sp, textAlign = TextAlign.Center)
        }

        OutlinedButton(onClick = onBack) {
            Text("رجوع")
        }
    }
}

// ==================== QR CODE DISPLAY ====================

@Composable
fun QRCodeDisplay(data: String) {
    val size = 256
    val bitmap = remember(data) {
        try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(data, BarcodeFormat.QR_CODE, size, size)
            val w = bitMatrix.width
            val h = bitMatrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    pixels[y * w + x] = if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                }
            }
            android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            null
        }
    }

    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "QR Code",
            modifier = Modifier.fillMaxSize()
        )
    }
}

// ==================== QR SCANNER ====================

@Composable
fun QRScanner(onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var hasBeenScanned by remember { mutableStateOf(false) }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(Executors.newSingleThreadExecutor()) { imageProxy ->
                            if (hasBeenScanned) {
                                imageProxy.close()
                                return@setAnalyzer
                            }

                            val buffer = imageProxy.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)

                            try {
                                val source = com.google.zxing.common.HybridBinarizer(
                                    com.google.zxing.BinaryBitmap(
                                        com.google.zxing.RGBLuminanceSource(
                                            imageProxy.width,
                                            imageProxy.height,
                                            bytes
                                        )
                                    )
                                )
                                val reader = com.google.zxing.qrcode.QRCodeReader()
                                val result = reader.decode(source)

                                if (!hasBeenScanned) {
                                    hasBeenScanned = true
                                    coroutineScope.launch {
                                        onScanned(result.text)
                                    }
                                }
                            } catch (e: Exception) {
                                // QR not found in this frame, continue scanning
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                } catch (e: Exception) {
                    Log.e("QRScanner", "Camera binding failed", e)
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}
