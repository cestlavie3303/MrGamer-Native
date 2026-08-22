package com.mrgamer.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private static final int CAMERA_PERMISSION_REQUEST = 7829;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ActiveDevicesPlugin.class);
        super.onCreate(savedInstanceState);
        makeFullScreen();
        setupWebViewPermissions();
        requestCameraPermissionIfNeeded();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            makeFullScreen();
        }
    }

    /**
     * يطلب إذن الكاميرا على مستوى Android (runtime permission) قبل أي استخدام في الويب.
     * هذا يضمن أن getUserMedia سيعمل في الـ WebView بدون مشاكل على كل إصدارات أندرويد.
     */
    private void requestCameraPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.CAMERA},
                        CAMERA_PERMISSION_REQUEST);
            }
        }
    }

    /**
     * يسمح للـ WebView بمنح إذن الكاميرا لمحتوى الويب (Html5Qrcode).
     *
     * على Android 16+، طلب إذن الكاميرا من JavaScript (getUserMedia) يمر عبر
     * WebChromeClient.onPermissionRequest. بدون هذا التعامل، الطلب يُرفض تلقائياً
     * فيظهر الشاشة السوداء للكاميرا.
     *
     * نحتفظ بالـ WebChromeClient الأصلي لـ Capacitor ونضيف عليه تعامل الإذن فقط
     * حتى لا ينكسر الجسر بين الجافاسكربت والأندرويد.
     */
    private void setupWebViewPermissions() {
        try {
            WebView webView = getBridge().getWebView();
            if (webView != null) {
                final WebChromeClient existingClient = webView.getWebChromeClient();
                webView.setWebChromeClient(new WebChromeClient() {
                    @Override
                    public void onPermissionRequest(final PermissionRequest request) {
                        runOnUiThread(() -> {
                            try {
                                request.grant(request.getResources());
                            } catch (Throwable ignored) {}
                        });
                    }

                    // Forward all other callbacks to the original Capacitor client
                    // so the bridge between JavaScript and native code keeps working.
                    @Override
                    public void onReceivedTitle(WebView view, String title) {
                        if (existingClient != null) {
                            existingClient.onReceivedTitle(view, title);
                        }
                    }

                    @Override
                    public void onProgressChanged(WebView view, int newProgress) {
                        if (existingClient != null) {
                            existingClient.onProgressChanged(view, newProgress);
                        }
                    }

                    @Override
                    public boolean onConsoleMessage(android.webkit.ConsoleMessage consoleMessage) {
                        if (existingClient != null) {
                            return existingClient.onConsoleMessage(consoleMessage);
                        }
                        return super.onConsoleMessage(consoleMessage);
                    }

                    @Override
                    public void onCloseWindow(WebView window) {
                        if (existingClient != null) {
                            existingClient.onCloseWindow(window);
                        }
                    }

                    @Override
                    public boolean onCreateWindow(WebView view, boolean isDialog,
                            boolean isUserGesture, android.os.Message resultMsg) {
                        if (existingClient != null) {
                            return existingClient.onCreateWindow(view, isDialog, isUserGesture, resultMsg);
                        }
                        return super.onCreateWindow(view, isDialog, isUserGesture, resultMsg);
                    }

                    @Override
                    public void onPermissionRequestCanceled(PermissionRequest request) {
                        if (existingClient != null) {
                            existingClient.onPermissionRequestCanceled(request);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void makeFullScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            final WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
            );
        }
    }
}
