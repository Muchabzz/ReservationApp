package pl.reservationapp;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/index.html";
    private static final int EXPORT = 1;
    private static final int IMPORT = 2;
    private static final int MAX_BACKUP_BYTES = 16 * 1024 * 1024;
    private static final Map<String, String> MIME = Map.of(
        "/index.html", "text/html", "/style.css", "text/css",
        "/app.js", "text/javascript", "/manifest.webmanifest", "application/manifest+json",
        "/icon-192.png", "image/png", "/icon-512.png", "image/png"
    );
    private WebView web;
    private String pendingExport;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null) pendingExport = saved.getString("pendingExport");
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new BackupBridge(), "AndroidBackup");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !HOME.equals(request.getUrl().toString());
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String mime = MIME.get(uri.getPath() == null ? "" : uri.getPath());
                if ("https".equals(uri.getScheme()) && HOST.equals(uri.getHost()) && mime != null) {
                    try {
                        return new WebResourceResponse(mime, mime.startsWith("image/") ? null : "UTF-8",
                            getAssets().open(uri.getPath().substring(1)));
                    } catch (IOException ignored) {
                        // Fall through to the same response used for unavailable assets.
                    }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                    Map.of(), new ByteArrayInputStream(new byte[0]));
            }
        });
        setContentView(web);
        web.loadUrl(HOME);
    }

    private final class BackupBridge {
        @JavascriptInterface
        public void exportData(String json) {
            runOnUiThread(() -> {
                pendingExport = json;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "dwa-domki.json");
                startActivityForResult(intent, EXPORT);
            });
        }

        @JavascriptInterface
        public void importData() {
            runOnUiThread(() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        // Export can be retried when Android terminates the activity.
        if (pendingExport != null && pendingExport.length() < 100_000) {
            out.putString("pendingExport", pendingExport);
        }
        super.onSaveInstanceState(out);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (request == EXPORT) {
            String json = pendingExport;
            pendingExport = null;
            if (uri != null) writeBackup(uri, json);
        } else if (request == IMPORT && uri != null) {
            readBackup(uri);
        }
    }

    private void writeBackup(Uri uri, String json) {
        if (json == null) {
            message("Ponów zapis kopii danych.");
            return;
        }
        new Thread(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException();
                out.write(json.getBytes(StandardCharsets.UTF_8));
            } catch (IOException | SecurityException error) {
                message("Nie udało się zapisać kopii.");
                return;
            }
            message("Kopia zapisana.");
        }).start();
    }

    private void readBackup(Uri uri) {
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                if (input == null) throw new IOException();
                byte[] chunk = new byte[8192];
                int count;
                while ((count = input.read(chunk)) != -1) {
                    if (buffer.size() + count > MAX_BACKUP_BYTES) throw new IOException();
                    buffer.write(chunk, 0, count);
                }
                String json = JSONObject.quote(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
                runOnUiThread(() -> web.evaluateJavascript("window.restoreAndroidBackup(" + json + ")", null));
            } catch (IOException | SecurityException error) {
                message("Nie udało się odczytać kopii.");
            }
        }).start();
    }

    private void message(String text) {
        runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_SHORT).show());
    }
}
