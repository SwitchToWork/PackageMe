package com.packageme.installer;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.LruCache;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String URL = "file:///android_asset/www/index.html";

    /** True in OverlayActivity: a floating window for share / open-with instead of the whole app. */
    protected boolean isOverlay() { return false; }
    private static final int PICK_REQ = 91;

    private WebView web;
    private volatile boolean webReady = false;   // the page has called ready()
    private Intent pendingIntent;                // an intent that arrived before the page was up
    private String gateId;                 // job waiting for the device-credential prompt
    private volatile boolean netAllowed = false;
    private final Net.Cancel dlCancel = new Net.Cancel();
    private String lastFrom = null;
    private final ExecutorService bg = Executors.newFixedThreadPool(2);
    private final LruCache<String, String> icons = new LruCache<String, String>(512);

    private final Bus.Sink sink = new Bus.Sink() {
        public void emit(String json) {
            final String js = "window.packageme&&window.packageme.event(" + json.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") + ")";
            runOnUiThread(new Runnable() { public void run() { if (web != null) web.evaluateJavascript(js, null); } });
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Journal.init(this);
        try {
            if (isOverlay() && getSharedPreferences("packageme_prefs", MODE_PRIVATE).getBoolean("quietOverlay", false)) {
                /* the profile installs by notification: this window has nothing to show, so it stays invisible */
                getWindow().setBackgroundDrawableResource(android.R.color.transparent);
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.alpha = 0f; lp.dimAmount = 0f;
                getWindow().setAttributes(lp);
            }
        } catch (Throwable ignored) { }
        Adb.init(this);
        try { rikka.shizuku.ShizukuProvider.enableMultiProcessSupport(false); } catch (Throwable ignored) { }
        Shell.onShizukuResult(new Shell.SzResult() {
            public void on(boolean granted) {
                try {
                    JSONObject e = new JSONObject();
                    e.put("t", "shizukuState");
                    e.put("granted", granted);
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }
        });
        Pkg.sweep(this);
        InstallService.ensureChannels(this);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        /* pictures from the Hall of Fame are served through our own provider; without this every one of them
           was silently blocked, which is why no face ever appeared */
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);

        int startBg = getSharedPreferences("packageme_boot", MODE_PRIVATE).getInt("bg",
                (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES ? Color.BLACK : Color.parseColor("#F2F2F2"));
        if (isOverlay()) {
            /* transparent window + a dim the system draws, so the app behind stays visible and the
               overlay is on screen from the first frame, before the page has painted */
            web.setBackgroundColor(Color.TRANSPARENT);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            /* no FLAG_DIM_BEHIND: the system scrim picked up a tint. The page draws its own black dim. */
            try { getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND); } catch (Throwable ignored) { }
        } else {
            web.setBackgroundColor(startBg);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(startBg));
        }

        web.addJavascriptInterface(new Native(), "PackageMe");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                if (isOverlay()) {
                    v.setBackgroundColor(Color.TRANSPARENT);
                    getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                }
                if (!webReady) { webReady = true; replayPendingIntent(); }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                String sc = u.getScheme() == null ? "" : u.getScheme();
                if ("http".equals(sc) || "https".equals(sc)) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                    return true;
                }
                return false;
            }
        });
        setContentView(web);

        if (Build.VERSION.SDK_INT >= 33) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1); } catch (Throwable ignored) { }
        }
        web.loadUrl(isOverlay() ? URL + "?overlay=1" : URL);
        /* the page is not loaded yet: hold the intent until it says it is ready, otherwise the
           "analyzing"/"analyzed" events are written into a page that cannot hear them */
        Intent start = getIntent();
        if (start != null) pendingIntent = start;
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (webReady) handleIntent(i); else pendingIntent = i;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Shizuku / permission state may have changed while we were away.
        if (web != null) web.evaluateJavascript("window.packageme&&window.packageme.event({t:'resume'})", null);
    }

    @Override
    protected void onDestroy() {
        Bus.detach(sink);
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent ev) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            web.evaluateJavascript("(window.packagemeBack&&window.packagemeBack())?1:0", new ValueCallback<String>() {
                public void onReceiveValue(String v) { if (!"1".equals(v)) finish(); }
            });
            return true;
        }
        return super.onKeyDown(keyCode, ev);
    }

    // ------------------------------------------------------------------ incoming files
    private void handleIntent(Intent i) {
        if (i == null) return;
        String a = i.getAction();
        if (a == null) return;
        if (Intent.ACTION_DELETE.equals(a) || "android.intent.action.UNINSTALL_PACKAGE".equals(a)) {
            Uri d = i.getData();
            if (d != null && "package".equals(d.getScheme())) {
                try {
                    JSONObject e = new JSONObject();
                    e.put("t", "uninstallRequest"); e.put("pkg", d.getSchemeSpecificPart());
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }
            return;
        }
        final List<Uri> uris = new ArrayList<Uri>();
        lastFrom = null;
        try {
            Uri ref = getReferrer();
            if (ref != null && "android-app".equals(ref.getScheme()) && !getPackageName().equals(ref.getHost())) lastFrom = ref.getHost();
            if (lastFrom == null) { String cp = i.getStringExtra("android.intent.extra.CALLING_PACKAGE"); if (cp != null && !getPackageName().equals(cp)) lastFrom = cp; }
        } catch (Throwable ignored) { }
        if (Intent.ACTION_VIEW.equals(a) || "android.intent.action.INSTALL_PACKAGE".equals(a)) {
            Uri d = i.getData();
            if (d != null && ("http".equals(d.getScheme()) || "https".equals(d.getScheme()))) { startLinkDownload(d.toString()); return; }
            if (d != null) uris.add(d);
        } else if (Intent.ACTION_SEND.equals(a)) {
            String txt = i.getStringExtra(Intent.EXTRA_TEXT);
            if (txt != null && i.getParcelableExtra(Intent.EXTRA_STREAM) == null) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(txt);
                if (m.find()) { startLinkDownload(m.group()); return; }
            }
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(a)) {
            ArrayList<Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (l != null) uris.addAll(l);
        }
        if (uris.isEmpty() && i.getClipData() != null && !Intent.ACTION_MAIN.equals(a)) {
            for (int k = 0; k < i.getClipData().getItemCount(); k++) {
                Uri u = i.getClipData().getItemAt(k).getUri();
                if (u != null) uris.add(u);
            }
        }
        if (!uris.isEmpty()) analyzeUris(uris, "intent");
    }


    /** Enables the launcher alias that matches {@code theme} and disables the other three. */
    private void applyLauncherIcon(String theme) {
        final String[] names = {"light", "dark", "material", "pitch"};
        String want = theme == null ? "material" : theme.toLowerCase(java.util.Locale.ROOT);
        if (!java.util.Arrays.asList(names).contains(want)) want = "material";
        PackageManager pm = getPackageManager();
        for (String n : names) {
            String cls = "Icon" + Character.toUpperCase(n.charAt(0)) + n.substring(1);
            android.content.ComponentName cn = new android.content.ComponentName(this, getPackageName() + "." + cls);
            int state = n.equals(want)
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            try {
                if (pm.getComponentEnabledSetting(cn) != state)
                    pm.setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
            } catch (Throwable t) {
                Journal.add("icon switch failed for " + cls + ": " + t.getMessage());
            }
        }
    }

    /** Hands the held intent to the page once it can hear the events. */
    private void replayPendingIntent() {
        final Intent held = pendingIntent;
        pendingIntent = null;
        if (held == null) return;
        runOnUiThread(new Runnable() { public void run() { handleIntent(held); } });
    }

    private void emitUnlock(String id, boolean ok) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "unlock");
            o.put("id", id == null ? "" : id);
            o.put("ok", ok);
            Bus.emit(o.toString());
        } catch (Throwable ignored) { }
    }

    private void analyzeUris(final List<Uri> uris, final String src) {
        Bus.emit("{\"t\":\"analyzing\",\"src\":\"" + src + "\"}");
        final String from = lastFrom;
        bg.execute(new Runnable() {
            public void run() {
                try {
                    File slot = Pkg.newSlot(MainActivity.this);
                    List<File> files = new ArrayList<File>();
                    for (Uri u : uris) {
                        File f = copyUri(u, slot);
                        if (f != null) files.add(f);
                    }
                    Originals.remember(slot, uris);
                    finishAnalysis(files, slot, src, from);
                } catch (Throwable t) { analysisFailed(src, t); }
            }
        });
    }

    private void finishAnalysis(List<File> files, File slot, String src, String from) {
        JSONObject ev = new JSONObject();
        try {
            if (files.isEmpty()) {
                ev.put("t", "analyzed"); ev.put("src", src); ev.put("groups", new JSONArray());
                ev.put("error", "That file could not be read. Try sharing it instead.");
                Bus.emit(ev.toString());
                return;
            }
            List<Pkg.Group> gs = Pkg.analyze(MainActivity.this, files, slot);
            JSONArray arr = new JSONArray();
            for (Pkg.Group g : gs) arr.put(Pkg.toJson(MainActivity.this, g));
            ev.put("t", "analyzed"); ev.put("src", src); ev.put("groups", arr);
            if (from != null) ev.put("from", from);
            if (gs.isEmpty()) ev.put("error", "No installable package was found in that file.");
            Journal.add("analyzed " + src + ": " + gs.size() + " package(s)");
            Bus.emit(ev.toString());
        } catch (Throwable t) { analysisFailed(src, t); }
    }

    private void analysisFailed(String src, Throwable t) {
        try {
            JSONObject ev = new JSONObject();
            ev.put("t", "analyzed"); ev.put("src", src); ev.put("groups", new JSONArray());
            ev.put("error", "Could not read the file: " + t.getMessage());
            Bus.emit(ev.toString());
        } catch (Throwable ignored) { }
    }

    /** Download a package from a shared / typed https link (only when network access is switched on in settings). */
    private void startLinkDownload(final String url) {
        if (!netAllowed) {
            try { JSONObject e = new JSONObject(); e.put("t", "linkBlocked"); e.put("url", url); Bus.emit(e.toString()); } catch (Throwable ignored) { }
            return;
        }
        Bus.emit("{\"t\":\"analyzing\",\"src\":\"link\"}");
        dlCancel.on = false;
        final String from = lastFrom;
        bg.execute(new Runnable() {
            public void run() {
                try {
                    File slot = Pkg.newSlot(MainActivity.this);
                    File f = Net.download(slot, url, new Net.Cb() {
                        public void progress(int pct, long done, long total) {
                            try { JSONObject e = new JSONObject(); e.put("t", "dlprogress"); e.put("pct", pct); e.put("done", done); e.put("total", total); Bus.emit(e.toString()); } catch (Throwable ignored) { }
                        }
                    }, dlCancel);
                    List<File> files = new ArrayList<File>(); files.add(f);
                    Journal.add("downloaded " + f.getName());
                    finishAnalysis(files, slot, "link", from);
                } catch (Throwable t) { Journal.add("download failed: " + t.getMessage()); analysisFailed("link", t); }
            }
        });
    }

    private File copyUri(Uri u, File dir) throws Exception {
        String name = null;
        if ("file".equals(u.getScheme())) {
            name = new File(u.getPath()).getName();
        } else {
            Cursor c = null;
            try {
                c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Throwable ignored) { } finally { if (c != null) c.close(); }
        }
        if (name == null || name.length() == 0) name = "package_" + System.currentTimeMillis() + ".apk";
        name = name.trim().replaceAll("[^A-Za-z0-9._-]", "_");
        /* A display name like "app.apk " used to become "app.apk_", which lost the extension and made the
           analyser treat the APK as an archive to unpack — the file then "contained no package". */
        name = name.replaceAll("[._]+$", "");
        if (name.length() == 0) name = "package_" + System.currentTimeMillis();
        String lowerName = name.toLowerCase(java.util.Locale.ROOT);
        if (!(lowerName.endsWith(".apk") || lowerName.endsWith(".apks") || lowerName.endsWith(".xapk")
                || lowerName.endsWith(".apkm") || lowerName.endsWith(".zip") || lowerName.endsWith(".apk.gz"))) {
            name = name + ".apk";
        }
        File out = new File(dir, name);
        int n = 1;
        while (out.exists()) out = new File(dir, (n++) + "_" + name);
        InputStream in = getContentResolver().openInputStream(u);
        if (in == null) return null;
        OutputStream os = new FileOutputStream(out);
        try {
            byte[] buf = new byte[64 * 1024]; int r;
            while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        } finally { in.close(); os.close(); }
        /* an empty stream means the provider gave us nothing — say that, don't call it a bad package */
        if (out.length() == 0) { try { out.delete(); } catch (Throwable ignored) { } return null; }
        return out;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == Gate.REQ) {
            String id = gateId;
            gateId = null;
            emitUnlock(id, res == RESULT_OK);
            return;
        }
        if (req != PICK_REQ) return;
        if (res != RESULT_OK || data == null) { Bus.emit("{\"t\":\"pickCancelled\"}"); return; }
        List<Uri> uris = new ArrayList<Uri>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) uris.add(data.getData());
        if (!uris.isEmpty()) analyzeUris(uris, "picker");
    }

    // ------------------------------------------------------------------ the bridge
    private class Native {

                /** Upload the package to VirusTotal, watch the analysis, and answer with the finished report. */
        @JavascriptInterface
        public void vtUpload(final String id, final String pkg) {
            bg.execute(new Runnable() { public void run() {
                try {
                    final File apk = new File(getPackageManager().getApplicationInfo(pkg, 0).sourceDir);
                    final String key = getSharedPreferences("packageme_prefs", MODE_PRIVATE).getString("vtKey", "");
                    final JSONObject h = Security.hashes(apk);
                    if (key == null || key.trim().length() < 20) {
                        /* no key: the file still goes somewhere public, keylessly, and the link is shown */
                        final String[] link = new String[1];
                        final Security.Sink sink0 = new Security.Sink() {
                            public void step(String msg, int pct) {
                                try {
                                    JSONObject e = new JSONObject();
                                    e.put("t", "vtUp"); e.put("id", id); e.put("msg", msg); e.put("pct", pct);
                                    Bus.emit(e.toString());
                                } catch (Throwable ignored) { }
                            }
                            public void done(JSONObject report) { }
                            public void fail(String msg) {
                                try {
                                    JSONObject e = new JSONObject();
                                    e.put("t", "vtDone"); e.put("id", id); e.put("ok", false); e.put("msg", msg);
                                    Bus.emit(e.toString());
                                } catch (Throwable ignored) { }
                            }
                        };
                        link[0] = Security.uploadGofile(apk, sink0);
                        JSONObject e = new JSONObject();
                        e.put("t", "vtDone"); e.put("id", id);
                        if (link[0] != null) { e.put("ok", true); e.put("link", link[0]); e.put("hashes", h); }
                        else { e.put("ok", false); e.put("msg", "Upload failed"); }
                        Bus.emit(e.toString());
                        return;
                    }
                    Security.uploadAndWatch(apk, key, h.optString("sha256"), new Security.Sink() {
                        public void step(String msg, int pct) {
                            try {
                                JSONObject e = new JSONObject();
                                e.put("t", "vtUp"); e.put("id", id); e.put("msg", msg); e.put("pct", pct);
                                Bus.emit(e.toString());
                            } catch (Throwable ignored) { }
                        }
                        public void done(JSONObject report) {
                            try {
                                JSONObject e = new JSONObject();
                                e.put("t", "vtDone"); e.put("id", id); e.put("ok", true);
                                e.put("pkg", pkg); e.put("hashes", h); e.put("vt", report);
                                Bus.emit(e.toString());
                            } catch (Throwable ignored) { }
                        }
                        public void fail(String msg) {
                            try {
                                /* the key was refused or limited: upload keylessly rather than stopping here */
                                final String[] link = new String[1];
                                final Security.Sink self = this;
                                link[0] = Security.uploadGofile(apk, new Security.Sink() {
                                    public void step(String m, int pct) {
                                        try {
                                            JSONObject e = new JSONObject();
                                            e.put("t", "vtUp"); e.put("id", id); e.put("msg", m); e.put("pct", pct);
                                            Bus.emit(e.toString());
                                        } catch (Throwable ignored) { }
                                    }
                                    public void done(JSONObject report) { }
                                    public void fail(String m2) {
                                        try {
                                            JSONObject e = new JSONObject();
                                            e.put("t", "vtDone"); e.put("id", id); e.put("ok", false); e.put("msg", msg);
                                            Bus.emit(e.toString());
                                        } catch (Throwable ignored) { }
                                    }
                                });
                                JSONObject e = new JSONObject();
                                e.put("t", "vtDone"); e.put("id", id);
                                if (link[0] != null) { e.put("ok", true); e.put("link", link[0]); e.put("hashes", h); }
                                else { e.put("ok", false); e.put("msg", msg); }
                                Bus.emit(e.toString());
                            } catch (Throwable ignored) { }
                        }
                    });
                } catch (Throwable t) {
                    try {
                        JSONObject e = new JSONObject();
                        e.put("t", "vtDone"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage()));
                        Bus.emit(e.toString());
                    } catch (Throwable ignored) { }
                }
            }});
        }

        /* ---- VirusTotal: hash the file, ask the real API ---- */
        /** Scan the file the user actually picked — not the installed copy, which can be a different APK. */
        @JavascriptInterface
        public void secCheckPath(final String id, final String path, final String label) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    File apk = new File(path == null ? "" : path);
                    if (!apk.exists() || !apk.canRead()) {
                        e.put("t", "secResult"); e.put("id", id); e.put("ok", false);
                        e.put("msg", "That file cannot be read"); Bus.emit(e.toString()); return;
                    }
                    JSONObject h = Security.hashes(apk);
                    String key = getSharedPreferences("packageme_prefs", MODE_PRIVATE).getString("vtKey", "");
                    JSONObject vt = Security.virustotal(h.optString("sha256"), key);
                    e.put("t", "secResult"); e.put("id", id); e.put("ok", true);
                    e.put("pkg", label == null ? apk.getName() : label);
                    e.put("file", apk.getName());
                    e.put("hashes", h); e.put("vt", vt);
                } catch (Throwable t) {
                    try { e.put("t", "secResult"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /** Scan an installed app's own base APK (the Scan tab). */
        @JavascriptInterface
        public void secCheck(final String id, final String pkg) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    File apk = null;
                    try { apk = new File(getPackageManager().getApplicationInfo(pkg, 0).sourceDir); } catch (Throwable ignored) { }
                    if (apk == null || !apk.exists()) {
                        e.put("t", "secResult"); e.put("id", id); e.put("ok", false);
                        e.put("msg", "That package has no file on disk"); Bus.emit(e.toString()); return;
                    }
                    JSONObject h = Security.hashes(apk);
                    String key = getSharedPreferences("packageme_prefs", MODE_PRIVATE).getString("vtKey", "");
                    JSONObject vt = Security.virustotal(h.optString("sha256"), key);
                    e.put("t", "secResult"); e.put("id", id); e.put("ok", true);
                    e.put("pkg", pkg); e.put("hashes", h); e.put("vt", vt);
                } catch (Throwable t) {
                    try { e.put("t", "secResult"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        @JavascriptInterface
        public void setVtKey(String k) { getSharedPreferences("packageme_prefs", MODE_PRIVATE).edit().putString("vtKey", k == null ? "" : k.trim()).apply(); }

        /** A plain notification, used when an update is found while the app is in the background. */
        @JavascriptInterface
        public void notifyUpdate(final String title, final String text) {
            try {
                String ch = "updates";
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                    if (nm.getNotificationChannel(ch) == null)
                        nm.createNotificationChannel(new android.app.NotificationChannel(ch, "Updates", android.app.NotificationManager.IMPORTANCE_DEFAULT));
                }
                android.app.Notification.Builder b = android.os.Build.VERSION.SDK_INT >= 26
                        ? new android.app.Notification.Builder(MainActivity.this, ch) : new android.app.Notification.Builder(MainActivity.this);
                b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                 .setContentTitle(title == null ? "Update available" : title)
                 .setContentText(text == null ? "" : text)
                 .setAutoCancel(true);
                android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                nm.notify(9001, b.build());
                Journal.add("update notification: " + title);
            } catch (Throwable t) { Journal.add("update notification failed: " + t); }
        }

@JavascriptInterface
        public void ready() {
            Bus.attach(sink);
            webReady = true;
            replayPendingIntent();
        }

        @JavascriptInterface
        public String info() {
            try {
                JSONObject o = new JSONObject();
                o.put("sdk", Build.VERSION.SDK_INT); o.put("release", Build.VERSION.RELEASE);
                o.put("brand", Build.BRAND); o.put("model", Build.MODEL); o.put("abi", Build.SUPPORTED_ABIS[0]);
                o.put("pkg", getPackageName());
                try { o.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName); }
                catch (Throwable t) { o.put("version", "1.4.1"); }
                o.put("canInstall", Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls());
                return o.toString();
            } catch (Throwable t) { return "{}"; }
        }

        @JavascriptInterface
        public String auth() {
            try {
                JSONObject o = new JSONObject();
                JSONObject sz = new JSONObject();
                o.put("priv", Installer.isPrivileged(MainActivity.this));
                o.put("installGranted", checkSelfPermission("android.permission.INSTALL_PACKAGES")
                        == android.content.pm.PackageManager.PERMISSION_GRANTED);
                sz.put("lib", Shell.shizukuLibPresent());
                sz.put("running", Shell.shizukuRunning());
                sz.put("granted", Shell.shizukuGranted());
                sz.put("installed", isInstalled("moe.shizuku.privileged.api"));
                o.put("shizuku", sz);
                Boolean r = Shell.rootCached();
                o.put("root", r == null ? "unknown" : (r ? "yes" : "no"));
                o.put("dhizuku", isInstalled("com.rosan.dhizuku"));
                o.put("canInstall", Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls());
                o.put("isDefault", isDefaultInstaller());
                o.put("privileged", checkSelfPermission("android.permission.INSTALL_PACKAGES") == PackageManager.PERMISSION_GRANTED);
                return o.toString();
            } catch (Throwable t) { return "{}"; }
        }

        @JavascriptInterface
        public void checkRoot() {
            bg.execute(new Runnable() { public void run() {
                boolean ok = Shell.rootAvailable(true);
                Bus.emit("{\"t\":\"root\",\"ok\":" + ok + "}");
            }});
        }

        @JavascriptInterface public void shizukuRequest() { Shell.shizukuRequest(); }

        /** Asks Shizuku for permission only when it is running and not granted: this is the prompt. */
        @JavascriptInterface
        public void shizukuAuto() {
            bg.execute(new Runnable() { public void run() {
                try {
                    if (!Shell.shizukuRunning() || Shell.shizukuGranted()) return;
                    Shell.shizukuRequest();
                } catch (Throwable ignored) { }
            }});
        }

        /** Hides the three-button / gesture navigation bar and the status bar, or brings them back. */
        @JavascriptInterface
        public void immersive(final boolean on) {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 30) {
                        android.view.Window w = getWindow();
                        w.setDecorFitsSystemWindows(!on);
                        android.view.WindowInsetsController c = w.getInsetsController();
                        if (c != null) {
                            if (on) { c.hide(android.view.WindowInsets.Type.navigationBars()); c.setSystemBarsBehavior(
                                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
                            else { c.show(android.view.WindowInsets.Type.navigationBars()); }
                        }
                    } else {
                        android.view.View v = getWindow().getDecorView();
                        if (on) v.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                        else v.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                    }
                } catch (Throwable t) { Journal.add("immersive: " + t); }
            }});
        }

        @JavascriptInterface
        public void pick() {
            runOnUiThread(new Runnable() { public void run() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "application/vnd.android.package-archive", "application/zip", "application/octet-stream",
                        "application/vnd.apkm", "application/xapk-package-archive", "application/x-apks", "*/*"});
                try { startActivityForResult(i, PICK_REQ); } catch (Exception e) { Bus.emit("{\"t\":\"pickCancelled\"}"); }
            }});
        }

        @JavascriptInterface
        public void install(final String json) {
            try {
                Installer.Job j = Installer.parse(MainActivity.this, new JSONObject(json));
                InstallService.enqueue(MainActivity.this, j);
            } catch (Throwable t) {
                try {
                    JSONObject e = new JSONObject(json);
                    JSONObject r = new JSONObject();
                    r.put("t", "result"); r.put("id", e.optString("id")); r.put("ok", false);
                    r.put("code", "BAD_REQUEST"); r.put("msg", String.valueOf(t.getMessage()));
                    Bus.emit(r.toString());
                } catch (Throwable ignored) { }
            }
        }


        /**
         * Keeps the home-screen icon in step with the app theme: exactly one of the four launcher
         * aliases (light / dark / material / pitch) is enabled at a time, so the icon uses the same
         * palette as the opening animation.
         */
        @JavascriptInterface
        public void setIcon(final String theme) {
            bg.execute(new Runnable() { public void run() { applyLauncherIcon(theme); } });
        }

        @JavascriptInterface public void cancel(String id) { InstallService.cancel(id); }

        /**
         * Asks for the screen lock before installing, when the user turned that on. Answers with an
         * "unlock" event carrying the same id; when the device has no lock the answer is an immediate yes.
         */
        @JavascriptInterface
        public void unlock(final String id) {
            runOnUiThread(new Runnable() {
                public void run() {
                    Intent it = Gate.needed(MainActivity.this) ? Gate.intent(MainActivity.this) : null;
                    if (it == null) { emitUnlock(id, true); return; }
                    gateId = id;
                    try {
                        startActivityForResult(it, Gate.REQ);
                    } catch (Throwable t) {
                        gateId = null;
                        emitUnlock(id, true);
                    }
                }
            });
        }

        /** The package name the next clone of {@code pkg} will get — shown in the install sheet. */
        @JavascriptInterface
        public String cloneName(String pkg) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", Cloner.freeName(MainActivity.this, pkg));
                o.put("pkg", pkg);
                return o.toString();
            } catch (Throwable t) {
                return "{}";
            }
        }

        /** Clones this app's own apk and reads the package name back: proves the pipeline on this device. */
        @JavascriptInterface
        public void cloneSelfTest() {
            bg.execute(new Runnable() {
                public void run() {
                    JSONObject r = new JSONObject();
                    String name = null;
                    try {
                        File self = new File(getPackageManager().getApplicationInfo(getPackageName(), 0).sourceDir);
                        name = Cloner.freeName(MainActivity.this, getPackageName());
                        List<File> out = Cloner.cloneAll(MainActivity.this,
                                Collections.singletonList(self), name);
                        String readBack = Clone.packageOf(out.get(0));
                        r.put("t", "cloneTest");
                        r.put("ok", name.equals(readBack));
                        r.put("expected", name);
                        r.put("readBack", readBack == null ? "" : readBack);
                        r.put("size", out.get(0).length());
                        Journal.add("clone self-test " + name + " -> " + readBack);
                        Cloner.clean(MainActivity.this, name);
                    } catch (Throwable t) {
                        try {
                            r.put("t", "cloneTest");
                            r.put("ok", false);
                            r.put("expected", name == null ? "" : name);
                            r.put("readBack", "");
                            r.put("error", String.valueOf(t.getMessage()));
                            Journal.add("clone self-test failed: " + t.getMessage());
                        } catch (Throwable ignored) { }
                    }
                    Bus.emit(r.toString());
                }
            });
        }

        @JavascriptInterface public void setNet(boolean on) { netAllowed = on; }

        /** Update checker: GET https://api.github.com/... and answer with an {t:"http"} event. */
        /* ---- Hall of Fame sync: public MQTT brokers, no account, no key, no server of our own ---- */
        private final String[] SYNC_BROKERS = {
                "wss://broker.emqx.io:8883",
                "wss://broker.hivemq.com:8883",
                "wss://test.mosquitto.org:8883",
                "wss://mqtt.eclipseprojects.io:8883"
        };
        /* A fixed topic with a suffix that is not guessable from the app name. */
        private final String SYNC_TOPIC = "packageme/hof/v1/6c1f9a72b4";
        private final Sync sync = new Sync();
        private int syncBroker = 0;

        @JavascriptInterface
        public void syncStart() {
            try {
                syncBroker = 0;
                connectSync();
            } catch (Throwable t) { Journal.add("sync start: " + t); }
        }

        private void connectSync() {
            if (syncBroker >= SYNC_BROKERS.length) { emitSync(false, "no broker answered"); return; }
            final String url = SYNC_BROKERS[syncBroker];
            sync.start(url, SYNC_TOPIC, new Sync.Sink() {
                public void onMessage(String payload) {
                    try {
                        JSONObject e = new JSONObject();
                        e.put("t", "syncMsg"); e.put("payload", payload);
                        Bus.emit(e.toString());
                    } catch (Throwable ignored) { }
                }
                public void onState(boolean ok, String why) {
                    if (ok) { emitSync(true, url); Journal.add("sync on " + url); }
                    else {
                        Journal.add("sync failed on " + url + ": " + why);
                        syncBroker++;
                        if (syncBroker < SYNC_BROKERS.length) { try { Thread.sleep(300); } catch (Throwable ignored) { } connectSync(); }
                        else emitSync(false, why);
                    }
                }
            });
        }

        private void emitSync(boolean ok, String why) {
            try {
                JSONObject e = new JSONObject();
                e.put("t", "syncState"); e.put("ok", ok); e.put("why", why == null ? "" : why);
                Bus.emit(e.toString());
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void syncPublish(final String json) {
            bg.execute(new Runnable() { public void run() {
                boolean ok = sync.publish(json, true);
                try {
                    JSONObject e = new JSONObject();
                    e.put("t", "syncPub"); e.put("ok", ok);
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }});
        }

        @JavascriptInterface
        public void syncStop() { try { sync.stop(); } catch (Throwable ignored) { } }

        /* ---- Dev Support: the same channel, one entry per message ---- */
        @JavascriptInterface
        public void supportSend(final String id, final String json) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    SupportSync.send(json);
                    e.put("t", "supportSent"); e.put("id", id); e.put("ok", true);
                } catch (Throwable t) {
                    try { e.put("t", "supportSent"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        @JavascriptInterface
        public void supportFetch(final String id) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    e.put("t", "supportData"); e.put("id", id); e.put("ok", true); e.put("body", SupportSync.fetch());
                } catch (Throwable t) {
                    try { e.put("t", "supportData"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /** The Refresh button and the once-per-launch pass: live name, bio and picture for every member. */
        @JavascriptInterface
        public void hofForceRefresh(final String id, final String cachedJson) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    String json = HofSync.refresh(MainActivity.this, cachedJson, true);
                    e.put("t", "hofData"); e.put("id", id); e.put("ok", true); e.put("force", true); e.put("body", json);
                } catch (Throwable t) {
                    Journal.add("hall of fame force refresh: " + t);
                    try { e.put("t", "hofData"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /** One background pass: shared list + every missing profile + every picture, answered once. */
        @JavascriptInterface
        public void hofRefresh(final String id, final String cachedJson) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    String json = HofSync.refresh(MainActivity.this, cachedJson);
                    e.put("t", "hofData"); e.put("id", id); e.put("ok", true); e.put("body", json);
                } catch (Throwable t) {
                    Journal.add("hall of fame refresh: " + t);
                    try { e.put("t", "hofData"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /* ---- Hall of Fame sync over HTTPS (ntfy.sh): no account, no key, no server of ours ---- */
        @JavascriptInterface
        public void hofPull(final String id) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    e.put("t", "hofPull"); e.put("id", id); e.put("ok", true); e.put("body", HofSync.pull());
                } catch (Throwable t) {
                    try { e.put("t", "hofPull"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        @JavascriptInterface
        public void hofPush(final String id, final String json) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    HofSync.push(json);
                    Journal.add("hall of fame published");
                    e.put("t", "hofPush"); e.put("id", id); e.put("ok", true);
                } catch (Throwable t) {
                    Journal.add("hall of fame publish failed: " + t);
                    try { e.put("t", "hofPush"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /** Reads a public page as text (the Hall of Fame gist), through the same host allowlist. */
        @JavascriptInterface
        public void fetchText(final String id, final String url) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    String body = Net.getText(url, 4 * 1024 * 1024);
                    e.put("t", "text"); e.put("id", id); e.put("ok", true); e.put("body", body);
                } catch (Throwable t) {
                    try { e.put("t", "text"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        @JavascriptInterface
        public void fetchJson(final String id, final String url) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    e.put("t", "http"); e.put("id", id);
                    if (!netAllowed) { e.put("ok", false); e.put("error", "Network access is off"); }
                    else { e.put("ok", true); e.put("body", Net.getText(url)); }
                } catch (Throwable t) {
                    try { e.put("ok", false); e.put("error", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        @JavascriptInterface
        public void downloadLink(final String url) { startLinkDownload(url); }

        @JavascriptInterface public void cancelDownload() { dlCancel.on = true; }

        @JavascriptInterface
        public String clip() {
            try {
                final String[] out = new String[]{""};
                final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
                runOnUiThread(new Runnable() { public void run() {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) out[0] = String.valueOf(cm.getPrimaryClip().getItemAt(0).getText());
                    } catch (Throwable ignored) { }
                    l.countDown();
                }});
                l.await(1, java.util.concurrent.TimeUnit.SECONDS);
                return out[0] == null || "null".equals(out[0]) ? "" : out[0];
            } catch (Throwable t) { return ""; }
        }

        @JavascriptInterface
        public void reboot() {
            bg.execute(new Runnable() { public void run() {
                Installer.Outcome r = Installer.reboot();
                if (!r.ok) { try { JSONObject e = new JSONObject(); e.put("t", "toast"); e.put("msg", r.msg); Bus.emit(e.toString()); } catch (Throwable ignored) { } }
            }});
        }

        @JavascriptInterface
        public void discard(String path) {
            try { File f = new File(path); if (Pkg.insideCache(MainActivity.this, f)) { File p = f.getParentFile(); if (p != null && Pkg.insideCache(MainActivity.this, p)) Pkg.deleteTree(p); else f.delete(); } } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void uninstall(final String json) {
            bg.execute(new Runnable() { public void run() {
                try {
                    JSONObject o = new JSONObject(json);
                    String pkg = o.getString("pkg");
                    Installer.Outcome r = Installer.uninstall(MainActivity.this, pkg, o.optString("mode", "auto"),
                            o.optBoolean("keepData", false), o.optInt("userId", 0), o.optBoolean("allUsers", false));
                    JSONObject e = new JSONObject();
                    e.put("t", "uninstalled"); e.put("pkg", pkg); e.put("ok", r.ok); e.put("code", r.code); e.put("msg", r.msg);
                    Bus.emit(e.toString());
                } catch (Throwable t) { Journal.add("uninstall error " + t); }
            }});
        }

        @JavascriptInterface
        public void appAction(final String json) {
            bg.execute(new Runnable() { public void run() {
                try {
                    JSONObject o = new JSONObject(json);
                    String act = o.getString("action"), pkg = o.getString("pkg");
                    Installer.Outcome r = Installer.appAction(act, pkg, o.optString("mode", "auto"), o.optInt("userId", 0));
                    JSONObject e = new JSONObject();
                    e.put("t", "appAction"); e.put("action", act); e.put("pkg", pkg);
                    e.put("ok", r.ok); e.put("code", r.code); e.put("msg", r.msg);
                    Bus.emit(e.toString());
                } catch (Throwable t) { Journal.add("appAction error " + t); }
            }});
        }

        @JavascriptInterface
        public void listApps() {
            bg.execute(new Runnable() { public void run() {
                try {
                    PackageManager pm = getPackageManager();
                    List<PackageInfo> all = pm.getInstalledPackages(0);
                    final List<JSONObject> rows = new ArrayList<JSONObject>();
                    for (PackageInfo pi : all) {
                        ApplicationInfo ai = pi.applicationInfo;
                        if (ai == null) continue;
                        JSONObject o = new JSONObject();
                        o.put("pkg", pi.packageName);
                        o.put("label", String.valueOf(ai.loadLabel(pm)));
                        o.put("v", pi.versionName == null ? "" : pi.versionName);
                        o.put("sys", (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
                        o.put("on", ai.enabled);
                        rows.add(o);
                    }
                    Collections.sort(rows, new Comparator<JSONObject>() {
                        public int compare(JSONObject a, JSONObject b) {
                            return a.optString("label").compareToIgnoreCase(b.optString("label"));
                        }
                    });

                    /* Icons already on disk are attached to the list, which goes out at once. The rest are drawn
                       in the background and pushed as they appear — waiting for every icon is what used to drop
                       them: the pool was shut down on a timeout, so the slow ones simply never arrived. */
                    final java.io.File iconDir = new java.io.File(getFilesDir(), "icons");
                    if (!iconDir.exists()) iconDir.mkdirs();
                    final java.util.List<JSONObject> needIcon = new ArrayList<JSONObject>();
                    for (JSONObject o : rows) {
                        String pkg = o.optString("pkg");
                        java.io.File f = new java.io.File(iconDir, "icon-" + pkg + ".png");
                        if (f.exists() && f.length() > 0) {
                            try { o.put("icon", ApkProvider.uriFor(f.getName()).toString()); } catch (Throwable ignored) { }
                        } else needIcon.add(o);
                    }
                    JSONArray arr = new JSONArray();
                    for (JSONObject o : rows) arr.put(o);
                    JSONObject e = new JSONObject();
                    e.put("t", "apps"); e.put("list", arr);
                    Bus.emit(e.toString());

                    /* the missing icons, in the background, pushed as they are drawn */
                    if (!needIcon.isEmpty()) {
                        final PackageManager pmIcons = pm;
                        Thread t = new Thread(new Runnable() { public void run() {
                            JSONObject batch = new JSONObject();
                            for (JSONObject o : needIcon) {
                                try {
                                    String pkg = o.optString("pkg");
                                    String fileName = "icon-" + pkg + ".png";
                                    java.io.File f = new java.io.File(iconDir, fileName);
                                    android.graphics.drawable.Drawable d = pmIcons.getApplicationIcon(pkg);
                                    int size = 96;
                                    android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
                                    android.graphics.Canvas cv = new android.graphics.Canvas(bm);
                                    d.setBounds(0, 0, size, size);
                                    d.draw(cv);
                                    java.io.FileOutputStream out = new java.io.FileOutputStream(f);
                                    try { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out); }
                                    finally { out.close(); bm.recycle(); }
                                    batch.put(pkg, ApkProvider.uriFor(fileName).toString());
                                    if (batch.length() >= 40) {
                                        JSONObject ev = new JSONObject();
                                        ev.put("t", "appIcons"); ev.put("map", batch);
                                        Bus.emit(ev.toString());
                                        batch = new JSONObject();
                                    }
                                } catch (Throwable ignored) { }
                            }
                            try {
                                if (batch.length() > 0) {
                                    JSONObject ev = new JSONObject();
                                    ev.put("t", "appIcons"); ev.put("map", batch);
                                    Bus.emit(ev.toString());
                                }
                            } catch (Throwable ignored) { }
                        }});
                        t.setPriority(Thread.MIN_PRIORITY);
                        t.start();
                    }
                } catch (Throwable t) { Journal.add("listApps error " + t); }
            }});
        }

        /** Icons for a batch of packages, decoded off the UI thread. */
        @JavascriptInterface
        public void icons(final String pkgsJson) {
            bg.execute(new Runnable() { public void run() {
                try {
                    JSONArray want = new JSONArray(pkgsJson);
                    JSONObject map = new JSONObject();
                    PackageManager pm = getPackageManager();
                    for (int i = 0; i < want.length(); i++) {
                        String pkg = want.optString(i, "");
                        if (pkg.isEmpty()) continue;
                        try {
                            String c = icons.get(pkg);
                            if (c == null) { c = Pkg.iconData(pm.getApplicationIcon(pkg), 72); icons.put(pkg, c); }
                            if (c != null && c.length() > 0) map.put(pkg, c);
                        } catch (Throwable ignored) {
                            /* one package without a readable icon must not kill the whole batch */
                        }
                    }
                    JSONObject e = new JSONObject();
                    e.put("t", "icons"); e.put("map", map);
                    Bus.emit(e.toString());
                } catch (Throwable t) { Journal.add("icons error " + t); }
            }});
        }

        @JavascriptInterface
        public String icon(String pkg) {
            try {
                String c = icons.get(pkg);
                if (c != null) return c;
                String d = Pkg.iconData(getPackageManager().getApplicationIcon(pkg), 72);
                icons.put(pkg, d);
                return d;
            } catch (Throwable t) { return ""; }
        }

        /** The debloat list for this device: category, source list and description per package. */
        @JavascriptInterface
        public void debloat() {
            bg.execute(new Runnable() { public void run() {
                try { Bus.emit(Debloat.json(MainActivity.this)); }
                catch (Throwable t) { Journal.add("debloat error " + t); }
            }});
        }

        /** Pulls a newer debloat list from the UAD repository (needs the network switch on). */
        @JavascriptInterface
        public void debloatRefresh() {
            bg.execute(new Runnable() { public void run() {
                try {
                    int n = Debloat.refresh(MainActivity.this);
                    JSONObject e = new JSONObject();
                    e.put("t", "debloatRefreshed"); e.put("ok", true); e.put("count", n);
                    Bus.emit(e.toString());
                } catch (Throwable t) {
                    try {
                        JSONObject e = new JSONObject();
                        e.put("t", "debloatRefreshed"); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage()));
                        Bus.emit(e.toString());
                    } catch (Throwable ignored) { }
                }
            }});
        }

        /** Uninstall for this user (data kept) or put a package back. */
        @JavascriptInterface
        public void debloatRun(final String pkg, final String action, final String mode) {
            bg.execute(new Runnable() { public void run() {
                try {
                    Installer.Outcome r = Installer.appAction(action, pkg,
                            mode == null || mode.isEmpty() ? "auto" : mode, 0);
                    JSONObject e = new JSONObject();
                    e.put("t", "debloatDone"); e.put("pkg", pkg); e.put("action", action);
                    e.put("ok", r.ok); e.put("msg", r.msg);
                    Bus.emit(e.toString());
                } catch (Throwable t) {
                    try {
                        JSONObject e = new JSONObject();
                        e.put("t", "debloatDone"); e.put("pkg", pkg); e.put("action", action);
                        e.put("ok", false); e.put("msg", String.valueOf(t.getMessage()));
                        Bus.emit(e.toString());
                    } catch (Throwable ignored) { }
                }
            }});
        }


    /** Opens an installed app: launcher intent first, then a shell start, and it says why when it can't. */
    /** Opens an installed app. Tries a few times, because a package can take a moment to appear. */
    /** Opens an installed app. Tries a few times, because a package can take a moment to appear. */
    private void launchNow(final String pkg) {
        launchAttempt(pkg, 0);
    }

    private void launchAttempt(final String pkg, final int attempt) {
        final String p = pkg == null ? "" : pkg.trim();
        if (p.length() == 0) { Journal.add("launch: no package name"); return; }

        Intent i = resolveLaunch(p);
        if (i == null) {
            Journal.add("launch: no activity for " + p + " (attempt " + (attempt + 1) + ")");
            if (attempt < 3) {
                new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                    public void run() { launchAttempt(p, attempt + 1); }
                }, 500);
                return;
            }
            shellLaunch(p);
            return;
        }

        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean started = false;
        try { startActivity(i); started = true; Journal.add("launch via activity: " + p); }
        catch (Throwable t) { Journal.add("launch via activity failed " + p + ": " + t); }
        if (!started) {
            try { getApplicationContext().startActivity(i); started = true; Journal.add("launch via context: " + p); }
            catch (Throwable t) { Journal.add("launch via context failed " + p + ": " + t); }
        }

        /* startActivity can be dropped without an error when the caller is an overlay on its way out, so the
           shell is asked as well — it starts the exact activity and cannot be refused by the window manager. */
        shellLaunch(p);
        if (!started) {
            new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                public void run() { shellLaunch(p); }
            }, 800);
        }
    }

    /** Starts a package through the shell, which works whatever state this activity is in. */
    private void shellLaunch(final String p) {
        final Intent resolved = resolveLaunch(p);
        final String comp = (resolved != null && resolved.getComponent() != null)
                ? resolved.getComponent().flattenToShortString() : "";
        bg.execute(new Runnable() { public void run() {
            String cmd = comp.length() > 0
                    ? "am start -n " + comp + " || monkey -p " + p + " -c android.intent.category.LAUNCHER 1"
                    : "monkey -p " + p + " -c android.intent.category.LAUNCHER 1";
            Installer.Outcome r = Installer.appAction("launch", p, "auto", 0, cmd);
            Journal.add("launch shell " + p + (comp.length() > 0 ? " (" + comp + ")" : "") + " -> " + (r.ok ? "ok" : r.msg));
        }});
    }




    /** The intent that opens a package, or null when it has nothing to launch. */
    private Intent resolveLaunch(String pkg) {
        try { Intent i = getPackageManager().getLaunchIntentForPackage(pkg); if (i != null) return i; } catch (Throwable ignored) { }
        try { Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(pkg); if (i != null) return i; } catch (Throwable ignored) { }
        try {
            Intent probe = new Intent(Intent.ACTION_MAIN);
            probe.addCategory(Intent.CATEGORY_LAUNCHER);
            probe.setPackage(pkg);
            java.util.List<android.content.pm.ResolveInfo> l = getPackageManager().queryIntentActivities(probe, 0);
            if (!l.isEmpty()) {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_LAUNCHER);
                i.setClassName(l.get(0).activityInfo.packageName, l.get(0).activityInfo.name);
                return i;
            }
        } catch (Throwable ignored) { }
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(pkg, android.content.pm.PackageManager.GET_ACTIVITIES);
            if (pi.activities != null) for (android.content.pm.ActivityInfo a : pi.activities) {
                if (a.exported && a.name != null && !a.name.contains("$")) {
                    Intent i = new Intent();
                    i.setClassName(pkg, a.name);
                    return i;
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private void emitInfo(String msg) {
        try {
            JSONObject e = new JSONObject();
            e.put("t", "info");
            e.put("msg", msg == null ? "" : msg);
            Bus.emit(e.toString());
        } catch (Throwable ignored) { }
    }

    private void emitLaunchFailed(String pkg, String reason) {
        try {
            JSONObject e = new JSONObject();
            e.put("t", "launchFailed");
            e.put("pkg", pkg == null ? "" : pkg);
            e.put("reason", reason == null ? "" : reason);
            Bus.emit(e.toString());
        } catch (Throwable ignored) { }
    }

        /** Look for the wireless debugging ports adbd advertises. */
        @JavascriptInterface
        public void adbFind() {
            AdbFind.discover(MainActivity.this, new AdbFind.Done() {
                public void on(int connectPort, int pairingPort, String host) {
                    if (connectPort == 0 && pairingPort == 0) {
                        /* nothing advertised: say so and stop. A plain TCP sweep of loopback finds unrelated
                           local sockets and reports them as the pairing port, which is what made the port
                           jump around. */
                        emitInfo("No wireless debugging service advertised yet");
                    }
                    try {
                        JSONObject e = new JSONObject();
                        e.put("t", "adbPorts");
                        e.put("connect", connectPort);
                        e.put("pairing", pairingPort);
                        e.put("host", host == null ? "" : host);
                        Bus.emit(e.toString());
                    } catch (Throwable ignored) { }
                }
            });
        }

        /** Connect over TLS — the only transport Android 11+ wireless debugging offers. */
        @JavascriptInterface
        public void adbConnectTls(final String host, final int port) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    try {
                        String msg = Adb.get().connect(host, port, 8000, true);
                        e.put("t", "adbState"); e.put("ok", true); e.put("msg", msg);
                    } catch (Throwable t) {
                        e.put("t", "adbState"); e.put("ok", false);
                        e.put("msg", String.valueOf(t.getMessage()));
                        Journal.add("adb tls connect failed: " + t);
                    }
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }});
        }

        /** Posts the pairing prompt, but only while wireless debugging is the authorizer. */
        @JavascriptInterface
        public void pairPrompt(final String host, final int port, final boolean allowed) {
            try {
                if (!allowed || port <= 0) { PairNotifier.clear(MainActivity.this); return; }
                PairNotifier.ask(MainActivity.this, host, port);
            } catch (Throwable ignored) { }
        }

        /** Keeps the wireless-debugging connection alive in the background. */
        @JavascriptInterface
        public void adbDaemon(final boolean on, final String host, final int port, final boolean tls) {
            try {
                if (on) AdbService.start(MainActivity.this, host, port, tls);
                else AdbService.stop(MainActivity.this);
            } catch (Throwable t) { Journal.add("adb daemon: " + t); }
        }

        /** Connect to this phone's own adb daemon over TCP (wireless debugging). */
        @JavascriptInterface
        public void adbConnect(final String host, final int port) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    try {
                        String msg = Adb.get().connect(host, port, 8000);
                        e.put("t", "adbState"); e.put("ok", true); e.put("msg", msg);
                    } catch (Throwable t) {
                        e.put("t", "adbState"); e.put("ok", false);
                        e.put("msg", String.valueOf(t.getMessage()));
                        Journal.add("adb connect failed: " + t);
                    }
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }});
        }

        @JavascriptInterface
        public void adbState() {
            bg.execute(new Runnable() { public void run() {
                try {
                    JSONObject e = new JSONObject();
                    e.put("t", "adbState");
                    e.put("ok", Adb.get().isConnected());
                    e.put("msg", Adb.get().isConnected() ? "Connected to " + Adb.get().where() : "Not connected");
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }});
        }

        @JavascriptInterface
        public void adbDisconnect() {
            Adb.get().close();
            try {
                JSONObject e = new JSONObject();
                e.put("t", "adbState"); e.put("ok", false); e.put("msg", "Disconnected");
                Bus.emit(e.toString());
            } catch (Throwable ignored) { }
        }

        /** Samsung's ASKS check: the ASKS Disabler module's single property, as a switch. */
        @JavascriptInterface
        public void setAsks(final boolean on) {
            bg.execute(new Runnable() { public void run() {
                try {
                    Shell.Launcher l = Shell.rootAvailable(true) ? Shell.root() : null;
                    if (l == null) { emitInfo("This needs root"); return; }
                    String cmd = on
                            ? "mkdir -p /data/adb/packageme && touch /data/adb/packageme/asks && "
                              + "resetprop ro.build.official.release false 2>/dev/null || setprop ro.build.official.release false"
                            : "rm -f /data/adb/packageme/asks && "
                              + "resetprop ro.build.official.release true 2>/dev/null || setprop ro.build.official.release true";
                    Shell.Result r = Shell.run(l, cmd, null, null);
                    Journal.add("asks " + on + " -> " + (r.ok() ? "ok" : r.out));
                    emitInfo(on ? "ASKS bypass on — reboot to be sure" : "ASKS bypass off — reboot to be sure");
                } catch (Throwable t) { emitInfo("Failed: " + t.getMessage()); }
            }});
        }

        @JavascriptInterface
        public void asksState() {
            bg.execute(new Runnable() { public void run() {
                try {
                    String prop = "";
                    try {
                        Class<?> sp = Class.forName("android.os.SystemProperties");
                        prop = String.valueOf(sp.getMethod("get", String.class, String.class).invoke(null, "ro.build.official.release", ""));
                    } catch (Throwable ignored) { }
                    JSONObject e = new JSONObject();
                    e.put("t", "asksState");
                    e.put("samsung", Build.MANUFACTURER != null && Build.MANUFACTURER.toLowerCase().contains("samsung"));
                    e.put("prop", prop);
                    e.put("on", "false".equals(prop));
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }});
        }

        /**
         * The same bypasses without LSPosed: root can turn off the verifier, lift the hidden-API policy and
         * force the package manager flags, which covers most of what the hooks do.
         */
        @JavascriptInterface
        public void rootBypass(final String what, final boolean on) {
            bg.execute(new Runnable() { public void run() {
                try {
                    Shell.Launcher l = Shell.rootAvailable(true) ? Shell.root() : null;
                    if (l == null) { emitInfo("This needs root"); return; }
                    String v = on ? "0" : "1";
                    String cmd;
                    if ("verifier".equals(what)) {
                        cmd = "settings put global package_verifier_enable " + v
                                + " ; settings put global verifier_verify_adb_installs " + v
                                + " ; settings put global verifier_timeout 0";
                    } else if ("hiddenapi".equals(what)) {
                        cmd = "settings put global hidden_api_policy " + (on ? "1" : "0")
                                + " ; settings put global hidden_api_policy_pre_p_apps " + (on ? "1" : "0")
                                + " ; settings put global hidden_api_policy_p_apps " + (on ? "1" : "0");
                    } else if ("blocklist".equals(what)) {
                        cmd = "settings put global block_untrusted_touches " + v
                                + " ; settings delete global nt_install_blocklist 2>/dev/null";
                    } else {
                        emitInfo("Unknown bypass"); return;
                    }
                    Shell.Result r = Shell.run(l, cmd, null, null);
                    Journal.add("root bypass " + what + " " + on + " -> " + (r.ok() ? "ok" : r.out));
                    emitInfo(r.ok() ? "Applied — no reboot needed" : ("Failed: " + r.out));
                } catch (Throwable t) { emitInfo("Failed: " + t.getMessage()); }
            }});
        }

        /** Stores the Core Patch switches where the hook in system_server can read them. */
        @JavascriptInterface
        public void saveHookConfig(final String json) {
            bg.execute(new Runnable() { public void run() {
                try {
                    File tmp = new File(getCacheDir(), "hook.json");
                    FileOutputStream os = new FileOutputStream(tmp);
                    try { os.write(json.getBytes("UTF-8")); } finally { os.close(); }
                    String cmd = "mkdir -p /data/adb/packageme && cp " + Installer.q(tmp.getAbsolutePath())
                            + " /data/adb/packageme/hook.json && chmod 644 /data/adb/packageme/hook.json";
                    Shell.Launcher l = Shell.rootAvailable(true) ? Shell.root() : null;
                    if (l == null) { emitInfo("Core Patch needs root to store its switches"); return; }
                    Shell.Result r = Shell.run(l, cmd, null, null);
                    Journal.add("hook config saved -> " + (r.ok() ? "ok" : r.out));
                    emitInfo(r.ok() ? "Core Patch settings saved — reboot or reinstall to apply"
                            : "Could not save the settings: " + r.out);
                } catch (Throwable t) { emitInfo("Could not save the settings: " + t.getMessage()); }
            }});
        }

        /** SHA-256 fingerprints of an installed app's signing certificates. */
        @JavascriptInterface
        public void sigInfo(final String pkg) {
            bg.execute(new Runnable() { public void run() {
                try {
                    android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(pkg,
                            android.os.Build.VERSION.SDK_INT >= 28
                                    ? android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                                    : android.content.pm.PackageManager.GET_SIGNATURES);
                    JSONObject e = new JSONObject();
                    e.put("t", "sigInfo");
                    e.put("pkg", pkg);
                    JSONArray a = new JSONArray();
                    for (String x : Pkg.sigs(pi)) a.put(x);
                    e.put("sigs", a);
                    Bus.emit(e.toString());
                } catch (Throwable t) { Journal.add("sigInfo failed " + t); }
            }});
        }

        /** Writes the journal to a text file so it can be shared. */
        @JavascriptInterface
        public void exportLog() {
            bg.execute(new Runnable() { public void run() {
                try {
                    String text = Journal.dump(MainActivity.this);
                    File dir = getExternalFilesDir(null);
                    if (dir == null) dir = getFilesDir();
                    File f = new File(dir, "packageme-log.txt");
                    FileOutputStream os = new FileOutputStream(f);
                    try { os.write(text.getBytes("UTF-8")); } finally { os.close(); }
                    emitInfo("Log saved to " + f.getAbsolutePath());
                } catch (Throwable t) { emitInfo("Could not write the log: " + t.getMessage()); }
            }});
        }

        /** Opens LSPosed / Vector for the module that was just installed. */
        @JavascriptInterface
        public void openLsposed() {
            runOnUiThread(new Runnable() { public void run() {
                if (Extras.openLsposed(MainActivity.this)) return;
                /* no manager app on the launcher: try the secret code through the shell */
                bg.execute(new Runnable() { public void run() {
                    try {
                        String[] used = new String[1];
                        Shell.Launcher l = Installer.pick("auto", used);
                        if (l == null) { emitInfo("No module manager found"); return; }
                        Shell.run(l, Extras.lsposedSecretCommand(), null, null);
                        Journal.add("lsposed secret code via " + used[0]);
                    } catch (Throwable t) { emitInfo("No module manager found"); }
                }});
            }});
        }

        /** Build a dual (cloned) copy of an installed app and install it beside the original. */
        @JavascriptInterface
        public void dual(final String pkg) {
            bg.execute(new Runnable() { public void run() {
                try {
                    List<File> src = Extras.apkFiles(MainActivity.this, pkg);
                    if (src.isEmpty()) throw new Exception("No APK found for this app");
                    String name = Cloner.freeName(MainActivity.this, pkg);
                    List<File> out = Cloner.cloneAll(MainActivity.this, src, name);
                    JSONObject r = new JSONObject();
                    r.put("t", "dualDone");
                    r.put("pkg", name);
                    r.put("ok", true);
                    Bus.emit(r.toString());
                    /* hand the cloned files to the normal install path */
                    JSONObject jo = new JSONObject();
                    jo.put("id", "dual" + System.currentTimeMillis());
                    jo.put("pkg", name);
                    jo.put("label", name);
                    JSONArray fs = new JSONArray();
                    for (File f : out) fs.put(f.getAbsolutePath());
                    jo.put("files", fs);
                    JSONObject opts = new JSONObject();
                    opts.put("mode", "auto");
                    jo.put("opts", opts);
                    Installer.Job job = Installer.parse(MainActivity.this, jo);
                    Installer.Outcome o = Installer.install(MainActivity.this, job, null);
                    JSONObject res = new JSONObject();
                    res.put("t", "result");
                    res.put("id", job.id);
                    res.put("pkg", name);
                    res.put("label", name);
                    res.put("ok", o.ok);
                    res.put("code", o.code);
                    res.put("msg", o.msg);
                    Bus.emit(res.toString());
                    Journal.add("dual " + pkg + " -> " + name + " " + (o.ok ? "ok" : o.code));
                } catch (Throwable t) {
                    try {
                        JSONObject r = new JSONObject();
                        r.put("t", "dualDone");
                        r.put("ok", false);
                        r.put("msg", String.valueOf(t.getMessage()));
                        Bus.emit(r.toString());
                        Journal.add("dual failed: " + t);
                    } catch (Throwable ignored) { }
                }
            }});
        }

        /** Share an installed app's APK (or its splits) through the system share sheet. */
        @JavascriptInterface
        public void shareApk(final String pkg, final String label) {
            bg.execute(new Runnable() { public void run() {
                try {
                    final Intent i = Extras.shareIntent(MainActivity.this, pkg, label);
                    runOnUiThread(new Runnable() { public void run() {
                        try {
                            startActivity(Intent.createChooser(i, "Share " + (label == null ? pkg : label)));
                        } catch (Throwable t) { Journal.add("share failed " + t); }
                    }});
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() { public void run() { emitInfo("Share failed: " + t.getMessage()); } });
                }
            }});
        }

        /** Copy an installed app's APKs into the app's files folder. */
        @JavascriptInterface
        public void backupApk(final String pkg) {
            bg.execute(new Runnable() { public void run() {
                try { emitInfo("Saved to " + Extras.backup(MainActivity.this, pkg)); }
                catch (Throwable t) { emitInfo("Backup failed: " + t.getMessage()); }
            }});
        }

        @JavascriptInterface
        public void perms(final String pkg) {
            bg.execute(new Runnable() { public void run() {
                try {
                    JSONObject e = new JSONObject(Extras.permissions(MainActivity.this, pkg));
                    e.put("t", "perms");
                    Bus.emit(e.toString());
                } catch (Throwable t) { Journal.add("perms failed " + t); }
            }});
        }

        @JavascriptInterface
        public void moduleState() {
            bg.execute(new Runnable() { public void run() {
                try {
                    JSONObject e = new JSONObject(Extras.moduleState(MainActivity.this));
                    e.put("t", "moduleState");
                    Bus.emit(e.toString());
                } catch (Throwable t) { Journal.add("moduleState failed " + t); }
            }});
        }

        @JavascriptInterface
        public void openModule() {
            runOnUiThread(new Runnable() { public void run() {
                if (!Extras.openModuleManager(MainActivity.this)) emitInfo("No module manager found");
            }});
        }

        /** Opens a link in the app that handles it (the About page's Telegram row). */
        @JavascriptInterface
        public void openLink(final String url) {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable ignored) { }
            }});
        }

        @JavascriptInterface
        public void launch(final String pkg) {
            /* startActivity has to run on the UI thread; the bridge calls this on its own thread. */
            runOnUiThread(new Runnable() { public void run() { launchNow(pkg); } });
        }

        @JavascriptInterface
        public void appInfo(String pkg) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
                startActivity(i);
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void requestInstallPermission() {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Throwable ignored) { }
        }

        /** Makes this app the default handler for APK files: shows the system chooser with our own APK. */
        @JavascriptInterface
        public void setDefaultInstaller() {
            bg.execute(new Runnable() { public void run() {
                try {
                    java.io.File self = new java.io.File(getPackageManager().getApplicationInfo(getPackageName(), 0).sourceDir);
                    java.io.File dir = new java.io.File(getCacheDir(), "apks");
                    if (!dir.exists()) dir.mkdirs();
                    java.io.File dst = new java.io.File(dir, "packageme-default.apk");
                    java.io.FileInputStream in = new java.io.FileInputStream(self);
                    try {
                        java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
                        try {
                            byte[] buf = new byte[64 * 1024];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        } finally { out.close(); }
                    } finally { in.close(); }
                    final Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(ApkProvider.uriFor(dst.getName()), "application/vnd.android.package-archive");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    runOnUiThread(new Runnable() { public void run() {
                        try {
                            Intent c = Intent.createChooser(i, "Choose PackageMe, then tap Always");
                            c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            getApplicationContext().startActivity(c);
                        } catch (Throwable t) { Journal.add("default chooser failed: " + t); }
                    }});
                } catch (Throwable t) { Journal.add("setDefaultInstaller failed: " + t); }
            }});
        }

        /** The system page for this app, where "Open by default" lives. */
        @JavascriptInterface
        public void openAppDefaults() {
            /* "Open by default" lives inside the app's own page; some ROMs have a direct entry for it. */
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
                i.putExtra(":settings:fragment_args_key", "default_app");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getApplicationContext().startActivity(i);
                return;
            } catch (Throwable ignored) { }
            try {
                Intent i2 = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
                i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getApplicationContext().startActivity(i2);
            } catch (Throwable ignored) { }
        }

        /** Reads a public GitHub or Telegram page and returns only the three fields we need. */
        @JavascriptInterface
        public void profileFetch(final String id, final String url) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    String html = Net.getText(url, 2 * 1024 * 1024);
                    e.put("t", "profile"); e.put("id", id); e.put("ok", true);
                    e.put("title", meta(html, "og:title"));
                    e.put("desc", meta(html, "og:description"));
                    e.put("image", meta(html, "og:image"));
                } catch (Throwable t) {
                    try {
                        e.put("t", "profile"); e.put("id", id); e.put("ok", false);
                        String m = String.valueOf(t.getMessage());
                        e.put("rateLimited", m.contains("403") || m.contains("429"));
                    } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        private String meta(String html, String prop) {
            try {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("<meta[^>]*?(?:property|name)=[\"']" + prop + "[\"'][^>]*?>", java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(html);
                if (!m.find()) return "";
                java.util.regex.Matcher c = java.util.regex.Pattern
                        .compile("content=[\"']([^\"']*)[\"']", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(m.group());
                return c.find() ? c.group(1) : "";
            } catch (Throwable t) { return ""; }
        }

        /** Downloads a picture once and hands it back as a data URI, so it can be kept for offline use. */
        @JavascriptInterface
        public void cacheImage(final String id, final String url) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    java.io.File dir = new java.io.File(getCacheDir(), "hof");
                    if (!dir.exists()) dir.mkdirs();
                    String ext = url.toLowerCase().endsWith(".png") ? ".png" : ".jpg";
                    String name = "hof-" + Integer.toHexString(url.hashCode()) + ext;
                    java.io.File dst = new java.io.File(dir, name);
                    if (!dst.exists() || dst.length() == 0) {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(20000);
                        c.setRequestProperty("User-Agent", "PackageMe/1.0");
                        if (c.getResponseCode() != 200) throw new Exception("Server answered");
                        java.io.InputStream in = c.getInputStream();
                        try {
                            java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
                            try {
                                byte[] buf = new byte[16 * 1024]; int n;
                                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                            } finally { out.close(); }
                        } finally { in.close(); c.disconnect(); }
                    }
                    e.put("t", "img"); e.put("id", id); e.put("ok", true);
                    e.put("uri", ApkProvider.uriFor(name).toString());
                } catch (Throwable t) {
                    try { e.put("t", "img"); e.put("id", id); e.put("ok", false); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /** Registers this app as the handler for package files through Shizuku's binder, like InstallerX does. */
        @JavascriptInterface
        public void setDefaultPrivileged(final String id) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                String why;
                try {
                    android.content.ComponentName self = new android.content.ComponentName(MainActivity.this, MainActivity.class);
                    why = "";
                    /* 1) root: the helper runs as root and does the same two hidden calls */
                    try {
                        Shell.Launcher root = Shell.root();
                        if (root != null) {
                            String apk = getPackageManager().getApplicationInfo(getPackageName(), 0).sourceDir;
                            String cmd = "CLASSPATH=" + apk + " app_process /system/bin com.packageme.installer.SetDefaultMain "
                                    + getPackageName() + " " + MainActivity.class.getName();
                            Shell.Result r = Shell.run(root, cmd, null, null);
                            Journal.add("set default (root): " + r.out);
                            if (r.out.contains("done")) why = "";
                            else why = "root refused: " + r.out;
                        } else why = "no root";
                    } catch (Throwable t) { why = String.valueOf(t.getMessage()); }
                    /* 2) Shizuku, when root is not there */
                    if (why.length() > 0) {
                        String sz = Preferred.setDefault(MainActivity.this, self);
                        if (sz.length() == 0) why = "";
                        else why = why + " · " + sz;
                    }
                } catch (Throwable t) { why = String.valueOf(t.getMessage()); }
                try {
                    e.put("t", "defSet"); e.put("id", id); e.put("ok", why.length() == 0); e.put("msg", why);
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
            }});
        }

        /** Opens the system file manager, where "Open with → Always" actually exists. */
        @JavascriptInterface
        public void openFilesApp() {
            String[] picks = {
                    "com.sec.android.app.myfiles", "com.google.android.documentsui",
                    "com.android.documentsui", "com.mi.android.globalFileexplorer"
            };
            for (String pkg : picks) {
                try {
                    Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); getApplicationContext().startActivity(i); return; }
                } catch (Throwable ignored) { }
            }
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getApplicationContext().startActivity(i);
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void openDefaultApps() {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); }
            catch (Throwable t) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) { } }
        }

        @JavascriptInterface
        public void theme(final String barColor, final boolean lightIcons) {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    if (isOverlay()) {
                        /* the overlay floats over another app: no bars, no window colour of its own */
                        getWindow().setStatusBarColor(Color.TRANSPARENT);
                        getWindow().setNavigationBarColor(Color.TRANSPARENT);
                        web.setBackgroundColor(Color.TRANSPARENT);
                        View dv = getWindow().getDecorView();
                        int fv = dv.getSystemUiVisibility();
                        if (lightIcons) fv |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        else fv &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        dv.setSystemUiVisibility(fv);
                        return;
                    }
                    int c = Color.parseColor(barColor);
                    getWindow().setStatusBarColor(c);
                    getWindow().setNavigationBarColor(c);
                    web.setBackgroundColor(c);
                    getSharedPreferences("packageme_boot", MODE_PRIVATE).edit().putInt("bg", c).apply();
                    View d = getWindow().getDecorView();
                    int f = d.getSystemUiVisibility();
                    if (lightIcons) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    else f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                    d.setSystemUiVisibility(f);
                } catch (Throwable ignored) { }
            }});
        }

        @JavascriptInterface
        public String systemAccent() {
            try {
                if (Build.VERSION.SDK_INT >= 31) {
                    int[] attrs = {android.R.attr.colorAccent};
                    android.content.res.TypedArray ta = obtainStyledAttributes(android.R.style.Theme_DeviceDefault_DayNight, attrs);
                    int color = ta.getColor(0, 0);
                    ta.recycle();
                    if (color != 0) return String.format("#%06X", (0xFFFFFF & color));
                }
            } catch (Throwable ignored) { }
            return "";
        }

        @JavascriptInterface public String readLog() { return Journal.read(); }
        @JavascriptInterface public void clearLog() { Journal.clear(); }

        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(new Runnable() { public void run() {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("PackageMe", text));
            }});
        }

        @JavascriptInterface
        public void share(String text) {
            try {
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(i, "Share"));
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void hide() { runOnUiThread(new Runnable() { public void run() { moveTaskToBack(true); } }); }

        /** Notification mode: go away without ever drawing a panel — no open-then-close flash. */
        /** Told by the page when the active profile installs by notification. */
        @JavascriptInterface
        public void setQuietOverlay(final boolean on) {
            getSharedPreferences("packageme_prefs", MODE_PRIVATE).edit().putBoolean("quietOverlay", on).apply();
        }

        /** Manual dex optimisation, from the app's own screen: the same ladder the install uses. */
        @JavascriptInterface
        public void dexoptNow(final String id, final String pkg, final String mode) {
            bg.execute(new Runnable() { public void run() {
                JSONObject e = new JSONObject();
                try {
                    Shell.Launcher l = Shell.rootAvailable(true) ? Shell.root() : null;
                    if (l == null) { e.put("t", "dexoptDone"); e.put("id", id); e.put("ok", false); e.put("msg", "Root is needed to optimise"); Bus.emit(e.toString()); return; }
                    String why = Installer.optimiseNow(l, pkg, mode == null || mode.length() == 0 ? "speed" : mode,
                            new Installer.Progress() { public void on(String st, int pct, String msg) { } });
                    e.put("t", "dexoptDone"); e.put("id", id); e.put("pkg", pkg);
                    e.put("ok", why == null); if (why != null) e.put("msg", why);
                } catch (Throwable t) {
                    try { e.put("t", "dexoptDone"); e.put("id", id); e.put("ok", false); e.put("msg", String.valueOf(t.getMessage())); } catch (Throwable ignored) { }
                }
                Bus.emit(e.toString());
            }});
        }

        /** Battery optimisation: a stuck notification is usually this. */
        @JavascriptInterface
        public void batteryExempt() {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                    String pkg = getPackageName();
                    if (pm.isIgnoringBatteryOptimizations(pkg)) { Journal.add("battery: already exempt"); return; }
                    Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(android.net.Uri.parse("package:" + pkg));
                    startActivity(i);
                } catch (Throwable t) { Journal.add("batteryExempt: " + t); }
            }});
        }

        @JavascriptInterface
        public void leaveNow() {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    /* one step, not two: finishing is what closes it, moving it back first only made it flicker */
                    if (isOverlay()) { finishAndRemoveTask(); } else { finish(); }
                } catch (Throwable t) { Journal.add("leaveNow: " + t); }
            }});
        }

        @JavascriptInterface public void quit() { runOnUiThread(new Runnable() { public void run() { finish(); } }); }
    }

    private boolean isInstalled(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Throwable t) { return false; }
    }

    private boolean isDefaultInstaller() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse("content://x/a.apk"), "application/vnd.android.package-archive");
            ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (Throwable t) { return false; }
    }
}
