package com.mrgamer.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class SessionEndAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SESSION_END = "com.mrgamer.app.SESSION_END_ALARM"
        const val EXTRA_DEVICE_ID = "deviceId"
        const val EXTRA_DEVICE_NAME = "deviceName"
        const val EXTRA_SOUND = "sound"
        const val EXTRA_SOUND_ENABLED = "soundEnabled"
        const val EXTRA_REPEAT_LEFT = "repeatLeft"
        const val REQUEST_CODE_BASE = 4242
        const val REPEAT_INTERVAL_MS = 12_000L
        const val MAX_REPEATS = 25
        private const val CHANNEL_ID = "session_end_alarm"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val deviceId = intent.getStringExtra(EXTRA_DEVICE_ID) ?: return
        val deviceName = intent.getStringExtra(EXTRA_DEVICE_NAME) ?: ""
        val sound = intent.getStringExtra(EXTRA_SOUND) ?: "double_beep"
        val soundEnabled = intent.getBooleanExtra(EXTRA_SOUND_ENABLED, true)
        val repeatLeft = intent.getIntExtra(EXTRA_REPEAT_LEFT, 0)

        val pendingResult = goAsync()
        val wakeLock = try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mrgamer:session_end")?.apply {
                acquire(15000)
            }
        } catch (t: Throwable) { null }

        try {
            // Post notification
            postNotification(context, deviceName)

            // Play sound if enabled
            if (soundEnabled) {
                playSound(context, sound)
            }

            // Reschedule if repeats remain
            if (repeatLeft > 0) {
                reschedule(context, deviceId, deviceName, sound, soundEnabled, repeatLeft - 1)
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        } finally {
            try {
                wakeLock?.let { if (it.isHeld) it.release() }
            } catch (t: Throwable) {}
            pendingResult.finish()
        }
    }

    private fun postNotification(context: Context, deviceName: String) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تنبيه انتهاء الجلسة",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    enableVibration(true)
                    enableLights(true)
                }
                nm.createNotificationChannel(channel)
            }

            val openApp = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val contentIntent = PendingIntent.getActivity(
                context, 0, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("⏳ انتهت جلسة اللعب!")
                .setContentText("الجهاز [$deviceName] انتهى وقت اللعب")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                .setContentIntent(contentIntent)
                .build()

            nm.notify(System.currentTimeMillis().toInt(), notification)
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private fun playSound(context: Context, sound: String) {
        try {
            val resId = context.resources.getIdentifier(sound, "raw", context.packageName)
            if (resId != 0) {
                val uri = android.net.Uri.parse("android.resource://${context.packageName}/$resId")
                val ringtone = RingtoneManager.getRingtone(context, uri)
                ringtone?.play()
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private fun reschedule(context: Context, deviceId: String, deviceName: String,
                           sound: String, soundEnabled: Boolean, repeatLeft: Int) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            val intent = Intent(context, SessionEndAlarmReceiver::class.java).apply {
                action = ACTION_SESSION_END
                putExtra(EXTRA_DEVICE_ID, deviceId)
                putExtra(EXTRA_DEVICE_NAME, deviceName)
                putExtra(EXTRA_SOUND, sound)
                putExtra(EXTRA_SOUND_ENABLED, soundEnabled)
                putExtra(EXTRA_REPEAT_LEFT, repeatLeft)
            }

            val requestCode = REQUEST_CODE_BASE + (deviceId.hashCode() and 0x7fffffff)
            val pi = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val trigger = System.currentTimeMillis() + REPEAT_INTERVAL_MS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }
}
