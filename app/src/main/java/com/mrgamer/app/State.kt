package com.mrgamer.app

import androidx.compose.runtime.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Composable
fun rememberSettings(repository: AppRepository): State<AppSettings> {
    val settingsState = remember { mutableStateOf(repository.getSettings()) }
    return settingsState
}

@Composable
fun rememberShift(repository: AppRepository): State<ShiftState> {
    val shiftState = remember { mutableStateOf(repository.getShift()) }
    return shiftState
}

/**
 * ViewModel-like state holder for the main app
 */
class MrGamerState(private val repository: AppRepository) {
    private val _devices = MutableStateFlow<List<DeviceEntity>>(emptyList())
    val devices: StateFlow<List<DeviceEntity>> = _devices.asStateFlow()

    private val _products = MutableStateFlow<List<ProductEntity>>(emptyList())
    val products: StateFlow<List<ProductEntity>> = _products.asStateFlow()

    private val _expenses = MutableStateFlow<List<ExpenseEntity>>(emptyList())
    val expenses: StateFlow<List<ExpenseEntity>> = _expenses.asStateFlow()

    private val _logs = MutableStateFlow<List<LoggedSessionEntity>>(emptyList())
    val logs: StateFlow<List<LoggedSessionEntity>> = _logs.asStateFlow()

    private val _settings = MutableStateFlow(repository.getSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _shift = MutableStateFlow(repository.getShift())
    val shift: StateFlow<ShiftState> = _shift.asStateFlow()

    private val _activeTab = MutableStateFlow("dashboard")
    val activeTab: StateFlow<String> = _activeTab.asStateFlow()

    private val _currentTimeStr = MutableStateFlow("00:00:00 ص")
    val currentTimeStr: StateFlow<String> = _currentTimeStr.asStateFlow()

    init {
        loadAllData()
    }

    private fun loadAllData() {
        // Load settings and shift
        _settings.value = repository.getSettings()
        _shift.value = repository.getShift()
    }

    fun setActiveTab(tab: String) {
        _activeTab.value = tab
    }

    fun saveSettings(settings: AppSettings) {
        repository.saveSettings(settings)
        _settings.value = settings
    }

    fun saveShift(shift: ShiftState) {
        repository.saveShift(shift)
        _shift.value = shift
    }

    fun endDay(password: String): Boolean {
        if (password != "0000") return false

        // Check if any devices are busy
        val activeDevices = _devices.value.filter { it.status != "available" }
        if (activeDevices.isNotEmpty()) return false

        // Increment shift date
        val shift = _shift.value
        val parts = shift.currentDate.split("-")
        if (parts.size != 3) return false

        val calendar = java.util.Calendar.getInstance()
        calendar.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
        calendar.add(java.util.Calendar.DAY_OF_MONTH, 1)

        val newDate = String.format(
            java.util.Locale.US, "%04d-%02d-%02d",
            calendar.get(java.util.Calendar.YEAR),
            calendar.get(java.util.Calendar.MONTH) + 1,
            calendar.get(java.util.Calendar.DAY_OF_MONTH)
        )

        val newShift = ShiftState(currentDate = newDate, isOpen = true)
        saveShift(newShift)

        return true
    }

    companion object {
        @Composable
        fun create(repository: AppRepository): MrGamerState {
            val state = remember { MrGamerState(repository) }
            LaunchedEffect(Unit) {
                // Collect devices
                launch {
                    repository.getAllDevices().collect { devices ->
                        state._devices.value = devices
                    }
                }
                // Collect products
                launch {
                    repository.getAllProducts().collect { products ->
                        state._products.value = products
                    }
                }
                // Collect expenses
                launch {
                    repository.getAllExpenses().collect { expenses ->
                        state._expenses.value = expenses
                    }
                }
                // Collect logs
                launch {
                    repository.getAllLoggedSessions().collect { logs ->
                        state._logs.value = logs
                    }
                }
            }
            return state
        }
    }
}
