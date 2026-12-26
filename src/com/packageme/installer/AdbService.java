package com.packageme.installer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONObject;

/**
 * Keeps the adb connection to this phone alive in the background, the way Shizuku keeps its server alive:
 * connect once, and every install or debloat action goes through it until the user disconnects or the phone
 * reboots. It reconnects on its own when the link drops or wireless debugging restarts on a new port.
 */
public final class AdbService extends Service {

    static final String CH = "adb";
    static final int NID = 77;
    private static volatile boolean wanted;
    private volatile boolean stop;
    private Thread worker;

    static boolean isWanted() { return wanted; }

    static void start(Context c, String host, int port, boolean tls) {
        wanted = true;
        Intent i = new Intent(c, AdbService.class);
        i.putExtra("host", host).putExtra("port", port).putExtra("tls", tls);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void stop(Context c) {
        wanted = false;
        try { c.stopService(new Intent(c, AdbService.class)); } catch (Throwable ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final String host = intent != null && intent.getStringExtra("host") != null
                ? intent.getStringExtra("host") : "127.0.0.1";
        final int port = intent != null ? intent.getIntExtra("port", 5555) : 5555;
        final boolean tls = intent != null && intent.getBooleanExtra("tls", false);

        channel();
        startForeground(NID, note("Connecting to " + host + ":" + port, false));

        if (worker == null || !worker.isAlive()) {
            stop = false;
            worker = new Thread(new Runnable() {
                public void run() {
                    int backoff = 2000;
                    int failures = 0;
                    while (!stop && wanted) {
                        try {
                            if (!Adb.get().isConnected()) {
                                Adb.get().connect(host, port, 8000, tls);
                                backoff = 2000;
                                failures = 0;
                                notifyState(true, "Connected to " + host + ":" + port);
                            } else {
                                /* a cheap command proves the link is still there */
                                Adb.get().shell("echo ok");
                            }
                        } catch (Throwable t) {
                            notifyState(false, String.valueOf(t.getMessage()));
                            try { Adb.get().close(); } catch (Throwable ignored) { }
                            failures++;
                            if (failures >= 3) { Journal.add("adb daemon gave up after " + failures + " tries"); break; }
                            try { Thread.sleep(backoff); } catch (InterruptedException ignored) { }
                            backoff = Math.min(backoff * 2, 60000);
                            continue;
                        }
                        try { Thread.sleep(15000); } catch (InterruptedException ignored) { }
                    }
                    try { Adb.get().close(); } catch (Throwable ignored) { }
                    wanted = false;
                    try { stopForeground(true); } catch (Throwable ignored) { }
                    try { stopSelf(); } catch (Throwable ignored) { }
                }
            }, "adb-daemon");
            worker.start();
        }
        return START_STICKY;
    }

    private void notifyState(boolean ok, String msg) {
        try {
            JSONObject e = new JSONObject();
            e.put("t", "adbState");
            e.put("ok", ok);
            e.put("msg", msg == null ? "" : msg);
            Bus.emit(e.toString());
        } catch (Throwable ignored) { }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(NID, note(ok ? msg : "Reconnecting…", ok));
        } catch (Throwable ignored) { }
    }

    private void channel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm.getNotificationChannel(CH) == null) {
                NotificationChannel c = new NotificationChannel(CH, "Wireless debugging", NotificationManager.IMPORTANCE_LOW);
                c.setShowBadge(false);
                nm.createNotificationChannel(c);
            }
        } catch (Throwable ignored) { }
    }

    private Notification note(String text, boolean ok) {
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle("PackageMe · wireless debugging")
                .setContentText(text)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(pi).build();
    }

    @Override
    public void onDestroy() {
        stop = true;
        wanted = false;
        try { stopForeground(true); } catch (Throwable ignored) { }
        try { Adb.get().close(); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
