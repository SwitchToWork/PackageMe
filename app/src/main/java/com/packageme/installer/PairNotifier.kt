package com.packageme.installer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Asks for the pairing code the way Shizuku does: as soon as the pairing service is advertised, a notification
 * appears and tapping it opens the code prompt. Nothing is posted unless wireless debugging is the authorizer.
 */
object PairNotifier {
    private const val CH = "pairing"
    private const val ID = 78

    fun ask(c: Context, host: String, port: Int) {
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CH, "Wireless debugging", NotificationManager.IMPORTANCE_HIGH)
                )
            }
            val open = Intent(c, MainActivity::class.java)
                .putExtra("openPairing", port)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(
                c, 41, open,
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE else 0)
            )
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CH) else Notification.Builder(c)
            nm.notify(
                ID,
                b.setSmallIcon(R.drawable.ic_stat_packageme)
                    .setContentTitle("Wireless debugging found")
                    .setContentText("Tap to enter the six-digit pairing code")
                    .setAutoCancel(true).setContentIntent(pi).build()
            )
            Journal.add("pairing notification for $host:$port")
        } catch (t: Throwable) {
            Journal.add("pairing notification failed: $t")
        }
    }

    fun clear(c: Context) {
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(ID)
        } catch (ignored: Throwable) {
        }
    }
}
