package com.mrgamer.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.PendingIntent;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Base64;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.WifiManager;

@CapacitorPlugin(
    name = "ActiveDevices",
    permissions = {
        // أندرويد 12+ (API 31+): صلاحيات البلوتوث الجديدة — بدون موقع (neverForLocation)
        @Permission(alias = "ble", strings = {
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT
        }),
        // أندرويد 11 فما دون (API <= 30): مسح البلوتوث يتطلب إذن الموقع
        @Permission(alias = "location", strings = {
            Manifest.permission.ACCESS_FINE_LOCATION
        })
    }
)
public class ActiveDevicesPlugin extends Plugin {

    // Lightweight LAN time-sync HTTP server (master device only)
    private ServerSocket timeServerSocket;
    private Thread timeServerThread;
    private volatile String timeServerState = "";
    private volatile String timeServerKey = "";
    private static final int DEFAULT_TIME_SERVER_PORT = 47823;

    @PluginMethod
    public void updateActiveDevices(PluginCall call) {
        try {
            String jsonDevices = call.getString("devices", "[]");
            Intent intent = new Intent(getContext(), ActiveDevicesService.class);
            intent.setAction(ActiveDevicesService.ACTION_UPDATE);
            intent.putExtra(ActiveDevicesService.EXTRA_DEVICES_JSON, jsonDevices);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getContext().startForegroundService(intent);
            } else {
                getContext().startService(intent);
            }

            call.resolve();
        } catch (Throwable e) {
            e.printStackTrace();
            // Resolve gracefully so JS never crashes on plugin calls
            call.resolve();
        }
    }

    @PluginMethod
    public void stopService(PluginCall call) {
        try {
            Intent intent = new Intent(getContext(), ActiveDevicesService.class);
            intent.setAction(ActiveDevicesService.ACTION_STOP);
            getContext().startService(intent);
            call.resolve();
        } catch (Throwable e) {
            e.printStackTrace();
            call.resolve();
        }
    }

    /**
     * جدولة تنبيه انتهاء الجلسة على مستوى نظام أندرويد (AlarmManager + BroadcastReceiver)
     * بدلاً من إشعارات الجافاسكربت التي تتأخر/تتوقف في وضع الخمول.
     *
     * يستخدم setExactAndAllowWhileIdle (يطلق حتى في Doze)، ومع USE_EXACT_ALARM المعلن
     * في الـ manifest تكون الصلاحية ممنوحة تلقائياً على أندرويد 13+. وإذا لم تتوفر الصلاحية
     * نهائياً يرجع لـ setAlarmClock (لا يحتاج صلاحية وهو معفى من Doze) — فيضمن الإطلاق في الوقت المحدد.
     * المستقبل (SessionEndAlarmReceiver) يعيد جدولة نفسه كل 12 ثانية ليتبع التنبيه الصوتي.
     */
    @PluginMethod
    public void scheduleSessionEndAlarm(PluginCall call) {
        try {
            String deviceId = call.getString("deviceId", "");
            String deviceName = call.getString("deviceName", "");
            double triggerAtMs = call.getDouble("triggerAtMs", 0.0);
            String sound = call.getString("soundAlertName", "double_beep");
            boolean soundEnabled = call.getBoolean("soundEnabled", true);

            if (deviceId.isEmpty() || triggerAtMs <= 0) {
                call.resolve();
                return;
            }

            AlarmManager am = (AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                call.resolve();
                return;
            }

            Intent intent = new Intent(getContext(), SessionEndAlarmReceiver.class);
            intent.setAction(SessionEndAlarmReceiver.ACTION_SESSION_END);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_DEVICE_ID, deviceId);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_DEVICE_NAME, deviceName);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_SOUND, sound);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_SOUND_ENABLED, soundEnabled);
            intent.putExtra(SessionEndAlarmReceiver.EXTRA_REPEAT_LEFT, SessionEndAlarmReceiver.MAX_REPEATS);

            int requestCode = SessionEndAlarmReceiver.REQUEST_CODE_BASE + (deviceId.hashCode() & 0x7fffffff);
            PendingIntent pi = PendingIntent.getBroadcast(
                    getContext(),
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            long trigger = Math.max(System.currentTimeMillis() + 1000, (long) triggerAtMs);
            SessionEndAlarmReceiver.scheduleExact(am, trigger, pi);
            call.resolve();
        } catch (Throwable t) {
            t.printStackTrace();
            call.resolve();
        }
    }

    /**
     * إلغاء تنبيه انتهاء الجلسة (يُستدعى عند إيقاف/إنهاء الجلسة أو تغيير مدتها).
     * يلغي التنبيه الأول وسلسلة التكرار المرتبطة به.
     */
    @PluginMethod
    public void cancelSessionEndAlarm(PluginCall call) {
        try {
            String deviceId = call.getString("deviceId", "");
            if (deviceId.isEmpty()) {
                call.resolve();
                return;
            }

            AlarmManager am = (AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                call.resolve();
                return;
            }

            Intent intent = new Intent(getContext(), SessionEndAlarmReceiver.class);
            intent.setAction(SessionEndAlarmReceiver.ACTION_SESSION_END);
            int requestCode = SessionEndAlarmReceiver.REQUEST_CODE_BASE + (deviceId.hashCode() & 0x7fffffff);
            PendingIntent pi = PendingIntent.getBroadcast(
                    getContext(),
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            am.cancel(pi);
            call.resolve();
        } catch (Throwable t) {
            t.printStackTrace();
            call.resolve();
        }
    }

    /**
     * يتحقق فيما إذا كان التطبيق مسموح له بجدولة تنبيهات دقيقة (Exact Alarms).
     * على أندرويد 12+ (API 31+) هذه الصلاحية قد يلغيها المستخدم يدويًا من الإعدادات.
     * على ما قبل API 31 ترجع true دائمًا لأن الصلاحية غير موجودة أصلًا.
     */
    @PluginMethod
    public void canScheduleExactAlarms(PluginCall call) {
        JSObject ret = new JSObject();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { // API 31+
                AlarmManager alarmManager = (AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
                ret.put("value", alarmManager != null && alarmManager.canScheduleExactAlarms());
            } else {
                ret.put("value", true);
            }
        } catch (Throwable t) {
            t.printStackTrace();
            ret.put("value", true);
        }
        call.resolve(ret);
    }

    /**
     * يفتح شاشة إعدادات النظام حيث يمكن للمستخدم منح صلاحية الـ Exact Alarms يدويًا.
     * لا يوجد نتيجة مباشرة، لذلك على الواجهة إعادة استدعاء canScheduleExactAlarms بعد العودة من الإعدادات.
     */
    @PluginMethod
    public void requestExactAlarmPermission(PluginCall call) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { // API 31+
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                intent.setData(Uri.parse("package:" + getContext().getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
        call.resolve();
    }

    /**
     * يتحقق فيما إذا كان التطبيق معفى من تحسين البطارية (Doze/Battery Optimization).
     * الشركات المصنعة (شاومي، هواوي، سامسونج...) تميل لقتل الخدمات/التنبيهات بالخلفية
     * حتى لو كانت الصلاحيات الرسمية ممنوحة، لذلك هذا الفحص إضافي ومهم جدًا عمليًا.
     */
    @PluginMethod
    public void isIgnoringBatteryOptimizations(PluginCall call) {
        JSObject ret = new JSObject();
        try {
            PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
            boolean ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getContext().getPackageName());
            ret.put("value", ignoring);
        } catch (Throwable t) {
            t.printStackTrace();
            ret.put("value", true);
        }
        call.resolve(ret);
    }

    /**
     * يطلب من المستخدم إعفاء التطبيق من تحسين البطارية عبر نافذة نظام مباشرة.
     */
    @PluginMethod
    public void requestIgnoreBatteryOptimizations(PluginCall call) {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getContext().getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
        } catch (Throwable t) {
            t.printStackTrace();
        }
        call.resolve();
    }

    /**
     * يحفظ ملف الصوت الذي اختاره المستخدم من جهازه داخل مساحة تخزين التطبيق الخاصة،
     * ثم ينشئ (أو يعيد إنشاء) قناة إشعار مخصصة "session_end_custom" مربوطة بهذا الملف
     * عبر FileProvider حتى يستطيع نظام الأندرويد قراءته وتشغيله كنغمة إشعار.
     */
    @PluginMethod
    public void saveCustomSound(PluginCall call) {
        try {
            String base64Data = call.getString("base64Data");
            String fileName = call.getString("fileName", "custom_sound.mp3");
            if (base64Data == null || base64Data.isEmpty()) {
                call.reject("لا يوجد بيانات صوت لحفظها");
                return;
            }

            // الاحتفاظ بامتداد الملف الأصلي فقط (mp3/wav/ogg...) لضمان تعرف النظام عليه بشكل صحيح
            String extension = "mp3";
            int dotIndex = fileName.lastIndexOf('.');
            if (dotIndex != -1 && dotIndex < fileName.length() - 1) {
                extension = fileName.substring(dotIndex + 1).toLowerCase();
            }

            byte[] audioBytes = Base64.decode(base64Data, Base64.DEFAULT);

            File soundsDir = new File(getContext().getFilesDir(), "custom_sounds");
            if (!soundsDir.exists()) {
                soundsDir.mkdirs();
            }

            // حذف أي ملف نغمة مخصصة قديم أولاً
            File[] oldFiles = soundsDir.listFiles();
            if (oldFiles != null) {
                for (File f : oldFiles) {
                    f.delete();
                }
            }

            File soundFile = new File(soundsDir, "custom_notification." + extension);
            try (FileOutputStream fos = new FileOutputStream(soundFile)) {
                fos.write(audioBytes);
            }

            Uri contentUri = FileProvider.getUriForFile(
                    getContext(),
                    getContext().getPackageName() + ".fileprovider",
                    soundFile
            );

            // منح صلاحية القراءة لنظام الإشعارات حتى يستطيع تشغيل الصوت من هذا الملف
            getContext().grantUriPermission("com.android.systemui", contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getContext().grantUriPermission("android", contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationManager manager = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
                if (manager != null) {
                    // حذف القناة القديمة أولاً لأن أندرويد لا يسمح بتغيير صوت قناة موجودة
                    manager.deleteNotificationChannel("session_end_custom");

                    AudioAttributes audioAttributes = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();

                    NotificationChannel channel = new NotificationChannel(
                            "session_end_custom",
                            "تنبيه انتهاء الجلسة (نغمة مخصصة)",
                            NotificationManager.IMPORTANCE_HIGH
                    );
                    channel.setDescription("إشعار بالنغمة المخصصة التي اخترتها من جهازك");
                    channel.setSound(contentUri, audioAttributes);
                    channel.enableVibration(true);
                    manager.createNotificationChannel(channel);
                }
            }

            JSObject ret = new JSObject();
            ret.put("success", true);
            call.resolve(ret);
        } catch (Throwable t) {
            t.printStackTrace();
            call.reject("فشل حفظ ملف الصوت المخصص: " + t.getMessage());
        }
    }

    /**
     * يبدأ سيرفر HTTP بسيط على الشبكة المحلية (WiFi) ليخدم وقت هذا الجهاز وحالة الوردية
     * للجهاز الآخر. يستخدمه الجهاز الرئيسي في "المزامنة الدقيقة" حتى يضبط الجهاز المستقبل
     * ساعته على ساعة الجهاز الرئيسي بدقة ميلي ثانية.
     * GET /time → {"t": <currentTimeMillis>}
     * GET /state?k=<key> → بيانات الوردية المضغوطة
     */
    @PluginMethod
    public void startTimeSyncServer(PluginCall call) {
        try {
            String state = call.getString("state", "");
            String key = call.getString("key", "");
            int port = call.getInt("port", DEFAULT_TIME_SERVER_PORT);
            int actualPort = startTimeServer(state, key, port);
            String ip = getDeviceIpAddress();
            if (ip == null || ip.isEmpty()) {
                JSObject ret = new JSObject();
                ret.put("success", false);
                ret.put("error", "تعذر تحديد عنوان الجهاز على الشبكة — تأكد من الاتصال بالواي فاي");
                call.resolve(ret);
                return;
            }

            JSObject ret = new JSObject();
            ret.put("success", true);
            ret.put("ip", ip);
            ret.put("port", actualPort);
            call.resolve(ret);
        } catch (Throwable t) {
            t.printStackTrace();
            JSObject ret = new JSObject();
            ret.put("success", false);
            ret.put("error", t.getMessage());
            call.resolve(ret);
        }
    }

    @PluginMethod
    public void stopTimeSyncServer(PluginCall call) {
        try {
            stopTimeServer();
        } catch (Throwable t) {
            t.printStackTrace();
        }
        JSObject ret = new JSObject();
        ret.put("success", true);
        call.resolve(ret);
    }

    private int startTimeServer(final String state, final String key, final int requestedPort) throws IOException {
        stopTimeServer();
        timeServerState = state;
        timeServerKey = key;
        try {
            timeServerSocket = new ServerSocket();
            timeServerSocket.setReuseAddress(true);
            timeServerSocket.bind(new InetSocketAddress(requestedPort));
        } catch (IOException e) {
            // المنفذ مشغول → استخدم منفذ تلقائي بدلاً من الفشل
            timeServerSocket = new ServerSocket(0);
        }
        final int actualPort = timeServerSocket.getLocalPort();
        timeServerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (timeServerSocket != null && !timeServerSocket.isClosed()) {
                    try {
                        Socket socket = timeServerSocket.accept();
                        handleTimeRequest(socket);
                    } catch (Throwable ignored) {
                        // socket closed or client error — keep serving
                    }
                }
            }
        }, "mrgamer-time-sync");
        timeServerThread.setDaemon(true);
        timeServerThread.start();
        return actualPort;
    }

    private void stopTimeServer() {
        try {
            if (timeServerSocket != null) {
                timeServerSocket.close();
            }
        } catch (Throwable ignored) {
        }
        timeServerSocket = null;
        timeServerThread = null;
    }

    private void handleTimeRequest(Socket socket) {
        try {
            socket.setSoTimeout(4000);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String requestLine = in.readLine();
            if (requestLine == null) {
                socket.close();
                return;
            }

            String[] parts = requestLine.split(" ");
            String target = parts.length > 1 ? parts[1] : "/";
            String path = target;
            String query = "";
            int qIdx = target.indexOf('?');
            if (qIdx != -1) {
                path = target.substring(0, qIdx);
                query = target.substring(qIdx + 1);
            }

            OutputStream out = socket.getOutputStream();
            if ("/time".equals(path)) {
                String body = "{\"t\":" + System.currentTimeMillis() + "}";
                writeHttpResponse(out, 200, "application/json", body);
            } else if ("/state".equals(path)) {
                if (timeServerKey.length() > 0 && timeServerKey.equals(getQueryParam(query, "k"))) {
                    writeHttpResponse(out, 200, "text/plain", timeServerState);
                } else {
                    writeHttpResponse(out, 403, "text/plain", "forbidden");
                }
            } else {
                writeHttpResponse(out, 404, "text/plain", "not found");
            }
            socket.close();
        } catch (Throwable ignored) {
            try {
                socket.close();
            } catch (Throwable ignored2) {
            }
        }
    }

    private void writeHttpResponse(OutputStream out, int code, String contentType, String body) throws IOException {
        String status = code == 200 ? "OK" : (code == 403 ? "Forbidden" : "Not Found");
        byte[] bytes = body.getBytes("UTF-8");
        String head = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Connection: close\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(bytes);
        out.flush();
    }

    private String getQueryParam(String query, String name) {
        if (query == null || query.isEmpty()) return null;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=");
            if (kv.length == 2 && kv[0].equals(name)) return kv[1];
        }
        return null;
    }

    /**
     * BLE time beacon (no-network clock sync).
     *
     * المزامنة بدون شبكة: الجهاز الرئيسي يبث إشارة بلوتوث تحمل وقت جلساته (ساعة الجلسة)،
     * والجهاز المستقبل يقيس فرق الساعة بدقة ميلي ثانية — بدون أي راوتر أو إنترنت.
     * GET البث: ManufacturerData 0xFFFF = [M,G,ver, sessionClockMs(8, BE)]
     */
    private BluetoothLeAdvertiser bleAdvertiser;
    private AdvertiseCallback bleAdvCallback;
    private volatile boolean beaconRunning = false;
    private Thread beaconThread;

    /**
     * الصلاحيات المطلوبة لمسح/بث البلوتوث حسب إصدار أندرويد:
     * - أندرويد 12+ (API 31+): BLUETOOTH_SCAN + BLUETOOTH_ADVERTISE + BLUETOOTH_CONNECT
     *   (لا حاجة لإذن الموقع بسبب neverForLocation)
     * - أندرويد 11 فما دون (API <= 30): ACCESS_FINE_LOCATION فقط
     *   (صلاحيات البلوتوث الجديدة غير موجودة أصلاً على هذه الإصدارات)
     */
    private String[] blePermissionsNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT
            };
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean hasBlePermissions() {
        String[] needed = blePermissionsNeeded();
        for (String perm : needed) {
            if (getContext().checkSelfPermission(perm) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    /**
     * يتحقق من منح صلاحيات البلوتوث المطلوبة (حسب إصدار أندرويد) دون فتح أي نافذة.
     */
    @PluginMethod
    public void checkBlePermission(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", hasBlePermissions());
        call.resolve(ret);
    }

    /**
     * يطلب صلاحيات البلوتوث المطلوبة (حسب إصدار أندرويد) من المستخدم.
     * عند اكتمال الرد يُستدعى blePermissionResult لإعادة الفحص والرد على الواجهة.
     */
    @PluginMethod
    public void requestBlePermission(PluginCall call) {
        if (hasBlePermissions()) {
            JSObject ret = new JSObject();
            ret.put("granted", true);
            call.resolve(ret);
            return;
        }
        String alias = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? "ble" : "location";
        requestPermissionForAlias(alias, call, "blePermissionResult");
    }

    @PermissionCallback
    public void blePermissionResult(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", hasBlePermissions());
        call.resolve(ret);
    }

    @PluginMethod
    public void startTimeBeacon(PluginCall call) {
        if (!hasBlePermissions()) {
            JSObject ret = new JSObject();
            ret.put("success", false);
            ret.put("error", "يجب قبول صلاحية البلوتوث حتى تعمل المزامنة بدون شبكة");
            call.resolve(ret);
            return;
        }
        try {
            double sessionOffsetMs = call.getDouble("sessionOffsetMs", 0.0);
            BluetoothManager bm = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
            if (adapter == null || !adapter.isEnabled()) {
                JSObject ret = new JSObject();
                ret.put("success", false);
                ret.put("error", "البلوتوث غير مفعّل — فعّل البلوتوث من إعدادات الجهاز ثم أعد المحاولة");
                call.resolve(ret);
                return;
            }
            bleAdvertiser = adapter.getBluetoothLeAdvertiser();
            if (bleAdvertiser == null) {
                JSObject ret = new JSObject();
                ret.put("success", false);
                ret.put("error", "هذا الجهاز لا يدعم بث إشارة البلوتوث");
                call.resolve(ret);
                return;
            }
            beaconRunning = true;
            bleAdvCallback = new AdvertiseCallback() {
                @Override
                public void onStartSuccess(AdvertiseSettings settingsInEffect) {}

                @Override
                public void onStartFailure(int errorCode) {}
            };
            beaconThread = new Thread(new Runnable() {
                @Override
                public void run() {
                    while (beaconRunning) {
                        try {
                            byte[] payload = buildBeaconPayload(sessionOffsetMs);
                            AdvertiseData data = new AdvertiseData.Builder()
                                    .setIncludeDeviceName(false)
                                    .addManufacturerData(0xFFFF, payload)
                                    .build();
                            AdvertiseSettings settings = new AdvertiseSettings.Builder()
                                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                                    .setConnectable(false)
                                    .build();
                            try {
                                bleAdvertiser.stopAdvertising(bleAdvCallback);
                            } catch (Throwable ignored) {}
                            bleAdvertiser.startAdvertising(settings, data, null, bleAdvCallback);
                        } catch (Throwable ignored) {
                            // أعد المحاولة في الدورة التالية
                        }
                        try {
                            Thread.sleep(300);
                        } catch (InterruptedException e) {
                            break;
                        }
                    }
                }
            }, "mrgamer-time-beacon");
            beaconThread.setDaemon(true);
            beaconThread.start();
            JSObject ret = new JSObject();
            ret.put("success", true);
            call.resolve(ret);
        } catch (Throwable t) {
            t.printStackTrace();
            JSObject ret = new JSObject();
            ret.put("success", false);
            ret.put("error", t.getMessage());
            call.resolve(ret);
        }
    }

    @PluginMethod
    public void stopTimeBeacon(PluginCall call) {
        stopBeaconInternal();
        JSObject ret = new JSObject();
        ret.put("success", true);
        call.resolve(ret);
    }

    private void stopBeaconInternal() {
        beaconRunning = false;
        if (beaconThread != null) {
            beaconThread.interrupt();
            beaconThread = null;
        }
        try {
            if (bleAdvertiser != null && bleAdvCallback != null) {
                bleAdvertiser.stopAdvertising(bleAdvCallback);
            }
        } catch (Throwable ignored) {}
        bleAdvertiser = null;
        bleAdvCallback = null;
    }

    private byte[] buildBeaconPayload(double sessionOffsetMs) {
        long sessionClockMs = System.currentTimeMillis() - Math.round(sessionOffsetMs);
        byte[] payload = new byte[11];
        payload[0] = 'M';
        payload[1] = 'G';
        payload[2] = 1; // version
        writeLongBE(payload, 3, sessionClockMs);
        return payload;
    }

    private void writeLongBE(byte[] arr, int offset, long value) {
        for (int i = 7; i >= 0; i--) {
            arr[offset + i] = (byte) (value & 0xFF);
            value >>= 8;
        }
    }

    private long readLongBE(byte[] arr, int offset) {
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (arr[offset + i] & 0xFF);
        }
        return value;
    }

    /**
     * الجهاز المستقبل: يمسح إشارة البلوتوث من الجهاز الرئيسي ويحسب فرق الساعة
     * (localNow − masterSessionClock). يأخذ أقل عينة (أقربها للصفر تأخيرًا)
     * لأن كل عينة فيها تأخير بث صغير موجب.
     */
    @PluginMethod
    public void scanTimeBeacon(PluginCall call) {
        if (!hasBlePermissions()) {
            JSObject ret = new JSObject();
            ret.put("success", false);
            ret.put("error", "يجب قبول صلاحية البلوتوث حتى تعمل المزامنة بدون شبكة");
            call.resolve(ret);
            return;
        }
        try {
            int durationMs = call.getInt("durationMs", 4500);
            BluetoothManager bm = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
            if (adapter == null || !adapter.isEnabled()) {
                JSObject ret = new JSObject();
                ret.put("success", false);
                ret.put("error", "البلوتوث غير مفعّل — فعّل البلوتوث من إعدادات الجهاز ثم أعد المحاولة");
                call.resolve(ret);
                return;
            }
            final BluetoothLeScanner scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                JSObject ret = new JSObject();
                ret.put("success", false);
                ret.put("error", "هذا الجهاز لا يدعم مسح البلوتوث");
                call.resolve(ret);
                return;
            }
            final List<Double> offsets = new ArrayList<>();
            final ScanCallback scanCallback = new ScanCallback() {
                @Override
                public void onScanResult(int callbackType, ScanResult result) {
                    try {
                        byte[] mfg = result.getScanRecord() != null
                                ? result.getScanRecord().getManufacturerSpecificData(0xFFFF)
                                : null;
                        if (mfg == null || mfg.length < 11) return;
                        if (mfg[0] != 'M' || mfg[1] != 'G') return;
                        long sessionClockMs = readLongBE(mfg, 3);
                        long recvElapsedNanos = result.getTimestampNanos();
                        long nowElapsedNanos = SystemClock.elapsedRealtimeNanos();
                        long nowWallMs = System.currentTimeMillis();
                        double recvWallMs = nowWallMs - (nowElapsedNanos - recvElapsedNanos) / 1_000_000.0;
                        offsets.add(recvWallMs - sessionClockMs);
                    } catch (Throwable ignored) {}
                }
            };
            final ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();
            final ScanFilter filter = new ScanFilter.Builder()
                    .setManufacturerData(0xFFFF, new byte[]{'M', 'G'})
                    .build();
            final Thread worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        scanner.startScan(Collections.singletonList(filter), settings, scanCallback);
                        try {
                            Thread.sleep(durationMs);
                        } catch (InterruptedException ignored) {}
                        scanner.stopScan(scanCallback);
                    } catch (Throwable ignored) {}
                    if (offsets.isEmpty()) {
                        JSObject ret = new JSObject();
                        ret.put("success", false);
                        ret.put("error", "لم يتم العثور على إشارة البلوتوث من الجهاز الرئيسي — تأكد أن البلوتوث مفعّل على الجهازين وأن الجهاز الرئيسي يبث الإشارة");
                        call.resolve(ret);
                        return;
                    }
                    double best = Double.MAX_VALUE;
                    for (double o : offsets) {
                        if (o < best) best = o;
                    }
                    JSObject ret = new JSObject();
                    ret.put("success", true);
                    ret.put("offsetMs", Math.round(best));
                    ret.put("samples", offsets.size());
                    call.resolve(ret);
                }
            }, "mrgamer-time-scan");
            worker.setDaemon(true);
            worker.start();
        } catch (Throwable t) {
            t.printStackTrace();
            JSObject ret = new JSObject();
            ret.put("success", false);
            ret.put("error", t.getMessage());
            call.resolve(ret);
        }
    }

    /**
     * يحصل على عنوان IPv4 للجهاز على الشبكة النشطة (واي فاي/إيثرنت/بيانات) بطريقة
     * تعمل على كل إصدارات أندرويد بدون أذونات إضافية (ConnectivityManager)،
     * مع الرجوع لـ WifiManager كخطة بديلة.
     */
    private String getDeviceIpAddress() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getContext().getApplicationContext()
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network active = cm.getActiveNetwork();
                if (active != null) {
                    LinkProperties lp = cm.getLinkProperties(active);
                    if (lp != null) {
                        for (LinkAddress addr : lp.getLinkAddresses()) {
                            InetAddress ia = addr.getAddress();
                            if (ia instanceof Inet4Address && !ia.isLoopbackAddress()) {
                                return ia.getHostAddress();
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
        // خطة بديلة: WifiManager (قد لا يعطي النتيجة على أندرويد 12+ بدون إذن الموقع)
        try {
            WifiManager wm = (WifiManager) getContext().getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                int ip = wm.getConnectionInfo().getIpAddress();
                if (ip != 0) {
                    return String.format(Locale.US, "%d.%d.%d.%d",
                            (ip & 0xff), (ip >> 8 & 0xff), (ip >> 16 & 0xff), (ip >> 24 & 0xff));
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
        // خطة بديلة ثالثة: فحص واجهات الشبكة مباشرة (بدون أي صلاحيات إضافية)
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (nif == null || !nif.isUp() || nif.isLoopback()) continue;
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress ia = addrs.nextElement();
                    if (ia instanceof Inet4Address && !ia.isLoopbackAddress() && !ia.isLinkLocalAddress()) {
                        return ia.getHostAddress();
                    }
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
        return "";
    }
}
