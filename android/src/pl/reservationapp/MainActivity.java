package pl.reservationapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;
import org.json.JSONException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Map;

public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/index.html";
    private static final int EXPORT = 1;
    private static final int IMPORT = 2;
    private static final String RELEASES =
        "https://raw.githubusercontent.com/Muchabzz/ReservationApp/main/dist/";
    private static final int MAX_BACKUP_BYTES = 16 * 1024 * 1024;
    private static final Map<String, String> MIME = Map.of(
        "/index.html", "text/html", "/style.css", "text/css",
        "/app.js", "text/javascript", "/manifest.webmanifest", "application/manifest+json",
        "/icon-192.png", "image/png", "/icon-512.png", "image/png"
    );
    private WebView web;
    private String pendingExport;
    private boolean foreground;
    private int offeredVersion;
    private final AtomicBoolean checkingUpdate = new AtomicBoolean();
    private final ConnectivityManager.NetworkCallback connectivity = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(Network network) {
            checkForUpdate();
        }
    };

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

    @Override
    protected void onStart() {
        super.onStart();
        foreground = true;
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(connectivity);
        checkForUpdate();
    }

    @Override
    protected void onStop() {
        foreground = false;
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(connectivity);
        super.onStop();
    }

    private void checkForUpdate() {
        if (!checkingUpdate.compareAndSet(false, true)) return;
        new Thread(() -> {
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(RELEASES + "android-version.json").openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setUseCaches(false);
                connection.setInstanceFollowRedirects(false);
                if (connection.getResponseCode() != 200) return;
                try (InputStream input = connection.getInputStream()) {
                    byte[] payload = new byte[4097];
                    int size = 0;
                    while (size < payload.length) {
                        int count = input.read(payload, size, payload.length - size);
                        if (count == -1) break;
                        size += count;
                    }
                    if (size == payload.length) return;
                    JSONObject release = new JSONObject(new String(payload, 0, size, StandardCharsets.UTF_8));
                    int versionCode = release.getInt("versionCode");
                    String versionName = release.getString("versionName");
                    long installedVersion = getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
                    if (versionCode > installedVersion && versionName.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) {
                        runOnUiThread(() -> offerUpdate(versionCode, versionName));
                    }
                }
            } catch (IOException | JSONException | android.content.pm.PackageManager.NameNotFoundException ignored) {
                // Local reservations remain available when the release feed cannot be reached.
            } finally {
                if (connection != null) connection.disconnect();
                checkingUpdate.set(false);
            }
        }, "check-for-update").start();
    }

    private void offerUpdate(int versionCode, String versionName) {
        if (!foreground || isFinishing() || offeredVersion >= versionCode) return;
        offeredVersion = versionCode;
        new AlertDialog.Builder(this)
            .setTitle("Dostępna aktualizacja")
            .setMessage("Wersja " + versionName + " jest gotowa do pobrania.")
            .setNegativeButton("Później", null)
            .setPositiveButton("Pobierz APK", (dialog, which) -> {
                Uri apk = Uri.parse(RELEASES + "dwa-domki-" + versionName + ".apk");
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, apk));
                } catch (ActivityNotFoundException error) {
                    message("Brak przeglądarki do pobrania aktualizacji.");
                }
            })
            .show();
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
