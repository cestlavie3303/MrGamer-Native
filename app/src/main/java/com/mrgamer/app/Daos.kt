package com.mrgamer.app

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// ==================== DEVICE DAO ====================

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY id")
    fun getAllDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE id = :id")
    suspend fun getDeviceById(id: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevices(devices: List<DeviceEntity>)

    @Update
    suspend fun updateDevice(device: DeviceEntity)

    @Query("DELETE FROM devices WHERE id = :id")
    suspend fun deleteDevice(id: String)

    @Query("DELETE FROM devices")
    suspend fun deleteAllDevices()
}

// ==================== PRODUCT DAO ====================

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY name")
    fun getAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getProductById(id: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductEntity>)

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProduct(id: String)

    @Query("DELETE FROM products")
    suspend fun deleteAllProducts()
}

// ==================== EXPENSE DAO ====================

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE date = :date ORDER BY timestamp DESC")
    fun getExpensesByDate(date: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE date BETWEEN :startDate AND :endDate ORDER BY timestamp DESC")
    fun getExpensesBetweenDates(startDate: String, endDate: String): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: String)
}

// ==================== LOGGED SESSION DAO ====================

@Dao
interface LoggedSessionDao {
    @Query("SELECT * FROM logged_sessions ORDER BY endTime DESC")
    fun getAllLoggedSessions(): Flow<List<LoggedSessionEntity>>

    @Query("SELECT * FROM logged_sessions WHERE shiftDate = :date ORDER BY endTime DESC")
    fun getLoggedSessionsByDate(date: String): Flow<List<LoggedSessionEntity>>

    @Query("SELECT * FROM logged_sessions WHERE shiftDate BETWEEN :startDate AND :endDate ORDER BY endTime DESC")
    fun getLoggedSessionsBetweenDates(startDate: String, endDate: String): Flow<List<LoggedSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedSession(session: LoggedSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedSessions(sessions: List<LoggedSessionEntity>)

    @Update
    suspend fun updateLoggedSession(session: LoggedSessionEntity)

    @Query("DELETE FROM logged_sessions WHERE id = :id")
    suspend fun deleteLoggedSession(id: String)

    @Query("DELETE FROM logged_sessions")
    suspend fun deleteAllLoggedSessions()
}
