package br.com.rovan.offline;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.view.View;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.graphics.Insets;
import androidx.webkit.WebViewAssetLoader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** Shared native shell. All application content is served from the APK. */
public abstract class OfflineActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final int PICK_FILE = 2101, SAVE_JSON = 2102, LOCATION = 2103, OPEN_PDF = 2104;
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private Uri cameraUri;
    private String pendingJson;
    private GeolocationPermissions.Callback geoCallback;
    private String geoOrigin;

    protected abstract String appFolder();
    protected abstract String appTitle();

    private boolean localUrl(Uri uri) {
        return "https".equals(uri.getScheme()) && HOST.equals(uri.getHost())
                && uri.getPath() != null && uri.getPath().startsWith("/assets/" + appFolder() + "/");
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(7, 26, 51));
        webView = new WebView(this);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(progress, new FrameLayout.LayoutParams(-1, 6));
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setUserAgentString(settings.getUserAgentString() + " ROVAN-Android/1.1.0");
        webView.setBackgroundColor(Color.rgb(238, 243, 247));
        webView.addJavascriptInterface(new AppBridge(), "Android");
        WebViewAssetLoader assets = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (localUrl(request.getUrl())) {
                    WebResourceResponse result = assets.shouldInterceptRequest(request.getUrl());
                    if (result != null) return result;
                }
                // Never fall back to the internet for a missing local file or external resource.
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                        Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (localUrl(uri)) {
                    if (uri.getPath().endsWith(".pdf")) {
                        openGuide(uri.getPath().substring("/assets/".length()));
                        return true;
                    }
                    return false;
                }
                if (request.isForMainFrame() && ("https".equals(uri.getScheme())
                        || "mailto".equals(uri.getScheme()) || "tel".equals(uri.getScheme()))) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
                    catch (Exception error) { message("Não há um aplicativo para abrir este link."); }
                }
                return true;
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int value) {
                progress.setProgress(value);
                progress.setVisibility(value < 100 ? View.VISIBLE : View.GONE);
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (!origin.equals("https://" + HOST)) { callback.invoke(origin, false, false); return; }
                if (locationAllowed()) callback.invoke(origin, true, false);
                else {
                    geoCallback = callback;
                    geoOrigin = origin;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION);
                }
            }
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                cameraUri = null;
                Intent pick = params.createIntent();
                Intent chooser = Intent.createChooser(pick, "Selecionar arquivo");
                boolean images = false;
                for (String type : params.getAcceptTypes()) images |= type.startsWith("image/");
                if (images && appFolder().equals("campo")) {
                    try {
                        File directory = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                        File photo = File.createTempFile("ROVAN_", ".jpg", directory);
                        cameraUri = FileProvider.getUriForFile(OfflineActivity.this, getPackageName() + ".fileprovider", photo);
                        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
                        camera.setClipData(ClipData.newRawUri("Foto ROVAN", cameraUri));
                        camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
                    } catch (Exception error) { cameraUri = null; }
                }
                try { startActivityForResult(chooser, PICK_FILE); }
                catch (Exception error) {
                    fileCallback.onReceiveValue(null); fileCallback = null;
                    message("Não foi possível abrir o seletor de arquivos.");
                }
                return true;
            }
        });
        webView.setDownloadListener((url, agent, disposition, mime, length) -> {
            Uri uri = Uri.parse(url);
            if (localUrl(uri) && uri.getPath().endsWith(".pdf")) openGuide(uri.getPath().substring("/assets/".length()));
        });
        if (saved == null || webView.restoreState(saved) == null)
            webView.loadUrl("https://" + HOST + "/assets/" + appFolder() + "/index.html");
    }

    private boolean locationAllowed() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void message(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }

    private void saveJson(String name, String json) {
        if (pendingJson != null) { message("Conclua ou cancele o salvamento anterior."); return; }
        pendingJson = json;
        String clean = name == null ? "ROVAN-backup.json" : name.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!clean.endsWith(".json")) clean += ".json";
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.addCategory(Intent.CATEGORY_OPENABLE);
        save.setType("application/json");
        save.putExtra(Intent.EXTRA_TITLE, clean);
        try { startActivityForResult(save, SAVE_JSON); }
        catch (Exception error) { pendingJson = null; message("Não foi possível escolher onde salvar o backup."); }
    }

    private void openGuide(String assetPath) {
        try {
            File guides = new File(getCacheDir(), "guides");
            if (!guides.exists() && !guides.mkdirs()) throw new java.io.IOException("guides");
            File target = new File(guides, "Guia_ROVAN_Tecnico_em_Campo.pdf");
            try (java.io.InputStream input = getAssets().open(assetPath);
                 java.io.FileOutputStream output = new java.io.FileOutputStream(target)) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", target);
            Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(Intent.createChooser(intent, "Abrir guia PDF"), OPEN_PDF);
        } catch (Exception error) { message("Não foi possível abrir o guia. Verifique se há um leitor de PDF no aparelho."); }
    }

    private void printPage() {
        PrintManager manager = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        manager.print(appTitle(), webView.createPrintDocumentAdapter(appTitle()), new PrintAttributes.Builder().build());
    }

    public class AppBridge {
        @JavascriptInterface public boolean isNativeApp() { return true; }
        @JavascriptInterface public void saveJson(String name, String json) { runOnUiThread(() -> OfflineActivity.this.saveJson(name, json)); }
        @JavascriptInterface public void printPage() { runOnUiThread(() -> OfflineActivity.this.printPage()); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_FILE && fileCallback != null) {
            Uri[] selected = null;
            if (result == RESULT_OK) {
                selected = WebChromeClient.FileChooserParams.parseResult(result, data);
                if (selected == null && cameraUri != null) {
                    try (android.os.ParcelFileDescriptor photo = getContentResolver().openFileDescriptor(cameraUri, "r")) {
                        if (photo != null && photo.getStatSize() > 0) selected = new Uri[]{cameraUri};
                    } catch (Exception ignored) { }
                }
            }
            fileCallback.onReceiveValue(selected); fileCallback = null; cameraUri = null;
        } else if (request == SAVE_JSON) {
            if (result == RESULT_OK && data != null && data.getData() != null && pendingJson != null) {
                try (OutputStream output = getContentResolver().openOutputStream(data.getData())) {
                    if (output == null) throw new java.io.IOException("output");
                    output.write(pendingJson.getBytes(StandardCharsets.UTF_8));
                    message("Backup salvo no local escolhido.");
                } catch (Exception error) { message("Não foi possível salvar o backup."); }
            }
            pendingJson = null;
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == LOCATION && geoCallback != null) {
            geoCallback.invoke(geoOrigin, locationAllowed(), false); geoCallback = null;
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) { webView.saveState(state); super.onSaveInstanceState(state); }
    @Override public void onBackPressed() { if (webView.canGoBack()) webView.goBack(); else super.onBackPressed(); }
}
