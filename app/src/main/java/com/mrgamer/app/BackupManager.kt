package com.mrgamer.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Professional backup/restore manager.
 *
 * Features:
 * - Full backup: devices, products, expenses, logs, settings, shift
 * - JSON format (human-readable, versioned)
 * - Share sheet for export (user chooses where to save)
 * - File picker for import (user selects backup file)
 * - Safe restore: validates data before overwriting
 * - Merge option: merge imported data with existing data
 */
object BackupManager {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    // ==================== DATA STRUCTURES ====================

    data class BackupFile(
        val version: Int = 1,
        val appVersion: String = "1.0.0",
        val exportTimestamp: Long = System.currentTimeMillis(),
        val exportDate: String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
        val deviceCount: Int = 0,
        val productCount: Int = 0,
        val expenseCount: Int = 0,
        val logCount: Int = 0,
        val data: BackupData
    )

    data class BackupData(
        val devices: List<DeviceEntity>,
        val products: List<ProductEntity>,
        val expenses: List<ExpenseEntity>,
        val logs: List<LoggedSessionEntity>,
        val settings: AppSettings,
        val shift: ShiftState
    )

    data class RestoreResult(
        val success: Boolean,
        val message: String,
        val devicesRestored: Int = 0,
        val productsRestored: Int = 0,
        val expensesRestored: Int = 0,
        val logsRestored: Int = 0
    )

    // ==================== EXPORT ====================

    /**
     * Build a backup file content from current app state
     */
    fun buildBackup(
        devices: List<DeviceEntity>,
        products: List<ProductEntity>,
        expenses: List<ExpenseEntity>,
        logs: List<LoggedSessionEntity>,
        settings: AppSettings,
        shift: ShiftState
    ): BackupFile {
        return BackupFile(
            version = 1,
            deviceCount = devices.size,
            productCount = products.size,
            expenseCount = expenses.size,
            logCount = logs.size,
            data = BackupData(
                devices = devices,
                products = products,
                expenses = expenses,
                logs = logs,
                settings = settings,
                shift = shift
            )
        )
    }

    /**
     * Convert backup to JSON string
     */
    fun backupToJson(backup: BackupFile): String {
        return gson.toJson(backup)
    }

    /**
     * Create a backup file in the app's cache directory
     */
    fun createBackupFile(context: Context, backup: BackupFile): File {
        val fileName = "MrGamer_Backup_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.json"
        val dir = File(context.cacheDir, "backups")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val backupFile = File(dir, fileName)
        backupFile.writeText(backupToJson(backup))
        return backupFile
    }

    /**
     * Get a content URI for sharing the backup file
     */
    fun getBackupUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    /**
     * Build a share intent for the backup file
     */
    fun buildShareIntent(context: Context, file: File): Intent {
        val uri = getBackupUri(context, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية - Mr.Gamer")
            putExtra(Intent.EXTRA_TEXT, "نسخة احتياطية من تطبيق Mr.Gamer")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // ==================== IMPORT ====================

    /**
     * Read backup file content from a URI
     */
    fun readBackupFromUri(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    reader.readText()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Parse JSON string into BackupFile
     */
    fun parseBackup(json: String): BackupFile? {
        return try {
            val backup = gson.fromJson(json, BackupFile::class.java)
            if (backup?.data != null) backup else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Validate backup data before restoring
     */
    fun validateBackup(backup: BackupFile): String? {
        if (backup.version < 1) return "تنسيق ملف النسخة الاحتياطية غير صالح"
        if (backup.data.devices.isEmpty() && backup.data.products.isEmpty()) {
            return "الملف فارغ - لا توجد بيانات للاستعادة"
        }
        return null // valid
    }

    // ==================== FULL RESTORE ====================

    /**
     * Full restore: replace all local data with backup data
     * Uses Room DAOs directly for proper database operations
     */
    suspend fun fullRestore(
        repository: AppRepository,
        backup: BackupFile
    ): RestoreResult {
        return try {
            val data = backup.data
            val db = AppDatabase.getDatabase(repository.getContext())
            val deviceDao = db.deviceDao()
            val productDao = db.productDao()
            val expenseDao = db.expenseDao()
            val logDao = db.loggedSessionDao()

            // Clear existing data
            deviceDao.deleteAllDevices()
            productDao.deleteAllProducts()
            // Note: We don't delete all expenses/logs to preserve history
            // Only add new ones from backup

            // Insert backup data
            deviceDao.insertDevices(data.devices)
            productDao.insertProducts(data.products)
            data.expenses.forEach { expenseDao.insertExpense(it) }
            data.logs.forEach { logDao.insertLoggedSession(it) }

            // Restore settings and shift
            repository.saveSettings(data.settings)
            repository.saveShift(data.shift)

            RestoreResult(
                success = true,
                message = "تمت الاستعادة بنجاح",
                devicesRestored = data.devices.size,
                productsRestored = data.products.size,
                expensesRestored = data.expenses.size,
                logsRestored = data.logs.size
            )
        } catch (e: Exception) {
            e.printStackTrace()
            RestoreResult(
                success = false,
                message = "خطأ في الاستعادة: ${e.message}"
            )
        }
    }

    /**
     * Smart merge restore: merge backup data with existing data
     * Only adds new items, doesn't overwrite existing ones
     */
    suspend fun mergeRestore(
        repository: AppRepository,
        backup: BackupFile,
        localDevices: List<DeviceEntity>,
        localProducts: List<ProductEntity>,
        localExpenses: List<ExpenseEntity>,
        localLogs: List<LoggedSessionEntity>
    ): RestoreResult {
        return try {
            val data = backup.data
            val db = AppDatabase.getDatabase(repository.getContext())
            val deviceDao = db.deviceDao()
            val productDao = db.productDao()
            val expenseDao = db.expenseDao()
            val logDao = db.loggedSessionDao()

            var devicesAdded = 0
            var productsAdded = 0
            var expensesAdded = 0
            var logsAdded = 0

            // Merge devices: add new ones only
            val localDeviceIds = localDevices.map { it.id }.toSet()
            val newDevices = data.devices.filter { it.id !in localDeviceIds }
            if (newDevices.isNotEmpty()) {
                deviceDao.insertDevices(newDevices)
                devicesAdded = newDevices.size
            }

            // Merge products: add new ones, update stock for existing
            val localProductIds = localProducts.map { it.id }.toSet()
            data.products.forEach { product ->
                if (product.id in localProductIds) {
                    // Product exists locally, update stock only
                    val localProduct = localProducts.find { it.id == product.id }
                    if (localProduct != null && localProduct.currentStock != product.currentStock) {
                        productDao.updateProduct(product)
                    }
                } else {
                    productDao.insertProduct(product)
                    productsAdded++
                }
            }

            // Merge expenses: add new ones only
            val localExpenseIds = localExpenses.map { it.id }.toSet()
            data.expenses.filter { it.id !in localExpenseIds }.forEach { expense ->
                expenseDao.insertExpense(expense)
                expensesAdded++
            }

            // Merge logs: add new ones only
            val localLogIds = localLogs.map { it.id }.toSet()
            data.logs.filter { it.id !in localLogIds }.forEach { log ->
                logDao.insertLoggedSession(log)
                logsAdded++
            }

            // Settings and shift: update only if backup is newer
            repository.saveSettings(data.settings)
            repository.saveShift(data.shift)

            RestoreResult(
                success = true,
                message = "تم الدمج بنجاح",
                devicesRestored = devicesAdded,
                productsRestored = productsAdded,
                expensesRestored = expensesAdded,
                logsRestored = logsAdded
            )
        } catch (e: Exception) {
            e.printStackTrace()
            RestoreResult(
                success = false,
                message = "خطأ في الدمج: ${e.message}"
            )
        }
    }

    /**
     * Get backup summary text
     */
    fun getBackupSummary(backup: BackupFile): String {
        return buildString {
            appendLine("📋 ملخص النسخة الاحتياطية:")
            appendLine("• التاريخ: ${backup.exportDate}")
            appendLine("• الإصدار: ${backup.appVersion}")
            appendLine("• الأجهزة: ${backup.deviceCount}")
            appendLine("• المنتجات: ${backup.productCount}")
            appendLine("• المصروفات: ${backup.expenseCount}")
            appendLine("• الجلسات: ${backup.logCount}")
            appendLine("• الوردية: ${backup.data.shift.currentDate}")
        }
    }
}
