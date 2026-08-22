package com.mrgamer.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSaveSettings: (AppSettings) -> Unit,
    repository: AppRepository? = null
) {
    var ps4Rate1_2 by remember { mutableStateOf(settings.ps4Rate1_2.toString()) }
    var ps4Rate3 by remember { mutableStateOf(settings.ps4Rate3.toString()) }
    var ps4Rate4 by remember { mutableStateOf(settings.ps4Rate4.toString()) }
    var pcRate1 by remember { mutableStateOf(settings.pcRate1.toString()) }
    var pcRate2 by remember { mutableStateOf(settings.pcRate2.toString()) }
    var pcRate3_4 by remember { mutableStateOf(settings.pcRate3_4.toString()) }

    var soundAlertName by remember { mutableStateOf(settings.soundAlertName) }
    var soundVolume by remember { mutableFloatStateOf(settings.soundVolume) }
    var darkMode by remember { mutableStateOf(settings.darkMode) }

    // Offers
    var ps4OffersEnabled by remember { mutableStateOf(settings.ps4OffersEnabled) }
    var ps4OffersStart by remember { mutableStateOf(settings.ps4OffersStart) }
    var ps4OffersEnd by remember { mutableStateOf(settings.ps4OffersEnd) }
    var ps4OffersRate1_2 by remember { mutableStateOf(settings.ps4OffersRate1_2.toString()) }
    var ps4OffersRate3 by remember { mutableStateOf(settings.ps4OffersRate3.toString()) }
    var ps4OffersRate4 by remember { mutableStateOf(settings.ps4OffersRate4.toString()) }

    var pcOffersEnabled by remember { mutableStateOf(settings.pcOffersEnabled) }
    var pcOffersStart by remember { mutableStateOf(settings.pcOffersStart) }
    var pcOffersEnd by remember { mutableStateOf(settings.pcOffersEnd) }
    var pcOffersRate1 by remember { mutableStateOf(settings.pcOffersRate1.toString()) }
    var pcOffersRate2 by remember { mutableStateOf(settings.pcOffersRate2.toString()) }
    var pcOffersRate3_4 by remember { mutableStateOf(settings.pcOffersRate3_4.toString()) }

    var saveSuccess by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Settings, contentDescription = null, tint = Color(0xFF4F46E5))
            Spacer(modifier = Modifier.width(8.dp))
            Text("إعدادات النظام وأسعار الصالة", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }

        // Pricing section
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("تسعيرة ساعات الألعاب", fontSize = 14.sp, fontWeight = FontWeight.Bold)

                Spacer(modifier = Modifier.height(12.dp))

                // PS4 rates
                Text("أجهزة البلايستيشن PS4", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                Spacer(modifier = Modifier.height(8.dp))

                SettingsInput("سعر الساعة (لاعب أو لاعبين)", ps4Rate1_2) { ps4Rate1_2 = it }
                SettingsInput("سعر الساعة (3 لاعبين)", ps4Rate3) { ps4Rate3 = it }
                SettingsInput("سعر الساعة (4 لاعبين)", ps4Rate4) { ps4Rate4 = it }

                Spacer(modifier = Modifier.height(16.dp))

                // PC rates
                Text("أجهزة الكومبيوتر PC", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D9488))
                Spacer(modifier = Modifier.height(8.dp))

                SettingsInput("سعر الساعة (لاعب واحد)", pcRate1) { pcRate1 = it }
                SettingsInput("سعر الساعة (لاعبين)", pcRate2) { pcRate2 = it }
                SettingsInput("سعر الساعة (3-4 لاعبين)", pcRate3_4) { pcRate3_4 = it }
            }
        }

        // Offers section
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("إعداد عروض الصالة وفترات الخصم", fontSize = 14.sp, fontWeight = FontWeight.Bold)

                Spacer(modifier = Modifier.height(12.dp))

                // PS4 Offers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("عروض البلايستيشن", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                    Switch(checked = ps4OffersEnabled, onCheckedChange = { ps4OffersEnabled = it })
                }

                if (ps4OffersEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsInput("من", ps4OffersStart, Modifier.weight(1f)) { ps4OffersStart = it }
                        SettingsInput("إلى", ps4OffersEnd, Modifier.weight(1f)) { ps4OffersEnd = it }
                    }
                    SettingsInput("سعر العرض (لاعب أو لاعبين)", ps4OffersRate1_2) { ps4OffersRate1_2 = it }
                    SettingsInput("سعر العرض (3 لاعبين)", ps4OffersRate3) { ps4OffersRate3 = it }
                    SettingsInput("سعر العرض (4 لاعبين)", ps4OffersRate4) { ps4OffersRate4 = it }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // PC Offers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("عروض الكومبيوتر", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D9488))
                    Switch(checked = pcOffersEnabled, onCheckedChange = { pcOffersEnabled = it })
                }

                if (pcOffersEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsInput("من", pcOffersStart, Modifier.weight(1f)) { pcOffersStart = it }
                        SettingsInput("إلى", pcOffersEnd, Modifier.weight(1f)) { pcOffersEnd = it }
                    }
                    SettingsInput("سعر العرض (لاعب واحد)", pcOffersRate1) { pcOffersRate1 = it }
                    SettingsInput("سعر العرض (لاعبين)", pcOffersRate2) { pcOffersRate2 = it }
                    SettingsInput("سعر العرض (3-4 لاعبين)", pcOffersRate3_4) { pcOffersRate3_4 = it }
                }
            }
        }

        // Sound section
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تنبيهات انتهاء وقت الجلسة", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Sound selector
                Text("نغمة التنبيه:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "retro_arcade" to "أركيد",
                        "high_pitch" to "حاد",
                        "soft_chime" to "هادئ",
                        "double_beep" to "ثنائي"
                    ).forEach { (name, label) ->
                        FilterChip(
                            selected = soundAlertName == name,
                            onClick = { soundAlertName = name },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Volume
                Text("مستوى الصوت: ${(soundVolume * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = soundVolume,
                    onValueChange = { soundVolume = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Dark Mode
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("الوضع الليلي", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("تغيير واجهات النظام إلى الألوان الداكنة", fontSize = 10.sp, color = Color(0xFF6B7280))
                    }
                }
                Switch(checked = darkMode, onCheckedChange = { darkMode = it })
            }
        }

        // Backup & Restore section
        if (repository != null) {
            BackupRestoreSection(context = context, repository = repository, coroutineScope = coroutineScope)
        }

        // Save button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (saveSuccess) {
                Text(
                    "تم الحفظ بنجاح!",
                    color = Color(0xFF059669),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = {
                    val newSettings = AppSettings(
                        ps4Rate1_2 = ps4Rate1_2.toDoubleOrNull() ?: 2.0,
                        ps4Rate3 = ps4Rate3.toDoubleOrNull() ?: 3.0,
                        ps4Rate4 = ps4Rate4.toDoubleOrNull() ?: 4.0,
                        pcRate1 = pcRate1.toDoubleOrNull() ?: 1.5,
                        pcRate2 = pcRate2.toDoubleOrNull() ?: 2.0,
                        pcRate3_4 = pcRate3_4.toDoubleOrNull() ?: 3.0,
                        soundAlertName = soundAlertName,
                        soundEnabled = true,
                        soundVolume = soundVolume,
                        ps4OffersEnabled = ps4OffersEnabled,
                        ps4OffersStart = ps4OffersStart,
                        ps4OffersEnd = ps4OffersEnd,
                        ps4OffersRate1_2 = ps4OffersRate1_2.toDoubleOrNull() ?: 1.5,
                        ps4OffersRate3 = ps4OffersRate3.toDoubleOrNull() ?: 2.5,
                        ps4OffersRate4 = ps4OffersRate4.toDoubleOrNull() ?: 3.5,
                        pcOffersEnabled = pcOffersEnabled,
                        pcOffersStart = pcOffersStart,
                        pcOffersEnd = pcOffersEnd,
                        pcOffersRate1 = pcOffersRate1.toDoubleOrNull() ?: 1.0,
                        pcOffersRate2 = pcOffersRate2.toDoubleOrNull() ?: 1.5,
                        pcOffersRate3_4 = pcOffersRate3_4.toDoubleOrNull() ?: 2.5,
                        darkMode = darkMode
                    )
                    onSaveSettings(newSettings)
                    saveSuccess = true
                },
                modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("حفظ")
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

// ==================== BACKUP & RESTORE SECTION ====================

@Composable
fun BackupRestoreSection(
    context: Context,
    repository: AppRepository,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreMode by remember { mutableStateOf("full") } // "full" or "merge"
    var pendingBackupUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingBackupSummary by remember { mutableStateOf<BackupManager.BackupFile?>(null) }

    // File picker for import
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val json = BackupManager.readBackupFromUri(context, uri)
            if (json != null) {
                val backup = BackupManager.parseBackup(json)
                if (backup != null) {
                    val error = BackupManager.validateBackup(backup)
                    if (error == null) {
                        pendingBackupUri = uri
                        pendingBackupSummary = backup
                        showRestoreDialog = true
                    } else {
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(context, "ملف النسخة الاحتياطية غير صالح", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(context, "تعذر قراءة الملف", Toast.LENGTH_LONG).show()
            }
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("النسخ الاحتياطي والاستعادة", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "احفظ نسخة من بيانات التطبيق أو استعدها من ملف سابق",
                fontSize = 10.sp,
                color = Color(0xFF6B7280)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Export button
            Button(
                onClick = {
                    coroutineScope.launch {
                        try {
                            val devices = repository.getAllDevices().first()
                            val products = repository.getAllProducts().first()
                            val expenses = repository.getAllExpenses().first()
                            val logs = repository.getAllLoggedSessions().first()
                            val settings = repository.getSettings()
                            val shift = repository.getShift()

                            val backup = BackupManager.buildBackup(devices, products, expenses, logs, settings, shift)
                            val file = BackupManager.createBackupFile(context, backup)
                            val intent = BackupManager.buildShareIntent(context, file)
                            context.startActivity(Intent.createChooser(intent, "مشاركة النسخة الاحتياطية"))
                            Toast.makeText(context, "تم إنشاء النسخة الاحتياطية بنجاح", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "خطأ في إنشاء النسخة: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
            ) {
                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("نسخ احتياطي")
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Import button
            OutlinedButton(
                onClick = {
                    filePickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("استعادة من ملف")
            }
        }
    }

    // Restore mode dialog
    if (showRestoreDialog && pendingBackupSummary != null) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false; pendingBackupUri = null; pendingBackupSummary = null },
            title = {
                Text("استعادة البيانات")
            },
            text = {
                Column {
                    Text(BackupManager.getBackupSummary(pendingBackupSummary!!), fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("اختر طريقة الاستعادة:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

                    // Full restore option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = restoreMode == "full",
                            onClick = { restoreMode = "full" }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("استعادة كاملة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("replaceAll-existing-data", fontSize = 9.sp, color = Color(0xFF6B7280))
                        }
                    }

                    // Merge restore option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = restoreMode == "merge",
                            onClick = { restoreMode = "merge" }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("دمج مع البيانات الحالية", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("البيانات القديمة تبقى والجديدة تضاف فقط", fontSize = 9.sp, color = Color(0xFF6B7280))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val backup = pendingBackupSummary ?: return@Button
                        coroutineScope.launch {
                            val result = if (restoreMode == "full") {
                                BackupManager.fullRestore(repository, backup)
                            } else {
                                val devices = repository.getAllDevices().first()
                                val products = repository.getAllProducts().first()
                                val expenses = repository.getAllExpenses().first()
                                val logs = repository.getAllLoggedSessions().first()
                                BackupManager.mergeRestore(repository, backup, devices, products, expenses, logs)
                            }

                            val msg = if (result.success) {
                                "${result.message}\n"
                                + "الأجهزة: ${result.devicesRestored} | المنتجات: ${result.productsRestored}\n"
                                + "المصروفات: ${result.expensesRestored} | الجلسات: ${result.logsRestored}"
                            } else {
                                result.message
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            showRestoreDialog = false
                            pendingBackupUri = null
                            pendingBackupSummary = null
                        }
                    }
                ) {
                    Text("استعادة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false; pendingBackupUri = null; pendingBackupSummary = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
fun SettingsInput(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 10.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp)
    )
}
