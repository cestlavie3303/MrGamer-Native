package com.mrgamer.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        try {
            if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

            val prefs = context.getSharedPreferences(ActiveDevicesService.PREFS_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(ActiveDevicesService.PREFS_DEVICES_JSON, "")
            if (json.isNullOrEmpty()) return

            val array = JSONArray(json)
            val now = System.currentTimeMillis()

            for (i in 0 until array.length()) {
                try {
                    val obj = array.getJSONObject(i)
                    val id = obj.optString("id", "")
                    val name = obj.optString("name", "")
                    val endTimeMs = obj.optLong("endTimeMs", 0)
                    val isPaused = obj.optBoolean("isPaused", false)
                    val sound = obj.optString("soundAlertName", "double_beep")
                    val soundEnabled = obj.optBoolean("soundEnabled", true)

                    if (id.isEmpty() || isPaused || endTimeMs <= 0 || endTimeMs <= now) continue

                    scheduleAlarm(context, id, name, sound, soundEnabled, endTimeMs)
                } catch (ignored: Throwable) {}
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private fun scheduleAlarm(context: Context, deviceId: String, deviceName: String,
                              sound: String, soundEnabled: Boolean, triggerAtMs: Long) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            val intent = Intent(context, SessionEndAlarmReceiver::class.java).apply {
                action = SessionEndAlarmReceiver.ACTION_SESSION_END
                putExtra(SessionEndAlarmReceiver.EXTRA_DEVICE_ID, deviceId)
                putExtra(SessionEndAlarmReceiver.EXTRA_DEVICE_NAME, deviceName)
                putExtra(SessionEndAlarmReceiver.EXTRA_SOUND, sound)
                putExtra(SessionEndAlarmReceiver.EXTRA_SOUND_ENABLED, soundEnabled)
                putExtra(SessionEndAlarmReceiver.EXTRA_REPEAT_LEFT, SessionEndAlarmReceiver.MAX_REPEATS)
            }

            val requestCode = SessionEndAlarmReceiver.REQUEST_CODE_BASE + (deviceId.hashCode() and 0x7fffffff)
            val pi = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }
}
