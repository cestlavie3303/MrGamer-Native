package com.mrgamer.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/**
 * مساعد واحد لتشغيل نغمة التنبيه بجودة عالية.
 *
 * لماذا يوجد هذا الملف؟
 * - الإصدار السابق كان يولّد النغمات برمجياً (موجات جيبية خام بكامل الشدة) عبر AudioTrack،
 *   وكان الناتج صوتاً عالياً جداً ومضخماً ورديئ الجودة فيه ذبذبة.
 * - هذا المساعد يشغّل ملفات WAV الحقيقية الموجودة في res/raw (نغمات مصممة مسبقاً)
 *   عبر MediaPlayer على قناة المنبه، مع:
 *     1. خفض الشدة إلى مستوى معتدل (بدل الحد الأقصى).
 *     2. تلاشي دخول (fade-in) قصير لتجنب "الطرقة" القاسية في البداية.
 *     3. Fallback تلقائي للنغمة الجيبية إذا تعذر تحميل الملف لأي سبب.
 */
public class TonePlayer {

    /** الشدة القصوى للنغمة الناتيف (0.0 - 1.0) — معتدلة بدل الحد الأقصى لتجنب التشويه */ 
    public static final float MAX_VOLUME = 0.65f;

    /** أسماء النغمات الجاهزة المطابقة لملفات res/raw */
    private static final String[] PRESET_NAMES = {
            "double_beep", "high_pitch", "retro_arcade", "soft_chime"
    };

    private TonePlayer() {
    }

    /** يشغّل النغمة المحددة (ملف WAV حقيقي إن وُجد، وإلا الموجة الجيبية) */ 
    public static void play(Context context, String toneName) {
        if (toneName == null || toneName.isEmpty()) toneName = "double_beep";

        if (playRawResource(context, toneName)) {
            return;
        }
        // Fallback: الموجة الجيبية القديمة (بشدة معتدلة وتلاشي دخول)
        playTone(context, toneName);
    }

    /**
     * تشغيل متزامن (حاجب) للنغمة على خيط المتصل نفسه — مخصص لمستقبل البث (BroadcastReceiver):
     * يعمل prepare() بشكل متزامن (بدون انتظار onPrepared الذي قد لا يصل أبداً إذا قُتلت
     * العملية)، ويبقى الخيط حياً حتى نهاية النغمة. يُستدعى مع goAsync() وWakeLock في
     * المستقبِل حتى لا يقتل النظام العملية قبل انتهاء الصوت.
     *
     * ملاحظة مهمة: لا يُنشئ خيطاً داخلياً — التشغيل يتم على خيط المتصل، وإلا انتهت حماية
     * goAsync/WakeLock قبل أن يبدأ الصوت فعلياً (كان هذا سبب تأخر الصوت 20-60 ثانية).
     *
     * @param maxWaitMs الحد الأقصى لانتظار نهاية النغمة (حتى لا نحجب مستقبل البث طويلاً)
     */
    public static void playSync(Context context, String toneName, long maxWaitMs) {
        try {
            if (playRawResourceSync(context, toneName, maxWaitMs)) {
                return;
            }
            playTone(context, toneName);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /** تشغيل متزامن لملف WAV من res/raw عبر MediaPlayer.prepare() (يرجع بعد انتهاء النغمة أو سقف الانتظار) */
    private static boolean playRawResourceSync(Context context, String toneName, long maxWaitMs) {
        try {
            int resId = context.getResources().getIdentifier(toneName, "raw", context.getPackageName());
            if (resId == 0) return false;

            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                mp.setDataSource(context.getResources().openRawResourceFd(resId));
                mp.setVolume(MAX_VOLUME, MAX_VOLUME);
                mp.prepare();  // متزامن — جاهز فوراً، لا انتظار لـ onPrepared
                mp.start();

                int durationMs = mp.getDuration();
                long waitMs = durationMs > 0 ? durationMs + 200 : 1500;
                Thread.sleep(Math.min(waitMs, maxWaitMs));
            } finally {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
            }
            return true;
        } catch (Throwable t) {
            t.printStackTrace();
            return false;
        }
    }

    /** يحاول تشغيل ملف WAV من res/raw عبر MediaPlayer — يرجع true عند النجاح */
    private static boolean playRawResource(final Context context, final String toneName) {
        try {
            final int resId = context.getResources().getIdentifier(
                    toneName, "raw", context.getPackageName());
            if (resId == 0) return false;

            final MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(context.getResources().openRawResourceFd(resId));
            mp.setVolume(MAX_VOLUME, MAX_VOLUME);

            final Handler handler = new Handler(Looper.getMainLooper());

            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer player) {
                    try {
                        player.start();
                        // تلاشي دخول قصير (300ms) من صفر إلى الشدة المطلوبة لتجنب "الطرقة"
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            float target = MAX_VOLUME;
                            final long fadeStart = System.currentTimeMillis();
                            final long fadeDur = 300L;
                            handler.post(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        long elapsed = System.currentTimeMillis() - fadeStart;
                                        float v = Math.min(1f, (float) elapsed / (float) fadeDur) * target;
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                            player.setVolume(v, v);
                                        }
                                        if (elapsed < fadeDur) {
                                            handler.postDelayed(this, 20);
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                }
                            });
                        }
                    } catch (Throwable t) {
                        t.printStackTrace();
                        try {
                            player.release();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });

            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer player) {
                    try {
                        player.release();
                    } catch (Throwable ignored) {
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer player, int what, int extra) {
                    try {
                        player.release();
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
            });

            mp.prepareAsync();
            return true;
        } catch (Throwable t) {
            t.printStackTrace();
            return false;
        }
    }

    /** Fallback: الموجة الجيبية بشدة معتدلة وتلاشي دخول (بدل الشدة الكاملة القاسية) */
    private static void playTone(final Context context, final String toneName) {
        try {
            if ("high_pitch".equals(toneName)) {
                playToneSequence(new int[]{880, 880, 880}, new int[]{200, 200, 400}, new int[]{100, 100, 0});
            } else if ("retro_arcade".equals(toneName)) {
                playToneSequence(new int[]{523, 659, 783, 1046}, new int[]{100, 100, 100, 300}, new int[]{50, 50, 50, 0});
            } else if ("soft_chime".equals(toneName)) {
                playToneSequence(new int[]{440, 554, 659}, new int[]{300, 300, 500}, new int[]{100, 100, 0});
            } else { // double_beep (الافتراضي)
                playToneSequence(new int[]{600, 600}, new int[]{150, 150}, new int[]{100, 0});
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static void playToneSequence(int[] freqs, int[] durations, int[] delays) {
        int sampleRate = 22050;
        for (int k = 0; k < freqs.length; k++) {
            int freq = freqs[k];
            int durationMs = durations[k];
            int delayMs = delays[k];

            int numSamples = (sampleRate * durationMs) / 1000;
            byte[] generatedSnd = new byte[2 * numSamples];

            // موجة جيبية بشدة معتدلة (0.55 بدل 1.0) مع تلاشي دخول/خروج لتجنب التشويه
            for (int i = 0; i < numSamples; ++i) {
                double t = (double) i / (double) numSamples;
                double envelope = Math.min(1.0, t * 10.0) * Math.min(1.0, (1.0 - t) * 10.0);
                double sample = Math.sin(2 * Math.PI * i / (sampleRate / (double) freq)) * 0.55 * envelope;
                short val = (short) (sample * 32767);
                generatedSnd[2 * i] = (byte) (val & 0x00ff);
                generatedSnd[2 * i + 1] = (byte) ((val & 0xff00) >> 8);
            }

            try {
                AudioTrack track = new AudioTrack(
                        AudioManager.STREAM_ALARM,
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        generatedSnd.length,
                        AudioTrack.MODE_STATIC
                );
                track.write(generatedSnd, 0, generatedSnd.length);
                track.play();
                Thread.sleep(durationMs + delayMs);
                track.release();
            } catch (Throwable t) {
                t.printStackTrace();
            }
        }
    }
}
