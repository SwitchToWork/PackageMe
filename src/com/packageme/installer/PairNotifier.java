package com.packageme.installer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Asks for the pairing code the way Shizuku does: as soon as the pairing service is advertised, a notification
 * appears and tapping it opens the code prompt. Nothing is posted unless wireless debugging is the authorizer.
 */
final class PairNotifier {
    private static final String CH = "pairing";
    private static final int ID = 78;

    static void ask(Context c, String host, int port) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                nm.createNotificationChannel(new NotificationChannel(CH, "Wireless debugging",
                        NotificationManager.IMPORTANCE_HIGH));
            }
            Intent open = new Intent(c, MainActivity.class)
                    .putExtra("openPairing", port)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 41, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_IMMUTABLE : 0));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CH) : new Notification.Builder(c);
            nm.notify(ID, b.setSmallIcon(R.drawable.ic_stat_packageme)
                    .setContentTitle("Wireless debugging found")
                    .setContentText("Tap to enter the six-digit pairing code")
                    .setAutoCancel(true).setContentIntent(pi).build());
            Journal.add("pairing notification for " + host + ":" + port);
        } catch (Throwable t) { Journal.add("pairing notification failed: " + t); }
    }

    static void clear(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.cancel(ID);
        } catch (Throwable ignored) { }
    }
}
