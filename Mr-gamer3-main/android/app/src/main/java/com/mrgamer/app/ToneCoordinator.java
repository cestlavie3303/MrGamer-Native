package com.mrgamer.app;

import android.os.SystemClock;

/**
 * ينسّق بين مساري إطلاق الصوت (خدمة الخلفية الناتيف ومستقبل تنبيه انتهاء الجلسة)
 * حتى لا يصدر صوتان مكرران معاً في نفس اللحظة:
 * - الخدمة الناتيف: تشتغل عندما يكون التطبيق/الخدمة أحياء وتكتشف انتهاء الوقت كل ثانية.
 * - مستقبل التنبيه: يطلق في الوقت المحدد حتى في وضع الخمول العميق.
 * كلا المسارين يمر عبر tryBeep() — المسار الأول فقط يصدر الصوت ضمن نافذة 11 ثانية.
 */
public class ToneCoordinator {

    private static volatile long lastBeepElapsedRealtime = 0L;
    private static final long MIN_BEEP_GAP_MS = 11_000L;

    /** يرجع true إذا كان مسموحاً إصدار صوت الآن (لم يصدر صوت منذ أقل من 11 ثانية) */
    public static boolean tryBeep() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastBeepElapsedRealtime < MIN_BEEP_GAP_MS) {
            return false;
        }
        lastBeepElapsedRealtime = now;
        return true;
    }
}
