package com.hoanglk.offlinescanner;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    private final ActivityResultLauncher<String[]> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (filePathCallback != null) {
                    Uri[] result = uris != null ? uris.toArray(new Uri[0]) : null;
                    filePathCallback.onReceiveValue(result);
                    filePathCallback = null;
                }
            });

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (webView != null) webView.reload();
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }

        webView = findViewById(R.id.scannerWebView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        webView.addJavascriptInterface(new NativeDownloader(), "AndroidDownloader");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                String bridgeJs =
                        "(function(){" +
                        "  if (window.__scanHooked) return; window.__scanHooked = true;" +
                        "  const origClick = HTMLAnchorElement.prototype.click;" +
                        "  HTMLAnchorElement.prototype.click = function() {" +
                        "    const href = this.getAttribute('href') || '';" +
                        "    const name = this.getAttribute('download') || 'scan-export';" +
                        "    if (href.startsWith('data:') && window.AndroidDownloader) {" +
                        "      window.AndroidDownloader.saveDataUrl(href, name);" +
                        "      return;" +
                        "    }" +
                        "    if (href.startsWith('blob:') && window.AndroidDownloader) {" +
                        "      fetch(href).then(r => r.blob()).then(b => {" +
                        "        const reader = new FileReader();" +
                        "        reader.onloadend = () => window.AndroidDownloader.saveDataUrl(reader.result, name);" +
                        "        reader.readAsDataURL(b);" +
                        "      });" +
                        "      return;" +
                        "    }" +
                        "    return origClick.apply(this, arguments);" +
                        "  };" +
                        "})();";
                view.evaluateJavascript(bridgeJs, null);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> request.grant(request.getResources()));
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                fileChooserLauncher.launch(new String[]{"image/*"});
                return true;
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimeType, long contentLength) {
                String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
                if (url != null && url.startsWith("data:")) {
                    saveBase64ToDownloads(url, fileName);
                } else {
                    Toast.makeText(MainActivity.this, "Đang xuất: " + fileName, Toast.LENGTH_SHORT).show();
                }
            }
        });

        webView.loadUrl("file:///android_asset/www/index.html");
    }

    public class NativeDownloader {
        @JavascriptInterface
        public void saveDataUrl(String dataUrl, String fileName) {
            runOnUiThread(() -> saveBase64ToDownloads(dataUrl, fileName));
        }
    }

    private void saveBase64ToDownloads(String dataUrl, String fileName) {
        try {
            int commaIdx = dataUrl.indexOf(',');
            if (commaIdx < 0) return;
            String header = dataUrl.substring(0, commaIdx);
            String base64Data = dataUrl.substring(commaIdx + 1);
            byte[] bytes = Base64.decode(base64Data, Base64.DEFAULT);

            String mime = "application/octet-stream";
            int colon = header.indexOf(':');
            int semi = header.indexOf(';');
            if (colon >= 0 && semi > colon) {
                mime = header.substring(colon + 1, semi);
            }

            String safeName = (fileName == null || fileName.trim().isEmpty()) ? "scan-export" : fileName.trim();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                values.put(MediaStore.Downloads.MIME_TYPE, mime);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os != null) os.write(bytes);
                    }
                }
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, safeName);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(bytes);
                }
            }

            Toast.makeText(this, "Đã lưu vào Downloads: " + safeName, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Lỗi lưu tệp: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
