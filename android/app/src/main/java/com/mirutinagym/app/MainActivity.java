package com.mirutinagym.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.view.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/assets/web/index.html";
    private static final int NOTIFICATION_PERMISSION = 80, OPEN_BACKUP = 81, SAVE_BACKUP = 82;
    private WebView web; private ValueCallback<Uri[]> chooser; private String backupToSave;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC); AlarmScheduler.channels(this);
        web = new WebView(this); web.setBackgroundColor(Color.rgb(8,15,22)); setContentView(web);
        web.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) { android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); v.setPadding(bars.left,bars.top,bars.right,bars.bottom); }
            else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        WebSettings s = web.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(true); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW); s.setSupportMultipleWindows(false);
        web.addJavascriptInterface(new Bridge(), "NativeRest");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!"https".equals(u.getScheme()) || !HOST.equals(u.getHost()) || u.getPath() == null || !u.getPath().startsWith("/assets/") || u.getPath().contains("..")) return blocked();
                String file = u.getPath().substring("/assets/".length());
                try { String ext = MimeTypeMap.getFileExtensionFromUrl(u.toString()); String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext); if ("js".equals(ext)) mime = "text/javascript"; if (mime == null) mime = "application/octet-stream"; return new WebResourceResponse(mime, mime.startsWith("text/") || mime.contains("json") || mime.contains("svg") ? "UTF-8" : null, getAssets().open(file)); }
                catch (IOException e) { return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", java.util.Collections.emptyMap(), new ByteArrayInputStream(new byte[0])); }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl(); if ("https".equals(u.getScheme()) && HOST.equals(u.getHost())) return false;
                if (request.hasGesture() && "https".equals(u.getScheme())) openExternal(u);
                return true;
            }
            @Override public void onPageFinished(WebView view, String url) { updateStatus(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (chooser != null) chooser.onReceiveValue(null); chooser = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
                try { startActivityForResult(intent, OPEN_BACKUP); } catch (ActivityNotFoundException e) { chooser.onReceiveValue(null); chooser = null; }
                return true;
            }
        });
        web.loadUrl(HOME);
    }
    private WebResourceResponse blocked() { return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", java.util.Collections.emptyMap(), new ByteArrayInputStream(new byte[0])); }
    private void openExternal(Uri uri) { if (!"https".equals(uri.getScheme()) || uri.getHost() == null) return; try { startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)); } catch (ActivityNotFoundException ignored) { } }
    private void updateStatus() { if (web != null) web.evaluateJavascript("window.dispatchEvent(new Event('nativealarmstatus'));", null); }
    private void exactSettings() {
        if (Build.VERSION.SDK_INT >= 31 && !AlarmScheduler.exactAllowed(this)) {
            try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); } catch (ActivityNotFoundException ignored) { }
        } else updateStatus();
    }
    @Override protected void onResume() { super.onResume(); if (web != null) { web.onResume(); updateStatus(); } }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == NOTIFICATION_PERMISSION && grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) exactSettings();
        updateStatus();
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == OPEN_BACKUP && chooser != null) { chooser.onReceiveValue(resultCode == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null); chooser = null; }
        if (requestCode == SAVE_BACKUP) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && backupToSave != null) try (OutputStream out = getContentResolver().openOutputStream(data.getData())) { if (out != null) out.write(backupToSave.getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { }
            backupToSave = null;
        }
    }
    private void backDefault() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override public void onBackPressed() { web.evaluateJavascript("(function(){var d=document.getElementById('photoViewer');if(d&&d.open){d.close();return true;}return false;})()", handled -> { if (!"true".equals(handled)) backDefault(); }); }
    @Override protected void onDestroy() { if (chooser != null) chooser.onReceiveValue(null); if (web != null) { web.removeJavascriptInterface("NativeRest"); web.destroy(); web = null; } super.onDestroy(); }
    public final class Bridge {
        @JavascriptInterface public String status() { return AlarmScheduler.status(MainActivity.this); }
        @JavascriptInterface public void sync(String json, boolean enabled) { if (json != null && json.length() < 100000) AlarmScheduler.sync(MainActivity.this, json, enabled); }
        @JavascriptInterface public void requestAccess() { runOnUiThread(() -> { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION); else exactSettings(); }); }
        @JavascriptInterface public void testAlarm() { AlarmScheduler.test(MainActivity.this); }
        @JavascriptInterface public void previewSound() { runOnUiThread(() -> { if (AlarmScheduler.ready(MainActivity.this)) startForegroundService(new Intent(MainActivity.this, AlarmSoundService.class).putExtra("label", "Prueba de sonido")); }); }
        @JavascriptInterface public void openSoundSettings() { runOnUiThread(() -> { Intent intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID, AlarmScheduler.CHANNEL); try { startActivity(intent); } catch (ActivityNotFoundException ignored) { } }); }
        @JavascriptInterface public void openLink(String url) { if (url == null || url.length() > 5000) return; runOnUiThread(() -> openExternal(Uri.parse(url))); }
        @JavascriptInterface public void exportBackup(String json) { if (json == null || json.length() > 5000000) return; runOnUiThread(() -> { backupToSave = json; Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "mi-rutina-gym-respaldo.json"); try { startActivityForResult(i, SAVE_BACKUP); } catch (ActivityNotFoundException e) { backupToSave = null; } }); }
    }
}
