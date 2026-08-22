package com.mrgamer.app

import android.content.Context
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Professional sync manager for transferring data between devices.
 *
 * Features:
 * - QR Code based (works without network)
 * - Smart merge: only newer data is transferred, older data is preserved
 * - Efficient compression (GZIP + Base64)
 * - Supports all data: devices, products, expenses, logs, settings, shift
 */
object SyncManager {

    private val gson = Gson()

    // ==================== SYNC DATA STRUCTURES ====================

    data class SyncPayload(
        val version: Int = 2,
        val senderTime: Long = System.currentTimeMillis(),
        val shift: ShiftState,
        val devices: List<DeviceEntity>,
        val products: List<ProductEntity>,
        val expenses: List<ExpenseEntity>,
        val logs: List<LoggedSessionEntity>,
        val settings: AppSettings
    )

    data class MergeResult(
        val devicesUpdated: Int,
        val productsAdded: Int,
        val productsUpdated: Int,
        val expensesAdded: Int,
        val logsAdded: Int,
        val settingsUpdated: Boolean,
        val shiftUpdated: Boolean,
        val sessionsRescheduled: List<String> // device IDs that need alarm reschedule
    )

    // ==================== COMPRESSION ====================

    /**
     * Compress a string using GZIP + URI-safe Base64
     * This is much more efficient for Arabic text than standard Base64
     */
    fun compress(input: String): String {
        val bytes = input.toByteArray(Charsets.UTF_8)

        // GZIP compress
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gzip ->
            gzip.write(bytes)
        }
        val compressed = baos.toByteArray()

        // URI-safe Base64 encode
        val encoded = Base64.encodeToString(compressed, Base64.NO_WRAP or Base64.URL_SAFE)
        // Remove padding for QR efficiency
        return encoded.trimEnd('=')
    }

    /**
     * Decompress a URI-safe Base64 + GZIP string
     */
    fun decompress(input: String): String {
        // Restore padding
        var padded = input
        while (padded.length % 4 != 0) {
            padded += "="
        }

        // Base64 decode
        val compressed = Base64.decode(padded, Base64.NO_WRAP or Base64.URL_SAFE)

        // GZIP decompress
        return GZIPInputStream(compressed.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    // ==================== ENCODE / DECODE ====================

    /**
     * Encode sync payload to a string suitable for QR code
     * Format: "MG2:" + compressed JSON
     * The prefix helps identify the QR code format
     */
    fun encode(payload: SyncPayload): String {
        val json = gson.toJson(payload)
        val compressed = compress(json)
        return "MG2:$compressed"
    }

    /**
     * Decode a QR code string back to sync payload
     * Returns null if invalid
     */
    fun decode(data: String): SyncPayload? {
        return try {
            val json = when {
                data.startsWith("MG2:") -> decompress(data.removePrefix("MG2:"))
                else -> {
                    // Try legacy format (plain Base64)
                    try {
                        decompress(data)
                    } catch (e: Exception) {
                        data // Try as plain JSON
                    }
                }
            }
            gson.fromJson(json, SyncPayload::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // ==================== SMART MERGE ====================

    /**
     * Merge remote data into local data with smart conflict resolution.
     * Only newer data is transferred, older data is preserved.
     *
     * Rules:
     * - Devices: if remote has an active session and local is free, adopt remote session
     * - Products: update stock for existing, add new products
     * - Expenses: add new (deduplicate by id)
     * - Logs: add new (deduplicate by id)
     * - Settings: always update (sender is master)
     * - Shift: always update (sender is master)
     */
    fun merge(
        localDevices: List<DeviceEntity>,
        localProducts: List<ProductEntity>,
        localExpenses: List<ExpenseEntity>,
        localLogs: List<LoggedSessionEntity>,
        localSettings: AppSettings,
        localShift: ShiftState,
        remote: SyncPayload
    ): MergeResult {
        var devicesUpdated = 0
        var productsAdded = 0
        var productsUpdated = 0
        var expensesAdded = 0
        var logsAdded = 0
        val sessionsRescheduled = mutableListOf<String>()

        // 1. Merge Devices
        val mergedDevices = localDevices.toMutableList()
        remote.devices.forEach { remoteDevice ->
            val localIndex = mergedDevices.indexOfFirst { it.id == remoteDevice.id }
            if (localIndex >= 0) {
                val localDevice = mergedDevices[localIndex]
                val localSession = localDevice.activeSessionJson
                val remoteSession = remoteDevice.activeSessionJson

                // Smart device merge:
                // - If local has no session but remote does → adopt remote session
                // - If both have sessions → keep the one with newer startTime
                // - If remote has no session but local does → keep local (don't lose active session)
                if (localSession == null && remoteSession != null) {
                    // Local is free, adopt remote session
                    mergedDevices[localIndex] = remoteDevice
                    devicesUpdated++
                    sessionsRescheduled.add(remoteDevice.id)
                } else if (localSession != null && remoteSession != null) {
                    // Both have sessions - keep the newer one
                    val localSessionObj = try {
                        gson.fromJson(localSession, ActiveSession::class.java)
                    } catch (e: Exception) { null }
                    val remoteSessionObj = try {
                        gson.fromJson(remoteSession, ActiveSession::class.java)
                    } catch (e: Exception) { null }

                    if (localSessionObj != null && remoteSessionObj != null) {
                        val localStart = localSessionObj.startTime
                        val remoteStart = remoteSessionObj.startTime

                        // Remote is newer → adopt it
                        if (remoteStart > localStart) {
                            mergedDevices[localIndex] = remoteDevice
                            devicesUpdated++
                            sessionsRescheduled.add(remoteDevice.id)
                        }
                        // Otherwise keep local (don't roll back)
                    }
                }
                // If remote has no session but local does → keep local (don't lose active session)
            } else {
                // New device from remote → add it
                mergedDevices.add(remoteDevice)
                devicesUpdated++
                if (remoteDevice.activeSessionJson != null) {
                    sessionsRescheduled.add(remoteDevice.id)
                }
            }
        }

        // 2. Merge Products
        val mergedProducts = localProducts.toMutableList()
        remote.products.forEach { remoteProduct ->
            val localIndex = mergedProducts.indexOfFirst { it.id == remoteProduct.id }
            if (localIndex >= 0) {
                // Product exists locally → update stock (sender is authoritative for stock)
                val localProduct = mergedProducts[localIndex]
                if (localProduct.currentStock != remoteProduct.currentStock) {
                    mergedProducts[localIndex] = remoteProduct.copy(
                        // Keep local minStockThreshold if remote doesn't have it
                        minStockThreshold = if (remoteProduct.minStockThreshold > 0) remoteProduct.minStockThreshold else localProduct.minStockThreshold
                    )
                    productsUpdated++
                }
            } else {
                // New product → add it
                mergedProducts.add(remoteProduct)
                productsAdded++
            }
        }

        // 3. Merge Expenses (add new, deduplicate by id)
        val localExpenseIds = localExpenses.map { it.id }.toSet()
        val newExpenses = remote.expenses.filter { it.id !in localExpenseIds }
        val mergedExpenses = newExpenses + localExpenses
        expensesAdded = newExpenses.size

        // 4. Merge Logs (add new, deduplicate by id)
        val localLogIds = localLogs.map { it.id }.toSet()
        val newLogs = remote.logs.filter { it.id !in localLogIds }
        val mergedLogs = newLogs + localLogs
        logsAdded = newLogs.size

        // 5. Settings: always update (sender is master)
        val settingsUpdated = localSettings != remote.settings

        // 6. Shift: always update (sender is master)
        val shiftUpdated = localShift != remote.shift

        return MergeResult(
            devicesUpdated = devicesUpdated,
            productsAdded = productsAdded,
            productsUpdated = productsUpdated,
            expensesAdded = expensesAdded,
            logsAdded = logsAdded,
            settingsUpdated = settingsUpdated,
            shiftUpdated = shiftUpdated,
            sessionsRescheduled = sessionsRescheduled
        )
    }

    // ==================== BUILD SYNC SNAPSHOT ====================

    /**
     * Build a sync payload from current app state
     */
    fun buildPayload(
        devices: List<DeviceEntity>,
        products: List<ProductEntity>,
        expenses: List<ExpenseEntity>,
        logs: List<LoggedSessionEntity>,
        settings: AppSettings,
        shift: ShiftState
    ): SyncPayload {
        // Filter: only sync today's expenses and logs for efficiency
        val today = shift.currentDate
        val todayExpenses = expenses.filter { it.date == today }
        val todayLogs = logs.filter { it.shiftDate == today }

        return SyncPayload(
            senderTime = System.currentTimeMillis(),
            shift = shift,
            devices = devices,
            products = products,
            expenses = todayExpenses,
            logs = todayLogs,
            settings = settings
        )
    }

    /**
     * Get a human-readable summary of the sync data
     */
    fun getSyncSummary(payload: SyncPayload): String {
        val activeDevices = payload.devices.count { it.status != "available" }
        val totalProducts = payload.products.size
        val totalExpenses = payload.expenses.size
        val totalLogs = payload.logs.size

        return buildString {
            append("📊 ملخص المزامنة:\n")
            append("• الأجهزة النشطة: $activeDevices\n")
            append("• المنتجات: $totalProducts\n")
            append("• المصروفات: $totalExpenses\n")
            append("• الجلسات: $totalLogs\n")
            append("• الوردية: ${payload.shift.currentDate}\n")
            append("• الوقت: ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(payload.senderTime)}")
        }
    }
}
