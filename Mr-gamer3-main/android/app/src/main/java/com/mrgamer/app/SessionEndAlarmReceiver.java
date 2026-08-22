package com.mrgamer.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;

import java.io.File;

/**
 * مستقبل تنبيه انتهاء الجلسة (يُطلق من AlarmManager عبر setAlarmClock/setExactAndAllowWhileIdle).
 *
 * لماذا يوجد هذا الملف؟
 * - إشعارات الجافاسكربت المجدولة كانت تتأخر أو لا تعمل إطلاقاً عندما يكون الجهاز في وضع الخمول
 *   (الشاشة مقفلة / التطبيق بالخلفية) لأن مؤقتات الجافاسكربت تتجمد في الخلفية.
 * - هذا المستقبل يعمل على مستوى نظام أندرويد مباشرة: يصحّي الجهاز في الوقت المحدد، ويُصدر
 *   التنبيه الصوتي، ثم يعيد جدولة نفسه كل 12 ثانية (حتى 25 مرة) ليتابع التنبيه أثناء الخمول.
 *
 * طريقة إصدار الصوت (الحل الجذري — مضمون حتى لو كانت العملية مقتولة):
 * - المسار الأساسي: ننشر إشعاراً على قناة تحمل نغمة التطبيق نفسها مع AudioAttributes من نوع
 *   USAGE_ALARM. **نظام أندرويد هو الذي يشغّل صوت القناة بنفسه** — لا يعتمد على بقاء عملية
 *   التطبيق حية إطلاقاً، ويعمل مع الشاشة مقفلة، ويصدر على قناة المنبه (لا يتأثر بوضع الصامت).
 *   هذا هو نفس الأسلوب الذي تستخدمه تطبيقات المنبه الكبيرة، وهو مضمون في اللحظة المحددة.
 * - المسار الاحتياطي (عندما تكون إشعارات التطبيق مقفلة من الإعدادات): تشغيل النغمة مباشرة عبر
 *   MediaPlayer مع goAsync() + WakeLock بحيث تبقى العملية والجهاز مستيقظين حتى انتهاء الصوت.
 * - منسّق الصوت (ToneCoordinator) يضمن عدم ازدواج الصوت مع خدمة الخلفية الناتيف.
 */
public class SessionEndAlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_SESSION_END = "com.mrgamer.app.SESSION_END_ALARM";
    public static final String EXTRA_DEVICE_ID = "deviceId";
    public static final String EXTRA_DEVICE_NAME = "deviceName";
    public static final String EXTRA_SOUND = "sound";
    public static final String EXTRA_SOUND_ENABLED = "soundEnabled";
    public static final String EXTRA_REPEAT_LEFT = "repeatLeft";

    /** أساس رمز الطلب — نفس القيمة يستخدمها ActiveDevicesPlugin حتى يعمل الإلغاء بشكل صحيح */
    public static final int REQUEST_CODE_BASE = 4242;

    /** إعادة التنبيه الصوتي كل 12 ثانية طالما الوقت منتهٍ (حتى 25 مرة = ~5 دقائق) */
    public static final long REPEAT_INTERVAL_MS = 12_000L;
    public static final int MAX_REPEATS = 25;

    /** بادئة قنوات الصوت — معرفات جديدة كلياً لم تُستخدم في نسخ سابقة (قنوات الإشعار مجمّدة بعد إنشائها) */
    private static final String SOUND_CHANNEL_PREFIX = "mrgamer_end_";
    /** قناة صامتة للنص فقط (تُستخدم عندما يكون مسار آخر قد أصدر الصوت بالفعل) */
    private static final String SILENT_CHANNEL_ID = "session_end_alert_silent";
    private static final String CUSTOM_SOUND_KEY = "custom_device_sound";
    private static final String CUSTOM_SOUND_DIR = "custom_sounds";

    /** صوت القناة يُشغَّل على قناة المنبه (STREAM_ALARM): لا يتأثر بوضع الصامت/الاهتزاز */
    private static final AudioAttributes ALARM_ATTRIBUTES = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    @Override
    public void onReceive(Context context, Intent intent) {
        String deviceId = intent.getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) return;

        String deviceName = intent.getStringExtra(EXTRA_DEVICE_NAME);
        String sound = intent.getStringExtra(EXTRA_SOUND);
        boolean soundEnabled = intent.getBooleanExtra(EXTRA_SOUND_ENABLED, true);
        int repeatLeft = intent.getIntExtra(EXTRA_REPEAT_LEFT, 0);
        if (sound == null || sound.isEmpty()) sound = "double_beep";

        // goAsync(): نخبر النظام أننا لن ننتهي فوراً حتى لا يقتل العملية قبل إصدار التنبيه.
        final PendingResult pendingResult = goAsync();
        PowerManager.WakeLock wakeLock = null;
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mrgamer:session_end");
                wakeLock.acquire(15000);
            }

            final Context appContext = context.getApplicationContext();
            boolean soundWon = soundEnabled && ToneCoordinator.tryBeep();
            boolean notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled();

            if (soundWon && notificationsEnabled) {
                // ===== المسار المضمون =====
                // الإشعار على قناة تحمل نغمة التطبيق: النظام يشغّل الصوت بنفسه حتى لو
                // قُتلت العملية فوراً بعد notify() — يعمل مع الشاشة مقفلة ودون أي اعتماد
                // على بقاء التطبيق. (بدون setDefaults حتى لا يُستبدل صوت القناة بالصوت الافتراضي)
                postSoundNotification(appContext, deviceId, deviceName, sound);
            } else if (soundWon) {
                // الإشعارات مقفلة من الإعدادات → نص فقط + تشغيل النغمة مباشرة
                // (على خيط المستقبِل نفسه مع WakeLock — تنتهي الحماية فقط بعد انتهاء الصوت)
                postSilentNotification(appContext, deviceName);
                TonePlayer.playSync(appContext, sound, 6000L);
            } else {
                // مسار آخر (خدمة الخلفية) أصدر الصوت للتو → نص فقط بدون ازدواج صوت
                postSilentNotification(appContext, deviceName);
            }

            // نكمل سلسلة التكرار فقط إذا كنا نحن من يُصدر الصوت (وإلا فالخدمة تواصل وحدها)
            if (soundWon && repeatLeft > 0) {
                reschedule(appContext, deviceId, deviceName, sound, soundEnabled, repeatLeft - 1);
            }
        } catch (Throwable t) {
            t.printStackTrace();
        } finally {
            try {
                if (wakeLock != null && wakeLock.isHeld()) {
                    wakeLock.release();
                }
            } catch (Throwable ignored) {
            }
            pendingResult.finish();
        }
    }

    private void reschedule(Context context, String deviceId, String deviceName, String sound,
                            boolean soundEnabled, int repeatLeft) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;

            Intent intent = new Intent(context, SessionEndAlarmReceiver.class);
            intent.setAction(ACTION_SESSION_END);
            intent.putExtra(EXTRA_DEVICE_ID, deviceId);
            intent.putExtra(EXTRA_DEVICE_NAME, deviceName);
            intent.putExtra(EXTRA_SOUND, sound);
            intent.putExtra(EXTRA_SOUND_ENABLED, soundEnabled);
            intent.putExtra(EXTRA_REPEAT_LEFT, repeatLeft);

            int requestCode = REQUEST_CODE_BASE + (deviceId.hashCode() & 0x7fffffff);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            long trigger = System.currentTimeMillis() + REPEAT_INTERVAL_MS;
            scheduleExact(am, trigger, pi);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /**
     * جدولة التنبيه بطريقة احترافية تضمن الإطلاق في الوقت المحدد مهما كانت حالة الجهاز:
     *
     * - setAlarmClock: أعلى أولوية في أندرويد، معفى تماماً من وضع الخمول (Doze) ومن
     *   تحسينات البطارية — يطلق في الوقت المحدد مهما حدث (نفس الطريقة التي تستخدمها
     *   تطبيقات المنبه الكبيرة مثل Google Clock). يُستخدم للتنبيه الأول فقط حتى لا
     *   يبقى أيقونة منبه في شريط الحالة أثناء تكرار الصوت.
     * - setExactAndAllowWhileIdle: بديل للتنبيهات المتكررة (لا أيقونة منبه) — دقيق
     *   أيضاً عندما تكون صلاحية التنبيهات الدقيقة متاحة (USE_EXACT_ALARM ممنوحة تلقائياً).
     */
    static void scheduleExact(AlarmManager am, long triggerAtMs, PendingIntent pi) {
        try {
            // setAlarmClock لا يحتاج أي صلاحية وهو معفى من Doze — يضمن الإطلاق في الوقت المحدد دائماً
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAtMs, pi), pi);
        } catch (Throwable t) {
            t.printStackTrace();
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            } catch (Throwable t2) {
                t2.printStackTrace();
            }
        }
    }

    /** ينشر إشعاراً على قناة تحمل نغمة التطبيق — نظام أندرويد يشغّل الصوت بنفسه (مضمون 100%) */
    private void postSoundNotification(Context context, String deviceId, String deviceName, String sound) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            String channelId = ensureSoundChannel(context, nm, sound);
            Uri soundUri = resolveSoundUri(context, sound);

            Notification.Builder builder = newNotificationBuilder(context, channelId, deviceName);

            // قبل Android 8 لا توجد قنوات — نربط الصوت بالإشعار مباشرة
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && soundUri != null) {
                builder.setSound(soundUri, ALARM_ATTRIBUTES);
                builder.setPriority(Notification.PRIORITY_HIGH);
            }

            nm.notify(nextNotificationId(deviceId), builder.build());
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /** إشعار نصي صامت (يظهر فقط — الصوت مسؤولية مسار آخر) */
    private void postSilentNotification(Context context, String deviceName) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        SILENT_CHANNEL_ID,
                        "تنبيه انتهاء الجلسة",
                        NotificationManager.IMPORTANCE_HIGH
                );
                channel.setDescription("إشعار نصي عند انتهاء وقت الجلسة");
                channel.setSound(null, null);
                channel.enableVibration(false);
                channel.setShowBadge(false);
                nm.createNotificationChannel(channel);
            }

            Notification.Builder builder = newNotificationBuilder(context, SILENT_CHANNEL_ID, deviceName);
            nm.notify(nextNotificationId(null), builder.build());
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private Notification.Builder newNotificationBuilder(Context context, String channelId, String deviceName) {
        Intent openApp = new Intent(context, MainActivity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                0,
                openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && channelId != null)
                ? new Notification.Builder(context, channelId)
                : new Notification.Builder(context);

        builder
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("⏳ انتهت جلسة اللعب!")
                .setContentText("الجهاز [" + deviceName + "] انتهى وقت اللعب المحدد له بالكامل.")
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(false);

        return builder;
    }

    /**
     * ينشئ (مرة واحدة) قناة صوت لكل نغمة: القناة تحمل ملف النغمة نفسه مع AudioAttributes
     * من نوع USAGE_ALARM — فيشغّل نظام أندرويد النغمة على قناة المنبه عند نشر الإشعار.
     *
     * المعرّفات (mrgamer_end_*) جديدة كلياً ولم تُستخدم في نسخ سابقة، لأن إعدادات قناة
     * الإشعار تُجمَّد بعد إنشائها ولا يمكن تغييرها.
     */
    private String ensureSoundChannel(Context context, NotificationManager nm, String sound) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null;
        try {
            Uri soundUri = resolveSoundUri(context, sound);
            String channelId = SOUND_CHANNEL_PREFIX + ("custom_device_sound".equals(sound) ? "custom" : sound);

            if (nm.getNotificationChannel(channelId) == null) {
                NotificationChannel channel = new NotificationChannel(
                        channelId,
                        "منبه انتهاء الجلسة",
                        NotificationManager.IMPORTANCE_HIGH
                );
                channel.setDescription("صوت تنبيه انتهاء وقت الجلسة (يعمل حتى مع إغلاق التطبيق)");
                if (soundUri != null) {
                    channel.setSound(soundUri, ALARM_ATTRIBUTES);
                }
                channel.enableVibration(false);
                channel.setShowBadge(false);
                nm.createNotificationChannel(channel);
            }
            return channelId;
        } catch (Throwable t) {
            t.printStackTrace();
            return null;
        }
    }

    /** يحدد URI ملف النغمة: ملف مخصص من الجهاز (إن وُجد) أو ملف WAV مدمج في res/raw */
    private Uri resolveSoundUri(Context context, String sound) {
        try {
            if (CUSTOM_SOUND_KEY.equals(sound)) {
                File dir = new File(context.getFilesDir(), CUSTOM_SOUND_DIR);
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.getName().startsWith("custom_notification.") && f.exists()) {
                            // النظام لا يستطيع قراءة الملفات الخاصة بالتطبيق عبر file:// —
                            // نستخدم FileProvider (content://) ونمنح صلاحية القراءة للنظام
                            Uri uri = FileProvider.getUriForFile(
                                    context,
                                    context.getPackageName() + ".fileprovider",
                                    f
                            );
                            try {
                                context.grantUriPermission("com.android.systemui", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                context.grantUriPermission("android", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            } catch (Throwable ignored) {
                            }
                            return uri;
                        }
                    }
                }
                sound = "double_beep"; // لا يوجد ملف مخصص → نغمة افتراضية
            }

            int resId = context.getResources().getIdentifier(sound, "raw", context.getPackageName());
            if (resId == 0) resId = R.raw.double_beep; // ضمانة أخيرة
            return Uri.parse("android.resource://" + context.getPackageName() + "/" + resId);
        } catch (Throwable t) {
            t.printStackTrace();
            return null;
        }
    }

    /** رقم إشعار متغير مع كل إطلاق حتى يعيد النظام تشغيل الصوت في كل تكرار */
    private int nextNotificationId(String deviceId) {
        int base = deviceId != null ? (deviceId.hashCode() & 0x7fffffff) : 0;
        return 7000 + base + (int) (System.currentTimeMillis() % 100000);
    }

}
