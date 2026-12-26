package com.packageme.installer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONObject;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs installs one after another, in the foreground so Android keeps them alive when the app is closed. */
public class InstallService extends Service {
    static final String CH_PROGRESS = "progress";
    static final String CH_QUIET = "progress_quiet";
    static final String CH_RESULT = "result";
    private static final int FG_ID = 71;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final ConcurrentHashMap<String, Installer.Job> JOBS = new ConcurrentHashMap<String, Installer.Job>();
    private static final AtomicInteger ACTIVE = new AtomicInteger(0);
    private static final AtomicInteger NID = new AtomicInteger(200);

    static void enqueue(Context c, Installer.Job job) {
        JOBS.put(job.id, job);
        Intent i = new Intent(c, InstallService.class).putExtra("id", job.id);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void cancel(String id) {
        Installer.Job j = JOBS.get(id);
        if (j != null) j.cancelled = true;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureChannels(this);
        final String id = intent == null ? null : intent.getStringExtra("id");
        final Installer.Job job = id == null ? null : JOBS.get(id);
        ACTIVE.incrementAndGet();
        final String label = job == null ? "Installer" : job.label;
        Notification n = (job != null && job.quietProgress) ? quietNote(this, label)
                : progressNote(this, label, 0, "Queued");
        try {
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(FG_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(FG_ID, n);
        } catch (Throwable ignored) { }
        if (job == null) { finishOne(); return START_NOT_STICKY; }

        POOL.execute(new Runnable() {
            public void run() {
                final NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                Installer.Outcome out;
                try {
                    out = Installer.install(InstallService.this, job, new Installer.Progress() {
                        public void on(String stage, int pct, String msg) {
                            try {
                                JSONObject e = new JSONObject();
                                /* a line of the module's own output: its own event, so it is not mistaken for a stage */
                                e.put("t", "log".equals(stage) ? "moduleLog" : "progress");
                                e.put("id", job.id); e.put("stage", stage);
                                e.put("pct", pct); e.put("msg", msg);
                                Bus.emit(e.toString());
                                if ("log".equals(stage)) return;
                                if (!job.quietProgress)
                                    nm.notify(FG_ID, progressNote(InstallService.this, job.label, pct, msg));
                                /* quiet mode posts nothing at all: the panel already shows the same numbers */
                            } catch (Throwable ignored) { }
                        }
                    });
                } catch (Throwable t) {
                    out = new Installer.Outcome(false, "EXCEPTION", String.valueOf(t.getMessage()));
                }
                JOBS.remove(job.id);
                try {
                    JSONObject e = new JSONObject();
                    e.put("t", "result"); e.put("id", job.id); e.put("pkg", job.pkg); e.put("label", job.label);
                    e.put("ok", out.ok); e.put("code", out.code); e.put("msg", out.msg);
                    if (out.clone != null && out.clone.length() > 0) e.put("clone", out.clone);
                    if (out.method != null && out.method.length() > 0) e.put("method", out.method);
                    // A result that arrives after the UI was closed has no analysed
                    // group to borrow from, so the row used to lose its icon and
                    // version. Look them up from the freshly installed package.
                    try {
                        PackageInfo pi = getPackageManager().getPackageInfo(job.pkg, 0);
                        e.put("versionName", pi.versionName == null ? "" : pi.versionName);
                        e.put("icon", Pkg.iconData(getPackageManager().getApplicationIcon(job.pkg), 72));
                    } catch (Throwable ignored) { }
                    Bus.emit(e.toString());
                } catch (Throwable ignored) { }
                try { notifyResult(InstallService.this, job, out); } catch (Throwable ignored) { }
                finishOne();
            }
        });
        return START_NOT_STICKY;
    }

    private void finishOne() {
        if (ACTIVE.decrementAndGet() <= 0) {
            try { stopForeground(true); } catch (Throwable ignored) { }
            stopSelf();
        }
    }

    // ------------------------------------------------------------------ notifications
    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH_PROGRESS, "Install progress", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CH_RESULT, "Install results", NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel q = new NotificationChannel(CH_QUIET, "Install in progress", NotificationManager.IMPORTANCE_MIN);
        q.setShowBadge(false);
        q.setSound(null, null);
        q.enableVibration(false);
        q.setDescription("A quiet note while the install panel is on screen");
        nm.createNotificationChannel(q);
    }

    private static Notification.Builder builder(Context c, String ch) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Notification quietNote(Context c, String title) {
        return builder(c, CH_QUIET)
                .setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle(title)
                .setContentText("Installing in PackageMe")
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(openApp(c))
                .build();
    }

    static Notification progressNote(Context c, String title, int pct, String text) {
        Notification.Builder b = builder(c, CH_PROGRESS)
                .setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle(title).setContentText(text)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(openApp(c));
        b.setProgress(100, Math.max(0, Math.min(100, pct)), pct <= 0);
        if (Build.VERSION.SDK_INT >= 36) liveActivity(b, pct);
        return b.build();
    }

    /**
     * Android 16+: ask for a "live" (promoted ongoing) notification with a progress style and a short chip text.
     * Everything goes through reflection and is wrapped in try/catch, so older systems and any API
     * difference simply keep the normal progress notification.
     */
    private static void liveActivity(Notification.Builder b, int pct) {
        try {
            android.os.Bundle ex = new android.os.Bundle();
            ex.putBoolean("android.requestPromotedOngoing", true);
            b.addExtras(ex);
        } catch (Throwable ignored) { }
        try {
            b.getClass().getMethod("setShortCriticalText", CharSequence.class).invoke(b, Math.max(0, Math.min(100, pct)) + "%");
        } catch (Throwable ignored) { }
        try {
            Class<?> c = Class.forName("android.app.Notification$ProgressStyle");
            Object st = c.getConstructor().newInstance();
            c.getMethod("setProgress", int.class).invoke(st, Math.max(0, Math.min(100, pct)));
            c.getMethod("setProgressIndeterminate", boolean.class).invoke(st, pct <= 0);
            c.getMethod("setStyledByProgress", boolean.class).invoke(st, true);
            b.getClass().getMethod("setStyle", Class.forName("android.app.Notification$Style")).invoke(b, st);
        } catch (Throwable ignored) { }
    }

    static void notifyResult(Context c, Installer.Job job, Installer.Outcome out) {
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder n = builder(c, CH_RESULT)
                .setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle(job.label)
                .setContentText(out.ok ? "Installed" : ("Failed: " + (out.code.length() > 0 ? out.code : out.msg)))
                .setAutoCancel(true)
                .setContentIntent(job.quietProgress ? null : openApp(c));
        if (out.ok && job.opts.clearSec > 0 && Build.VERSION.SDK_INT >= 26) n.setTimeoutAfter(job.opts.clearSec * 1000L);
        Notification nn = n.build();
        nm.notify(NID.incrementAndGet(), nn);
    }
}
