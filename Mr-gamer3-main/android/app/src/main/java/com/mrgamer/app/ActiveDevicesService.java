package com.mrgamer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.RemoteViews;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ActiveDevicesService extends Service {

    public static final String CHANNEL_ID = "active_devices_notification_channel";
    public static final String ACTION_UPDATE = "com.mrgamer.app.UPDATE_DEVICES";
    public static final String ACTION_STOP = "com.mrgamer.app.STOP_SERVICE";
    public static final String EXTRA_DEVICES_JSON = "devices_json";
    public static final String PREFS_NAME = "active_devices_prefs";
    public static final String PREFS_DEVICES_JSON = "devices_json";
    private static final int NOTIFICATION_ID = 1001;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<ActiveDeviceItem> activeDevices = new ArrayList<>();
    private final Map<String, Long> lastBeepTimestampMap = new HashMap<>();
    private boolean isRunning = false;

    public static class ActiveDeviceItem {
        public String id;
        public String name;
        public String sessionType;
        public int selectedDurationMinutes;
        public long accumulatedMs;
        public long lastTickTimestamp;
        /** وقت انتهاء الجلسة المطلق بساعة هذا الجهاز (0 = جلسة مفتوحة/غير معروفة) */
        public long endTimeMs;
        public boolean isPaused;
        public String soundAlertName = "double_beep";
        public boolean soundEnabled = true;
    }

    private final Runnable updateRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isRunning) return;
            updateNotification();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (intent != null) {
                String action = intent.getAction();
                if (ACTION_STOP.equals(action)) {
                    safelyStop();
                    return START_NOT_STICKY;
                } else if (ACTION_UPDATE.equals(action) || action == null) {
                    String json = intent.getStringExtra(EXTRA_DEVICES_JSON);
                    parseDevicesJson(json);
                }
            }

            safelyStartForeground();

            if (activeDevices.isEmpty()) {
                safelyStop();
                return START_NOT_STICKY;
            }

            if (!isRunning) {
                isRunning = true;
                handler.post(updateRunnable);
            } else {
                updateNotification();
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }

        return START_STICKY;
    }

    private void safelyStartForeground() {
        try {
            Notification notification = buildNotification();
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startForeground(
                        NOTIFICATION_ID, 
                        notification, 
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    );
                } catch (Throwable t) {
                    try {
                        startForeground(NOTIFICATION_ID, notification);
                    } catch (Throwable t2) {
                        t2.printStackTrace();
                    }
                }
            } else {
                try {
                    startForeground(NOTIFICATION_ID, notification);
                } catch (Throwable t2) {
                    t2.printStackTrace();
                }
            }
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    private void safelyStop() {
        isRunning = false;
        try {
            handler.removeCallbacks(updateRunnable);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
            stopSelf();
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void parseDevicesJson(String jsonStr) {
        List<ActiveDeviceItem> list = new ArrayList<>();
        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            this.activeDevices = list;
            return;
        }

        try {
            JSONArray array = new JSONArray(jsonStr);
            long now = System.currentTimeMillis();
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                ActiveDeviceItem item = new ActiveDeviceItem();
                item.id = obj.optString("id", "");
                item.name = obj.optString("name", "");
                item.sessionType = obj.optString("sessionType", "OPEN");
                item.selectedDurationMinutes = obj.optInt("selectedDurationMinutes", 0);
                item.accumulatedMs = obj.optLong("accumulatedMs", 0);
                item.lastTickTimestamp = obj.optLong("lastTickTimestamp", now);
                item.endTimeMs = obj.optLong("endTimeMs", 0);
                item.isPaused = obj.optBoolean("isPaused", false);
                item.soundAlertName = obj.optString("soundAlertName", "double_beep");
                item.soundEnabled = obj.optBoolean("soundEnabled", true);
                list.add(item);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        this.activeDevices = list;

        // احفظ الحالة حتى نتمكن من إعادة تشغيل الخدمة إذا قُتلت (سحب التطبيق من القائمة / إعادة تشغيل الجهاز)
        try {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(PREFS_DEVICES_JSON, jsonStr == null ? "" : jsonStr)
                    .apply();
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private String getLastDevicesJson() {
        try {
            return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREFS_DEVICES_JSON, "");
        } catch (Throwable t) {
            return "";
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "حالة الأجهزة النشطة",
                        NotificationManager.IMPORTANCE_LOW
                );
                channel.setDescription("إشعار ثائم يعرض حالة الأجهزة والوقت المتبقي للجلسات النشطة");
                channel.setShowBadge(false);
                // إلغاء صوت نغمة الموبايل العادية تماماً لعدم التشويش
                channel.setSound(null, null);
                channel.enableVibration(false);

                NotificationManager manager = getSystemService(NotificationManager.class);
                if (manager != null) {
                    manager.createNotificationChannel(channel);
                }
            } catch (Throwable t) {
                t.printStackTrace();
            }
        }
    }

    private boolean isPcDevice(String name) {
        if (name == null) return false;
        String n = name.toLowerCase();
        return n.contains("كمبيوتر") || n.contains("كومبيوتر") || n.contains("pc") || n.contains("computer") || n.contains("حاسوب");
    }

    private Notification buildNotification() {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        notificationIntent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        // فرز الأجهزة: بلايستيشن أولاً ثم الكمبيوتر
        List<ActiveDeviceItem> sortedDevices = new ArrayList<>(activeDevices);
        Collections.sort(sortedDevices, new Comparator<ActiveDeviceItem>() {
            @Override
            public int compare(ActiveDeviceItem d1, ActiveDeviceItem d2) {
                boolean isPc1 = isPcDevice(d1.name);
                boolean isPc2 = isPcDevice(d2.name);
                if (isPc1 == isPc2) return d1.name.compareTo(d2.name);
                return isPc1 ? 1 : -1; // PlayStation (-1) comes before PC (1)
            }
        });

        int activeCount = sortedDevices.size();
        String title = "الأجهزة النشطة (" + activeCount + ")";
        
        // النص المختصر للإشعار (يظهر عندما يكون الإشعار مطوياً)
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < Math.min(activeCount, 2); i++) {
            if (i > 0) summary.append(" | ");
            summary.append(sortedDevices.get(i).name);
        }
        if (activeCount > 2) summary.append("...");

        RemoteViews expandedViews = new RemoteViews(getPackageName(), R.layout.notification_active_devices);
        expandedViews.removeAllViews(R.id.device_list_container);

        long now = System.currentTimeMillis();
        
        // استخدام التصميم المكثف إذا كان عدد الأجهزة أكثر من 4
        boolean useCompactMode = activeCount > 4;
        
        // إزالة العناوين إذا كان العدد كبير جداً لتوفير مساحة قصوى
        boolean showHeaders = activeCount <= 8;

        // فصل الأجهزة حسب النوع للعناوين
        List<ActiveDeviceItem> psDevices = new ArrayList<>();
        List<ActiveDeviceItem> pcDevices = new ArrayList<>();
        for (ActiveDeviceItem dev : sortedDevices) {
            if (isPcDevice(dev.name)) pcDevices.add(dev);
            else psDevices.add(dev);
        }

        addDevicesToView(expandedViews, psDevices, showHeaders ? "أجهزة البلايستيشن" : null, useCompactMode, now);
        addDevicesToView(expandedViews, pcDevices, showHeaders ? "أجهزة الكومبيوتر" : null, useCompactMode, now);

        int iconRes = android.R.drawable.ic_dialog_info;

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(iconRes)
                .setContentTitle(title)
                .setContentText(summary.toString())
                .setCustomBigContentView(expandedViews)
                .setStyle(new NotificationCompat.DecoratedCustomViewStyle())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSound(null)
                .setContentIntent(pendingIntent);

        return builder.build();
    }

    private void addDevicesToView(RemoteViews container, List<ActiveDeviceItem> devices, String header, boolean compact, long now) {
        if (devices.isEmpty()) return;

        // إضافة عنوان المجموعة إذا لم يكن null
        if (header != null) {
            RemoteViews headerView = new RemoteViews(getPackageName(), R.layout.notification_header_item);
            headerView.setTextViewText(R.id.header_title, header);
            container.addView(R.id.device_list_container, headerView);
        }

        for (ActiveDeviceItem dev : devices) {
            int layoutId = compact ? R.layout.notification_device_item_compact : R.layout.notification_device_item;
            RemoteViews item = new RemoteViews(getPackageName(), layoutId);
            
            boolean isPc = isPcDevice(dev.name);
            int baseColor = ContextCompat.getColor(this, isPc ? R.color.pc_orange : R.color.ps_blue);
            int iconRes = isPc ? R.drawable.ic_computer : R.drawable.ic_playstation;
            
            long elapsedMs = dev.accumulatedMs;
            if (!dev.isPaused && dev.lastTickTimestamp > 0) {
                long sinceLastTick = now - dev.lastTickTimestamp;
                if (sinceLastTick > 0) elapsedMs += sinceLastTick;
            }

            boolean isOpen = "OPEN".equals(dev.sessionType) || dev.selectedDurationMinutes <= 0;
            String statusText;
            int finalColor = baseColor;

            if (dev.isPaused) {
                statusText = "متوقف مؤقتاً";
            } else if (isOpen) {
                statusText = "مفتوحة (" + formatTime(elapsedMs) + ")";
            } else {
                long remainingMs;
                if (dev.endTimeMs > 0) {
                    // عرض دقيق باستخدام وقت النهاية المطلق (مطابق لمنطق التنبيه الصوتي)
                    remainingMs = dev.endTimeMs - now;
                } else {
                    long totalMs = dev.selectedDurationMinutes * 60L * 1000L;
                    remainingMs = totalMs - elapsedMs;
                }
                if (remainingMs > 0) {
                    statusText = "متبقي " + formatTime(remainingMs);
                    // تمييز الحالات الحرجة (أقل من 5 دقائق) باللون الأحمر
                    if (remainingMs < 5 * 60 * 1000) {
                        finalColor = ContextCompat.getColor(this, R.color.urgency_red);
                    }
                } else {
                    statusText = "انتهى الوقت! (+" + formatTime(Math.abs(remainingMs)) + ")";
                    finalColor = ContextCompat.getColor(this, R.color.urgency_red);
                }
            }

            item.setTextViewText(R.id.device_name, dev.name);
            item.setTextViewText(R.id.device_status, statusText);
            item.setTextColor(R.id.device_name, finalColor);
            item.setImageViewResource(R.id.device_icon, iconRes);
            item.setInt(R.id.device_icon, "setColorFilter", finalColor);
            
            container.addView(R.id.device_list_container, item);
        }
    }

    private void checkAndPlayNativeBeep(ActiveDeviceItem dev, long now) {
        if (!dev.soundEnabled) return;

        Long lastBeep = lastBeepTimestampMap.get(dev.id);
        if (lastBeep == null) lastBeep = 0L;

        // تكرار الصوت الخاص بالتطبيق كل 12 ثانية طالما الوقت منتهي.
        // ToneCoordinator يمنع التكرار مع مسار مستقبل التنبيه الناتيف (لا صوت مزدوج).
        if (now - lastBeep > 12000 && ToneCoordinator.tryBeep()) {
            lastBeepTimestampMap.put(dev.id, now);
            // تشغيل النغمة الحقيقية (ملف WAV من res/raw) بجودة عالية وشدة معتدلة
            TonePlayer.play(this, dev.soundAlertName);
        }
    }

    private void updateNotification() {
        if (activeDevices.isEmpty()) {
            safelyStop();
            return;
        }
        try {
            long now = System.currentTimeMillis();

            // التنبيه الصوتي مبني على نفس الخدمة التي تعرض الإشعار النصي بشريط الإشعارات:
            // عند اكتشاف انتهاء وقت أي جلسة، شغّل النغمة (كل 12 ثانية) مباشرة على قناة المنبه
            // (STREAM_ALARM) — تعمل حتى في وضع الصامت/الاهتزاز وبغض النظر عن إعدادات قنوات الإشعارات.
            for (ActiveDeviceItem dev : activeDevices) {
                try {
                    if (dev.isPaused || !dev.soundEnabled) continue;
                    if ("OPEN".equals(dev.sessionType) || dev.selectedDurationMinutes <= 0) continue;

                    boolean timeUp;
                    if (dev.endTimeMs > 0) {
                        // الوقت انتهى بدقة عندما يصل الآن إلى وقت النهاية المطلق
                        // (لا يعتمد على lastTickTimestamp الذي يتجمد عندما تموت الواجهة → لا تأخير)
                        timeUp = now >= dev.endTimeMs;
                    } else {
                        long totalMs = dev.selectedDurationMinutes * 60L * 1000L;
                        long elapsedMs = dev.accumulatedMs;
                        if (dev.lastTickTimestamp > 0) {
                            long sinceLastTick = now - dev.lastTickTimestamp;
                            if (sinceLastTick > 0) elapsedMs += sinceLastTick;
                        }
                        timeUp = elapsedMs >= totalMs;
                    }

                    if (timeUp) {
                        checkAndPlayNativeBeep(dev, now);
                    }
                } catch (Throwable ignored) {
                }
            }

            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, buildNotification());
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private String formatTime(long ms) {
        long totalSeconds = Math.max(0, ms / 1000);
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%02d:%02d", minutes, seconds);
        }
    }

    /**
     * عند سحب التطبيق من قائمة التطبيقات الأخيرة: بدلاً من ترك الخدمة تموت مع العملية،
     * نعيد تشغيلها فوراً بحالتها الأخيرة حتى يبقى التنبيه الصوتي يعمل بالخلفية.
     * (هذه هي الطريقة الاحترافية المعتمدة في التطبيقات الكبيرة — الفلترة للخدمات الحرجة)
     */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        try {
            if (activeDevices.isEmpty()) return;
            String json = getLastDevicesJson();
            if (json == null || json.isEmpty()) return;

            Intent restart = new Intent(this, ActiveDevicesService.class);
            restart.setAction(ACTION_UPDATE);
            restart.putExtra(EXTRA_DEVICES_JSON, json);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(restart);
            } else {
                startService(restart);
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        try {
            handler.removeCallbacks(updateRunnable);
        } catch (Throwable t) {}
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
