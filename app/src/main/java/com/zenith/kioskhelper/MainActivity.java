package com.zenith.kioskhelper;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.util.Locale;

/**
 * 어르신 키오스크 도우미 (심플 버전) - 네이티브 Android WebView 래퍼.
 *
 * - assets/index.html 을 WebViewAssetLoader 로 https://appassets.androidplatform.net/assets/index.html 에서
 *   제공하므로 Chromium WebView 가 보안 컨텍스트(https)로 인식해 getUserMedia(카메라)가 동작합니다.
 * - 카메라 권한(CAMERA)을 런타임으로 요청하고 onPermissionRequest 에서 RESOURCE_VIDEO_CAPTURE 를 허용합니다.
 * - TextToSpeech(한국어)를 window.AndroidTTS.speak(text, rate) / stop() 로 노출합니다.
 * - <input type="file" accept="image/*" capture="environment"> 용 사진 선택기(카메라 촬영 + 갤러리)를 처리합니다.
 */
public class MainActivity extends AppCompatActivity {

    private static final String APP_URL = "https://appassets.androidplatform.net/assets/index.html";
    private static final String ASSET_HOST = "appassets.androidplatform.net";

    private static final int REQ_CAMERA = 1001;
    private static final int REQ_FILE_CHOOSER = 1002;

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsInitFailed = false;
    private String pendingSpeakText = null;
    private float pendingSpeakRate = 1.0f;

    private PermissionRequest pendingPermissionRequest = null;
    private ValueCallback<Uri[]> filePathCallback = null;
    private Uri pendingCameraUri = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        try {
            getWindow().setStatusBarColor(Color.parseColor("#0b46c8"));
        } catch (Exception ignored) {
        }

        initTts();

        webView = findViewById(R.id.webview);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        webView.setBackgroundColor(Color.parseColor("#eff4ff"));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    WebResourceResponse response = assetLoader.shouldInterceptRequest(request.getUrl());
                    if (response != null) {
                        return response;
                    }
                } catch (Exception ignored) {
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) {
                    return false;
                }
                if (ASSET_HOST.equals(uri.getHost())) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handlePermissionRequest(request);
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                return openImageChooser(callback);
            }
        });

        webView.addJavascriptInterface(new TtsBridge(), "AndroidTTS");

        // 카메라 권한은 앱을 켜자마자 미리 물어봅니다.
        if (!hasCameraPermission()) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }

        webView.loadUrl(APP_URL);
    }

    /* ================= 카메라 권한 · WebView onPermissionRequest ================= */

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void handlePermissionRequest(PermissionRequest request) {
        if (request == null) {
            return;
        }
        boolean wantsVideo = false;
        String[] resources = request.getResources();
        if (resources != null) {
            for (String resource : resources) {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                    wantsVideo = true;
                    break;
                }
            }
        }
        if (!wantsVideo) {
            // 마이크 등 이 앱에 필요 없는 권한 요청은 거부합니다.
            try {
                request.deny();
            } catch (Exception ignored) {
            }
            return;
        }
        if (hasCameraPermission()) {
            try {
                request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            } catch (Exception ignored) {
            }
        } else {
            pendingPermissionRequest = request;
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_CAMERA) {
            return;
        }
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        PermissionRequest request = pendingPermissionRequest;
        pendingPermissionRequest = null;
        if (request != null) {
            try {
                if (granted) {
                    request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
                } else {
                    request.deny();
                }
            } catch (Exception ignored) {
            }
        }
    }

    /* ================= 네이티브 한국어 TTS 브리지 (window.AndroidTTS) ================= */

    private void initTts() {
        try {
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        try {
                            int result = tts.setLanguage(Locale.KOREAN);
                            if (result == TextToSpeech.LANG_MISSING_DATA
                                    || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts.setLanguage(Locale.getDefault());
                            }
                            tts.setSpeechRate(0.8f);
                            ttsReady = true;
                        } catch (Exception e) {
                            ttsInitFailed = true;
                            return;
                        }
                        if (pendingSpeakText != null) {
                            String text = pendingSpeakText;
                            float rate = pendingSpeakRate;
                            pendingSpeakText = null;
                            speakInternal(text, rate);
                        }
                    } else {
                        ttsInitFailed = true;
                    }
                }
            });
        } catch (Exception e) {
            tts = null;
            ttsInitFailed = true;
        }
    }

    private void speakInternal(final String text, final float rate) {
        if (tts == null || !ttsReady) {
            return;
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    float r = rate;
                    if (Float.isNaN(r) || r < 0.4f) {
                        r = 0.4f;
                    }
                    if (r > 1.6f) {
                        r = 1.6f;
                    }
                    tts.setSpeechRate(r);
                    tts.stop();
                    Bundle params = new Bundle();
                    params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params,
                                "kiosk-" + System.currentTimeMillis());
                    } else {
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params);
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    private class TtsBridge {
        @JavascriptInterface
        public void speak(String text, double rate) {
            String safeText = text == null ? "" : text;
            float safeRate = (float) rate;
            if (!ttsReady) {
                if (ttsInitFailed || tts == null) {
                    return;
                }
                pendingSpeakText = safeText;
                pendingSpeakRate = safeRate;
                return;
            }
            speakInternal(safeText, safeRate);
        }

        @JavascriptInterface
        public void stop() {
            pendingSpeakText = null;
            if (tts != null) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            tts.stop();
                        } catch (Exception ignored) {
                        }
                    }
                });
            }
        }
    }

    /* ================= 사진 찍어 안내받기: <input type="file"> 선택기 ================= */

    private boolean openImageChooser(ValueCallback<Uri[]> callback) {
        if (filePathCallback != null) {
            try {
                filePathCallback.onReceiveValue(null);
            } catch (Exception ignored) {
            }
        }
        filePathCallback = callback;
        pendingCameraUri = null;

        Intent cameraIntent = null;
        try {
            File dir = new File(getCacheDir(), "captures");
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            File out = new File(dir, "photo_" + System.currentTimeMillis() + ".jpg");
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", out);
            cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            cameraIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            cameraIntent.setClipData(ClipData.newRawUri("photo", uri));
            if (cameraIntent.resolveActivity(getPackageManager()) == null) {
                cameraIntent = null;
            } else {
                pendingCameraUri = uri;
            }
        } catch (Exception e) {
            cameraIntent = null;
            pendingCameraUri = null;
        }

        Intent galleryIntent = new Intent(Intent.ACTION_GET_CONTENT);
        galleryIntent.addCategory(Intent.CATEGORY_OPENABLE);
        galleryIntent.setType("image/*");

        Intent chooser = new Intent(Intent.ACTION_CHOOSER);
        Intent primary = cameraIntent != null ? cameraIntent : galleryIntent;
        chooser.putExtra(Intent.EXTRA_TITLE, "키오스크 화면 찍기");
        if (cameraIntent != null) {
            chooser.putExtra(Intent.EXTRA_INTENT, cameraIntent);
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{galleryIntent});
        } else {
            chooser.putExtra(Intent.EXTRA_INTENT, galleryIntent);
        }

        try {
            startActivityForResult(chooser, REQ_FILE_CHOOSER);
            return true;
        } catch (Exception e) {
            filePathCallback = null;
            pendingCameraUri = null;
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER) {
            return;
        }
        ValueCallback<Uri[]> callback = filePathCallback;
        filePathCallback = null;
        Uri result = null;
        if (resultCode == Activity.RESULT_OK) {
            if (data != null && data.getData() != null) {
                result = data.getData();
            } else if (pendingCameraUri != null) {
                result = pendingCameraUri;
            }
        }
        pendingCameraUri = null;
        if (callback != null) {
            try {
                callback.onReceiveValue(result == null ? null : new Uri[]{result});
            } catch (Exception ignored) {
            }
        }
    }

    /* ================= 생명주기 ================= */

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) {
            try {
                webView.onPause();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            try {
                webView.onResume();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
        if (webView != null) {
            try {
                webView.loadUrl("about:blank");
                webView.destroy();
            } catch (Exception ignored) {
            }
            webView = null;
        }
        super.onDestroy();
    }
}
