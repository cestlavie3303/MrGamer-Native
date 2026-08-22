package com.mrgamer.app

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class AppRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val deviceDao = db.deviceDao()
    private val productDao = db.productDao()
    private val expenseDao = db.expenseDao()
    private val loggedSessionDao = db.loggedSessionDao()
    private val gson = Gson()
    private val prefs: SharedPreferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    fun getContext(): Context = context

    // ==================== DEVICES ====================

    fun getAllDevices(): Flow<List<DeviceEntity>> = deviceDao.getAllDevices()

    suspend fun getDeviceById(id: String): DeviceEntity? = deviceDao.getDeviceById(id)

    suspend fun initializeDefaultDevices() {
        val existing = deviceDao.getAllDevices().first()
        if (existing.isEmpty()) {
            val defaults = listOf(
                DeviceEntity("PS4-1", "بلايستيشن 1", DeviceType.PLAYSTATION),
                DeviceEntity("PS4-2", "بلايستيشن 2", DeviceType.PLAYSTATION),
                DeviceEntity("PS4-3", "بلايستيشن 3", DeviceType.PLAYSTATION),
                DeviceEntity("PS4-4", "بلايستيشن 4", DeviceType.PLAYSTATION),
                DeviceEntity("PC-1", "كومبيوتر 1", DeviceType.PC),
                DeviceEntity("PC-2", "كومبيوتر 2", DeviceType.PC),
                DeviceEntity("PC-3", "كومبيوتر 3", DeviceType.PC),
                DeviceEntity("PC-4", "كومبيوتر 4", DeviceType.PC)
            )
            deviceDao.insertDevices(defaults)
        }
    }

    suspend fun updateDevice(device: DeviceEntity) {
        deviceDao.updateDevice(device)
    }

    suspend fun updateDeviceSession(deviceId: String, session: ActiveSession?, status: String) {
        val device = deviceDao.getDeviceById(deviceId) ?: return
        deviceDao.updateDevice(device.copy(
            status = status,
            activeSessionJson = session?.let { gson.toJson(it) }
        ))
    }

    // ==================== PRODUCTS ====================

    fun getAllProducts(): Flow<List<ProductEntity>> = productDao.getAllProducts()

    suspend fun getProductById(id: String): ProductEntity? = productDao.getProductById(id)

    suspend fun insertProduct(product: ProductEntity) {
        productDao.insertProduct(product)
    }

    suspend fun updateProduct(product: ProductEntity) {
        productDao.updateProduct(product)
    }

    suspend fun deleteProduct(id: String) {
        productDao.deleteProduct(id)
    }

    // ==================== EXPENSES ====================

    fun getAllExpenses(): Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()

    suspend fun insertExpense(expense: ExpenseEntity) {
        expenseDao.insertExpense(expense)
    }

    // ==================== LOGS ====================

    fun getAllLoggedSessions(): Flow<List<LoggedSessionEntity>> = loggedSessionDao.getAllLoggedSessions()

    suspend fun insertLoggedSession(session: LoggedSessionEntity) {
        loggedSessionDao.insertLoggedSession(session)
    }

    // ==================== SETTINGS ====================

    fun getSettings(): AppSettings {
        val json = prefs.getString("settings", null)
        return if (json != null) {
            gson.fromJson(json, AppSettings::class.java)
        } else {
            AppSettings()
        }
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString("settings", gson.toJson(settings)).apply()
    }

    fun getShift(): ShiftState {
        val json = prefs.getString("shift", null)
        return if (json != null) {
            gson.fromJson(json, ShiftState::class.java)
        } else {
            ShiftState(currentDate = Calculations.getLocalDateString(), isOpen = true)
        }
    }

    fun saveShift(shift: ShiftState) {
        prefs.edit().putString("shift", gson.toJson(shift)).apply()
    }

    // ==================== SYNC ====================

    suspend fun getSyncSnapshot(): SyncSnapshot {
        val shift = getShift()
        val devices = deviceDao.getAllDevices().first()
        val products = productDao.getAllProducts().first()
        val expenses = expenseDao.getAllExpenses().first()
        val logs = loggedSessionDao.getAllLoggedSessions().first()

        return SyncSnapshot(
            shift = shift,
            devices = devices,
            products = products,
            expenses = expenses,
            logs = logs,
            deviceTime = System.currentTimeMillis()
        )
    }

    suspend fun mergeSyncData(remote: SyncSnapshot) {
        // Merge shift
        saveShift(remote.shift)

        // Merge devices
        val localDevices = deviceDao.getAllDevices().first()
        remote.devices.forEach { remoteDevice ->
            val localDevice = localDevices.find { it.id == remoteDevice.id }
            if (localDevice != null) {
                // Device exists locally
                if (localDevice.activeSessionJson == null && remoteDevice.activeSessionJson != null) {
                    // Local device is free, adopt remote session
                    deviceDao.updateDevice(remoteDevice)
                }
                // Otherwise keep the more advanced local session
            } else {
                // New device from remote
                deviceDao.insertDevice(remoteDevice)
            }
        }

        // Merge products
        val localProducts = productDao.getAllProducts().first()
        remote.products.forEach { remoteProduct ->
            val localProduct = localProducts.find { it.id == remoteProduct.id }
            if (localProduct != null) {
                productDao.updateProduct(remoteProduct)
            } else {
                productDao.insertProduct(remoteProduct)
            }
        }

        // Merge logs (add new, deduplicate by id)
        val localLogs = loggedSessionDao.getAllLoggedSessions().first()
        val localLogIds = localLogs.map { it.id }.toSet()
        remote.logs.filter { it.id !in localLogIds }.forEach { log ->
            loggedSessionDao.insertLoggedSession(log)
        }
    }
}
