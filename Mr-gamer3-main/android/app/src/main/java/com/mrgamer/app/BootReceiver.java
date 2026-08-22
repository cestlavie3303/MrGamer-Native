package com.mrgamer.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * يعيد جدولة تنبيهات انتهاء الجلسة بعد إعادة تشغيل الجهاز.
 *
 * لماذا يوجد هذا الملف؟
 * - التنبيهات المسجلة عبر AlarmManager تُمحى عند إعادة تشغيل الجهاز.
 * - الخدمة تحفظ حالة الأجهزة النشطة في SharedPreferences، وهذا المستقبل يستعيدها
 *   ويعيد جدولة تنبيه انتهاء الجلسة لكل جهاز (بنفس منطق ActiveDevicesPlugin.scheduleSessionEndAlarm)
 *   حتى يستمر التنبيه الصوتي بالعمل بعد إعادة التشغيل بدون فتح التطبيق.
 */
public class BootReceiver extends BroadcastReceiver {

    public static final String ACTION_REARM = "com.mrgamer.app.REARM_SESSION_ALARMS";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                    && !ACTION_REARM.equals(intent.getAction())) {
                return;
            }

            SharedPreferences prefs = context.getSharedPreferences(
                    ActiveDevicesService.PREFS_NAME, Context.MODE_PRIVATE);
            String json = prefs.getString(ActiveDevicesService.PREFS_DEVICES_JSON, "");
            if (json == null || json.isEmpty()) return;

            JSONArray array = new JSONArray(json);
            long now = System.currentTimeMillis();
            for (int i = 0; i < array.length(); i++) {
                try {
                    JSONObject obj = array.getJSONObject(i);
                    String id = obj.optString("id", "");
                    String name = obj.optString("name", "");
                    long endTimeMs = obj.optLong("endTimeMs", 0);
                    boolean isPaused = obj.optBoolean("isPaused", false);
                    String sound = obj.optString("soundAlertName", "double_beep");
                    boolean soundEnabled = obj.optBoolean("soundEnabled", true);

                    if (id.isEmpty() || isPaused || endTimeMs <= 0 || endTimeMs <= now) continue;

                    scheduleAlarm(context, id, name, sound, soundEnabled, endTimeMs);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /** يعيد جدولة تنبيه واحد — نفس منطق ActiveDevicesPlugin.scheduleSessionEndAlarm */
    static void scheduleAlarm(Context context, String deviceId, String deviceName,
                              String sound, boolean soundEnabled, long triggerAtMs) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;

            Intent intent = new Intent(context, SessionEndAlarmReceiver.class);
            intent.setAction(SessionEndAlarmReceiver.ACTION_SESSION_END);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_DEVICE_ID, deviceId);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_DEVICE_NAME, deviceName);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_SOUND, sound);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_SOUND_ENABLED, soundEnabled);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_REPEAT_LEFT, SessionEndAlarmReceiver.MAX_REPEATS);

            int requestCode = SessionEndAlarmReceiver.REQUEST_CODE_BASE + (deviceId.hashCode() & 0x7fffffff);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            SessionEndAlarmReceiver.scheduleExact(am, triggerAtMs, pi);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
