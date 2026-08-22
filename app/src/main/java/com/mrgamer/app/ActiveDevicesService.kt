package com.mrgamer.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject

class ActiveDevicesService : Service() {

    companion object {
        const val CHANNEL_ID = "active_devices_notification_channel"
        const val ACTION_UPDATE = "com.mrgamer.app.UPDATE_DEVICES"
        const val ACTION_STOP = "com.mrgamer.app.STOP_SERVICE"
        const val EXTRA_DEVICES_JSON = "devices_json"
        const val PREFS_NAME = "active_devices_prefs"
        const val PREFS_DEVICES_JSON = "devices_json"
        private const val NOTIFICATION_ID = 1001
    }

    private val handler = Handler(Looper.getMainLooper())
    private var activeDevices = listOf<ActiveDeviceItem>()
    private var isRunning = false

    data class ActiveDeviceItem(
        val id: String,
        val name: String,
        val sessionType: String,
        val selectedDurationMinutes: Int,
        val accumulatedMs: Long,
        val lastTickTimestamp: Long,
        val endTimeMs: Long,
        val isPaused: Boolean,
        val soundAlertName: String = "double_beep",
        val soundEnabled: Boolean = true
    )

    private val updateRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            updateNotification()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when (intent?.action) {
                ACTION_STOP -> {
                    safelyStop()
                    return START_NOT_STICKY
                }
                ACTION_UPDATE, null -> {
                    val json = intent.getStringExtra(EXTRA_DEVICES_JSON)
                    parseDevicesJson(json)
                }
            }

            safelyStartForeground()

            if (activeDevices.isEmpty()) {
                safelyStop()
                return START_NOT_STICKY
            }

            if (!isRunning) {
                isRunning = true
                handler.post(updateRunnable)
            } else {
                updateNotification()
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }

        return START_STICKY
    }

    private fun safelyStartForeground() {
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } catch (t: Throwable) {
                    try { startForeground(NOTIFICATION_ID, notification) } catch (t2: Throwable) { t2.printStackTrace() }
                }
            } else {
                try { startForeground(NOTIFICATION_ID, notification) } catch (t: Throwable) { t.printStackTrace() }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    private fun safelyStop() {
        isRunning = false
        try {
            handler.removeCallbacks(updateRunnable)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private fun parseDevicesJson(jsonStr: String?) {
        val list = mutableListOf<ActiveDeviceItem>()
        if (jsonStr.isNullOrBlank()) {
            activeDevices = list
            return
        }

        try {
            val array = JSONArray(jsonStr)
            val now = System.currentTimeMillis()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(ActiveDeviceItem(
                    id = obj.optString("id", ""),
                    name = obj.optString("name", ""),
                    sessionType = obj.optString("sessionType", "OPEN"),
                    selectedDurationMinutes = obj.optInt("selectedDurationMinutes", 0),
                    accumulatedMs = obj.optLong("accumulatedMs", 0),
                    lastTickTimestamp = obj.optLong("lastTickTimestamp", now),
                    endTimeMs = obj.optLong("endTimeMs", 0),
                    isPaused = obj.optBoolean("isPaused", false),
                    soundAlertName = obj.optString("soundAlertName", "double_beep"),
                    soundEnabled = obj.optBoolean("soundEnabled", true)
                ))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        activeDevices = list

        // Save for restart
        try {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(PREFS_DEVICES_JSON, jsonStr ?: "")
                .apply()
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "حالة الأجهزة النشطة",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "إشعار ثابت يعرض حالة الأجهزة والوقت المتبقي"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                }

                val manager = getSystemService(NotificationManager::class.java)
                manager?.createNotificationChannel(channel)
            } catch (t: Throwable) {
                t.printStackTrace()
            }
        }
    }

    private fun buildNotification(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val title = "الأجهزة النشطة (${activeDevices.size})"
        val summary = activeDevices.take(2).joinToString(" | ") { it.name }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(summary)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSound(null)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification() {
        if (activeDevices.isEmpty()) {
            safelyStop()
            return
        }
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(NOTIFICATION_ID, buildNotification())
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        try {
            if (activeDevices.isEmpty()) return
            val json = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREFS_DEVICES_JSON, "")
            if (json.isNullOrEmpty()) return

            val restart = Intent(this, ActiveDevicesService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_DEVICES_JSON, json)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(restart)
            } else {
                startService(restart)
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    override fun onDestroy() {
        isRunning = false
        try { handler.removeCallbacks(updateRunnable) } catch (t: Throwable) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
