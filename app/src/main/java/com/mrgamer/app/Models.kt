package com.mrgamer.app

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

// ==================== ENUMS ====================

enum class DeviceType(val value: String) {
    PLAYSTATION("PS4"),
    PC("PC")
}

enum class SessionType(val value: String) {
    HALF_HOUR("0.5_HOUR"),
    ONE_HOUR("1_HOUR"),
    TWO_HOURS("2_HOURS"),
    OPEN("OPEN"),
    CUSTOM("CUSTOM"),
    BY_AMOUNT("BY_AMOUNT")
}

enum class ExpenseCategory(val value: String) {
    FAWATEER("fawateer"),
    PURCHASES("purchases"),
    RENT("rent"),
    MAINTENANCE("maintenance"),
    OTHER("other")
}

// ==================== DATA CLASSES ====================

data class PlaySegment(
    val playersCount: Int = 1,
    val ratePerHour: Double = 0.0,
    val accumulatedMs: Long = 0L
)

data class SessionProduct(
    val productId: String = "",
    val name: String = "",
    val quantity: Int = 0,
    val sellPrice: Double = 0.0,
    val buyPrice: Double = 0.0,
    val addedTime: Long = System.currentTimeMillis(),
    val isPrepaid: Boolean = false
)

data class ActiveSession(
    val deviceId: String = "",
    val customerName: String = "",
    val sessionType: SessionType = SessionType.ONE_HOUR,
    val selectedDurationMinutes: Int = 60,
    val targetAmount: Double = 0.0,
    val isPlayPrepaid: Boolean = false,
    val isProductsPrepaid: Boolean = false,
    val segments: List<PlaySegment> = emptyList(),
    val addedProducts: List<SessionProduct> = emptyList(),
    val startTime: Long = System.currentTimeMillis(),
    val endTime: Long = 0L,
    val isPaused: Boolean = false,
    val lastTickTimestamp: Long = System.currentTimeMillis()
)

// ==================== ROOM ENTITIES ====================

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: DeviceType,
    val status: String = "available", // "available", "active", "paused"
    val activeSessionJson: String? = null // JSON serialized ActiveSession
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val buyPrice: Double,
    val sellPrice: Double,
    val currentStock: Int,
    val minStockThreshold: Int
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val category: ExpenseCategory,
    val description: String,
    val amount: Double,
    val date: String, // YYYY-MM-DD
    val timestamp: Long
)

@Entity(tableName = "logged_sessions")
data class LoggedSessionEntity(
    @PrimaryKey val id: String,
    val deviceId: String,
    val deviceName: String,
    val deviceType: DeviceType,
    val customerName: String,
    val startTime: Long,
    val endTime: Long,
    val totalDurationMinutes: Double,
    val playCost: Double,
    val isPlayPrepaid: Boolean,
    val isProductsPrepaid: Boolean,
    val productsCost: Double,
    val grandTotal: Double,
    val playersHistoryJson: String, // JSON serialized List<PlayerSegmentSummary>
    val productsJson: String, // JSON serialized List<LogProduct>
    val shiftDate: String
)

data class PlayerSegmentSummary(
    val playersCount: Int,
    val minutes: Double,
    val cost: Double
)

data class LogProduct(
    val productId: String,
    val name: String,
    val quantity: Int,
    val sellPrice: Double,
    val isPrepaid: Boolean
)

// ==================== SETTINGS ====================

data class AppSettings(
    val ps4Rate1_2: Double = 2.0,
    val ps4Rate3: Double = 3.0,
    val ps4Rate4: Double = 4.0,
    val pcRate1: Double = 1.5,
    val pcRate2: Double = 2.0,
    val pcRate3_4: Double = 3.0,
    val soundAlertName: String = "retro_arcade",
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.8f,
    val ps4OffersEnabled: Boolean = false,
    val ps4OffersStart: String = "12:00",
    val ps4OffersEnd: String = "17:00",
    val ps4OffersRate1_2: Double = 1.5,
    val ps4OffersRate3: Double = 2.5,
    val ps4OffersRate4: Double = 3.5,
    val pcOffersEnabled: Boolean = false,
    val pcOffersStart: String = "12:00",
    val pcOffersEnd: String = "17:00",
    val pcOffersRate1: Double = 1.0,
    val pcOffersRate2: Double = 1.5,
    val pcOffersRate3_4: Double = 2.5,
    val darkMode: Boolean = false
)

data class ShiftState(
    val currentDate: String = "",
    val isOpen: Boolean = true
)

// ==================== SYNC ====================

data class SyncSnapshot(
    val shift: ShiftState,
    val devices: List<DeviceEntity>,
    val products: List<ProductEntity>,
    val expenses: List<ExpenseEntity>,
    val logs: List<LoggedSessionEntity>,
    val deviceTime: Long
)

// ==================== CONVERTERS ====================

class Converters {
    private val gson = Gson()

    @TypeConverter
    fun fromDeviceType(value: DeviceType): String = value.value

    @TypeConverter
    fun toDeviceType(value: String): DeviceType = DeviceType.entries.find { it.value == value } ?: DeviceType.PLAYSTATION

    @TypeConverter
    fun fromExpenseCategory(value: ExpenseCategory): String = value.value

    @TypeConverter
    fun toExpenseCategory(value: String): ExpenseCategory = ExpenseCategory.entries.find { it.value == value } ?: ExpenseCategory.OTHER

    @TypeConverter
    fun fromActiveSession(value: ActiveSession?): String? = value?.let { gson.toJson(it) }

    @TypeConverter
    fun toActiveSession(value: String?): ActiveSession? = value?.let {
        val type = object : TypeToken<ActiveSession>() {}.type
        gson.fromJson(it, type)
    }

    @TypeConverter
    fun fromPlayerSegmentSummaryList(value: List<PlayerSegmentSummary>): String = gson.toJson(value)

    @TypeConverter
    fun toPlayerSegmentSummaryList(value: String): List<PlayerSegmentSummary> {
        val type = object : TypeToken<List<PlayerSegmentSummary>>() {}.type
        return gson.fromJson(value, type)
    }

    @TypeConverter
    fun fromLogProductList(value: List<LogProduct>): String = gson.toJson(value)

    @TypeConverter
    fun toLogProductList(value: String): List<LogProduct> {
        val type = object : TypeToken<List<LogProduct>>() {}.type
        return gson.fromJson(value, type)
    }
}
