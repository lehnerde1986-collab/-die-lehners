package de.lehner.familienapp;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.os.Environment;
import android.util.Base64;
import java.io.FileOutputStream;
import java.io.OutputStream;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;

public class MainActivity extends Activity {
    static final String HOME = "https://lehnerde1986-collab.github.io/-die-lehners/";
    static final String HOST = "lehnerde1986-collab.github.io";
    static final String PATH = "/-die-lehners";
    static final String CH = "erinnerungen";
    static final int REQ_FILE = 11, REQ_CAM = 12, REQ_SPEECH = 13, REQ_NOTIF = 14, REQ_MIC = 15;
    static volatile boolean resumed = false;
    static volatile String openChat = "";
    static volatile MainActivity inst;
    /** Die App im Hintergrund holt den neuen Stand sofort, nicht erst beim nächsten Öffnen. */
    static void nachladen() {
        MainActivity a = inst; if (a == null || a.web == null) return;
        try { a.js("window.__lhPull&&window.__lhPull()"); } catch (Exception ignored) {}
    }
    static void flushWidget() {
        MainActivity a = inst;
        if (a == null || a.web == null) return;
        try { a.runOnUiThread(() -> a.js("window.__wgFlush&&window.__wgFlush()")); } catch (Exception ignored) {}
    }
    PermissionRequest micReq;
    String pendingOpen;
    boolean loaded = false;

    WebView web;
    ValueCallback<Uri[]> fileCb;
    Uri camUri;

    /** Einmal fragen, ob Android die App vom Energiesparen ausnehmen darf – sonst kommen Erinnerungen auf Samsung oft nicht an. */
    void askBattery() {
        try {
            if (Build.VERSION.SDK_INT < 23) return;
            if (!getSharedPreferences(LevaAlarm.RPREF, MODE_PRIVATE).getBoolean("on", false)) return;
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
            android.content.SharedPreferences rp = getSharedPreferences(LevaAlarm.RPREF, MODE_PRIVATE);
            long last = rp.getLong("bat_ask", 0);
            if (System.currentTimeMillis() - last < 7 * 86400000L) return;
            rp.edit().putLong("bat_ask", System.currentTimeMillis()).apply();
            startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {}
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        inst = this;
        makeChannel();
        Push.makeChannel(this);
        Push.fetchToken(this);
        pendingOpen = getIntent() != null ? getIntent().getStringExtra("open") : null;
        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUserAgentString(s.getUserAgentString() + " FamilienApp/" + version());
        web.addJavascriptInterface(new Bridge(), "LHApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String p = u.getPath() == null ? "" : u.getPath();
                if ("https".equals(u.getScheme()) && HOST.equals(u.getHost()) && p.startsWith(PATH)) return false;
                openExternal(u.toString());
                return true;
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                loaded = true;
                deliverOpen();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                runOnUiThread(() -> {
                    boolean audio = false;
                    for (String res : r.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) audio = true;
                    if (!audio) { r.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        micReq = r;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                    }
                });
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                boolean images = true;
                for (String t : p.getAcceptTypes()) if (t != null && t.length() > 0 && !t.startsWith("image")) images = false;
                if (images && p.isCaptureEnabled() && openCamera()) return true;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(images ? "image/*" : "*/*");
                if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try { startActivityForResult(Intent.createChooser(i, images ? "Foto wählen" : "Datei wählen"), REQ_FILE); }
                catch (ActivityNotFoundException e) { fileCb = null; return false; }
                return true;
            }
        });
        if (b != null) web.restoreState(b); else web.loadUrl(HOME);
    }

    boolean openCamera() {
        try {
            File dir = new File(getCacheDir(), "cam");
            dir.mkdirs();
            File f = new File(dir, "foto_" + System.currentTimeMillis() + ".jpg");
            camUri = FileProvider.getUriForFile(this, "de.lehner.familienapp.files", f);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, camUri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_CAM);
            return true;
        } catch (Exception e) {
            camUri = null;
            return false;
        }
    }

    String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "1"; }
    }

    void openExternal(String url) {
        try {
            Intent i = url.startsWith("intent:") ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Konnte den Link nicht öffnen", Toast.LENGTH_SHORT).show();
        }
    }

    void js(String code) { runOnUiThread(() -> web.evaluateJavascript(code, null)); }

    void makeChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CH, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH);
            c.enableVibration(true);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }

    boolean notifAllowed() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        return ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).areNotificationsEnabled();
    }

    @Override protected void onResume() { super.onResume(); askBattery(); resumed = true; web.onResume(); js("window.__lhResume&&window.__lhResume()"); }
    @Override protected void onPause() { resumed = false; try { web.evaluateJavascript("window.__wgNow&&window.__wgNow()", null); } catch (Exception ignored) {} web.onPause(); super.onPause(); }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String o = i != null ? i.getStringExtra("open") : null;
        if (o != null) { pendingOpen = o; deliverOpen(); }
    }

    void deliverOpen() {
        if (!loaded || pendingOpen == null) return;
        final String o = pendingOpen;
        pendingOpen = null;
        web.postDelayed(() -> web.evaluateJavascript("(function t(n){if(window.lhOpen){lhOpen(" + JSONObject.quote(o) + ")}else if(n<40)setTimeout(function(){t(n+1)},250)})(0)", null), 400);
    }
    @Override protected void onDestroy() { if (inst == this) inst = null; super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); web.saveState(o); }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.lvBack&&window.lvBack())?1:0", r -> {
            if ("1".equals(r)) return;
            if (web.canGoBack()) web.goBack(); else moveTaskToBack(true);
        });
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == REQ_MIC) {
            if (micReq != null) {
                if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) micReq.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else micReq.deny();
                micReq = null;
            }
            return;
        }
        if (req == REQ_NOTIF) js("window.__lhPerm&&window.__lhPerm('" + (notifAllowed() ? "granted" : "denied") + "')");
        else super.onRequestPermissionsResult(req, perms, res);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_CAM && fileCb != null) {
            fileCb.onReceiveValue(res == RESULT_OK && camUri != null ? new Uri[]{camUri} : null);
            fileCb = null;
            return;
        }
        if (req == REQ_FILE && fileCb != null) {
            Uri[] out = null;
            if (res == RESULT_OK && data != null) {
                ClipData cd = data.getClipData();
                if (cd != null && cd.getItemCount() > 0) {
                    ArrayList<Uri> l = new ArrayList<>();
                    for (int i = 0; i < cd.getItemCount(); i++) l.add(cd.getItemAt(i).getUri());
                    out = l.toArray(new Uri[0]);
                } else if (data.getData() != null) out = new Uri[]{data.getData()};
            }
            fileCb.onReceiveValue(out);
            fileCb = null;
            return;
        }
        if (req == REQ_SPEECH) {
            String t = "";
            if (res == RESULT_OK && data != null) {
                ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (r != null && !r.isEmpty()) t = r.get(0);
            }
            if (t.length() > 0) js("window.__lhSpeech&&window.__lhSpeech(" + JSONObject.quote(t) + ")");
            else js("window.__lhSpeech&&window.__lhSpeech('','no-speech')");
            return;
        }
        super.onActivityResult(req, res, data);
    }

    class Bridge {
        @JavascriptInterface public String version() { return MainActivity.this.version(); }
        @JavascriptInterface public void setIcon(String v) {
            try {
                int want = 0;
                try { want = Integer.parseInt(v == null || v.isEmpty() ? "0" : v); } catch (Exception e) { want = 0; }
                if (want < 0 || want > 6) want = 0;
                PackageManager pm = getPackageManager();
                String pkg = getPackageName();
                android.content.ComponentName on = new android.content.ComponentName(pkg, pkg + ".Ic" + want);
                if (pm.getComponentEnabledSetting(on) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return;
                if (want == 0 && pm.getComponentEnabledSetting(on) == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
                    boolean other = false;
                    for (int i = 1; i <= 6; i++) if (pm.getComponentEnabledSetting(new android.content.ComponentName(pkg, pkg + ".Ic" + i)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) other = true;
                    if (!other) return;
                }
                pm.setComponentEnabledSetting(on, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
                for (int i = 0; i <= 6; i++) {
                    if (i == want) continue;
                    pm.setComponentEnabledSetting(new android.content.ComponentName(pkg, pkg + ".Ic" + i), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                }
            } catch (Exception ignored) { }
        }
        @JavascriptInterface public void haptic() {
            try {
                android.os.Vibrator v = Build.VERSION.SDK_INT >= 31
                    ? ((android.os.VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator()
                    : (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v == null || !v.hasVibrator()) return;
                if (Build.VERSION.SDK_INT >= 29) v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK));
                else v.vibrate(android.os.VibrationEffect.createOneShot(22, 200));
            } catch (Exception ignored) { }
        }
        @JavascriptInterface public String widgetQueue() { return TodoWidget.takeQueue(getApplicationContext()); }
        @JavascriptInterface public String widgetActs() { return TodoWidget.takeActs(getApplicationContext()); }
        @JavascriptInterface public void widgetPhoto(String key, String url) { WidgetPhotos.store(getApplicationContext(), key, url); }
        @JavascriptInterface public void calWidget(String json) {
            try {
                int tr = new JSONObject(json).optInt("tr", 0);
                synchronized (CalData.class) { getSharedPreferences(TodoWidget.PREF, MODE_PRIVATE).edit().putString("cal", json).commit(); }
                CalData.setGlobal(getApplicationContext(), tr);
                CalData.refreshEverything(getApplicationContext());
            } catch (Exception ignored) {}
        }
        @JavascriptInterface public void widget(String json) {
            try {
                int tr = new JSONObject(json).optInt("tr", 0);
                getSharedPreferences(TodoWidget.PREF, MODE_PRIVATE).edit().putString("days", json).commit();
                CalData.setGlobal(getApplicationContext(), tr);
                TodoWidget.pruneQueue(getApplicationContext(), json);
                TodoWidget.refreshAll(getApplicationContext());
                LevaAlarm.kick(getApplicationContext());
            } catch (Exception ignored) {}
        }
        @JavascriptInterface public void remindOn(boolean on) {
            android.content.SharedPreferences rp = getSharedPreferences(LevaAlarm.RPREF, MODE_PRIVATE);
            boolean was = rp.getBoolean("on", false);
            rp.edit().putBoolean("on", on).apply();
            if (was != on) LevaAlarm.kick(getApplicationContext());
        }
        @JavascriptInterface public boolean overlayOk() { return Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(MainActivity.this); }
        @JavascriptInterface public void overlayAsk() {
            runOnUiThread(() -> { try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception e) { try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) {} } });
        }
        @JavascriptInterface public void openUrl(String url) { runOnUiThread(() -> openExternal(url)); }

        @JavascriptInterface public void listen(String lang) {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang == null || lang.isEmpty() ? "de-DE" : lang);
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Sprich jetzt …");
                try { startActivityForResult(i, REQ_SPEECH); }
                catch (ActivityNotFoundException e) { js("window.__lhSpeech&&window.__lhSpeech('','service-not-allowed')"); }
            });
        }

        @JavascriptInterface public String notifPerm() { return notifAllowed() ? "granted" : "default"; }

        @JavascriptInterface public void askNotif() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
                else js("window.__lhPerm&&window.__lhPerm('" + (notifAllowed() ? "granted" : "denied") + "')");
            });
        }

        @JavascriptInterface public void notify(String title, String body, String tag) {
            if (!notifAllowed()) return;
            Intent open = new Intent(MainActivity.this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(MainActivity.this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(MainActivity.this, CH) : new Notification.Builder(MainActivity.this);
            nb.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
              .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi);
            int id = (tag == null || tag.isEmpty()) ? (int) (System.currentTimeMillis() & 0xfffffff) : tag.hashCode();
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(id, nb.build());
        }

        @JavascriptInterface public String pushToken() { return Push.prefs(MainActivity.this).getString("tok", ""); }
        @JavascriptInterface public void setPushKey(String jwk) { Push.prefs(MainActivity.this).edit().putString("pk", jwk == null ? "" : jwk).apply(); }
        @JavascriptInterface public void setOpen(String chat) { openChat = chat == null ? "" : chat; }
        @JavascriptInterface public void clearNotif(String tag) { ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(tag.hashCode()); }
        @JavascriptInterface public void setBadge(int n) { Push.setBadge(MainActivity.this, n); }
        @JavascriptInterface public boolean saveFile(String b64, String name, String mime) {
            try {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Familien APP");
                    Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                    if (u == null) return false;
                    try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(data); }
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Familien APP");
                    dir.mkdirs();
                    try (FileOutputStream o = new FileOutputStream(new File(dir, name))) { o.write(data); }
                }
                return true;
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface public void shareImage(String b64, String name, String mime) {
            try {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                File dir = new File(getCacheDir(), "share"); dir.mkdirs();
                File f = new File(dir, name == null || name.isEmpty() ? "foto.jpg" : name.replaceAll("[^A-Za-z0-9._-]", "_"));
                try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
                Uri u = FileProvider.getUriForFile(MainActivity.this, "de.lehner.familienapp.files", f);
                Intent s = new Intent(Intent.ACTION_SEND).setType(mime == null || mime.isEmpty() ? "image/jpeg" : mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent ch = Intent.createChooser(s, "Foto teilen").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> { try { startActivity(ch); } catch (Exception ignored) {} });
            } catch (Exception ignored) {}
        }

        @JavascriptInterface public void setBar(String css) {
            runOnUiThread(() -> {
                try {
                    int c;
                    String v = css == null ? "" : css.trim();
                    if (v.startsWith("rgb")) {
                        String[] p = v.substring(v.indexOf('(') + 1, v.indexOf(')')).split(",");
                        if (p.length >= 4 && Float.parseFloat(p[3].trim()) < 0.5f) return;
                        c = Color.rgb(Math.round(Float.parseFloat(p[0].trim())), Math.round(Float.parseFloat(p[1].trim())), Math.round(Float.parseFloat(p[2].trim())));
                    } else c = Color.parseColor(v);
                    getWindow().setStatusBarColor(c);
                    getWindow().setNavigationBarColor(c);
                    double lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                    View d = getWindow().getDecorView();
                    int f = d.getSystemUiVisibility();
                    if (lum > 0.6) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    else f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                    d.setSystemUiVisibility(f);
                } catch (Exception ignored) {}
            });
        }
    }
}
