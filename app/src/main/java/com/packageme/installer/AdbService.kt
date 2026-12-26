package com.packageme.installer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

import org.json.JSONObject

/**
 * Keeps the adb connection to this phone alive in the background, the way Shizuku keeps its server alive:
 * connect once, and every install or debloat action goes through it until the user disconnects or the phone
 * reboots. It reconnects on its own when the link drops or wireless debugging restarts on a new port.
 */
class AdbService : Service() {

    @Volatile
    private var stop = false
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val host = intent?.getStringExtra("host") ?: "127.0.0.1"
        val port = intent?.getIntExtra("port", 5555) ?: 5555
        val tls = intent != null && intent.getBooleanExtra("tls", false)

        channel()
        startForeground(NID, note("Connecting to " + host + ":" + port, false))

        if (worker == null || !worker!!.isAlive()) {
            this.stop = false
            worker = Thread(Runnable {
                var backoff = 2000
                var failures = 0
                while (!this@AdbService.stop && wanted) {
                    try {
                        if (!Adb.get().isConnected()) {
                            Adb.get().connect(host, port, 8000, tls)
                            backoff = 2000
                            failures = 0
                            notifyState(true, "Connected to " + host + ":" + port)
                        } else {
                            /* a cheap command proves the link is still there */
                            Adb.get().shell("echo ok")
                        }
                    } catch (t: Throwable) {
                        notifyState(false, t.message.toString())
                        try { Adb.get().close() } catch (ignored: Throwable) { }
                        failures++
                        if (failures >= 3) { Journal.add("adb daemon gave up after " + failures + " tries"); break }
                        try { Thread.sleep(backoff.toLong()) } catch (ignored: InterruptedException) { }
                        backoff = minOf(backoff * 2, 60000)
                        continue
                    }
                    try { Thread.sleep(15000L) } catch (ignored: InterruptedException) { }
                }
                try { Adb.get().close() } catch (ignored: Throwable) { }
                wanted = false
                try { stopForeground(true) } catch (ignored: Throwable) { }
                try { stopSelf() } catch (ignored: Throwable) { }
            }, "adb-daemon")
            worker!!.start()
        }
        return START_STICKY
    }

    private fun notifyState(ok: Boolean, msg: String?) {
        try {
            val e = JSONObject()
            e.put("t", "adbState")
            e.put("ok", ok)
            e.put("msg", if (msg == null) "" else msg)
            Bus.emit(e.toString())
        } catch (ignored: Throwable) { }
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NID, note(if (ok) msg else "Reconnecting…", ok))
        } catch (ignored: Throwable) { }
    }

    private fun channel() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CH) == null) {
                val c = NotificationChannel(CH, "Wireless debugging", NotificationManager.IMPORTANCE_LOW)
                c.setShowBadge(false)
                nm.createNotificationChannel(c)
            }
        } catch (ignored: Throwable) { }
    }

    private fun note(text: String?, ok: Boolean): Notification {
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE else 0))
        val b = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, CH) else Notification.Builder(this)
        return b.setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle("PackageMe · wireless debugging")
                .setContentText(text)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(pi).build()
    }

    override fun onDestroy() {
        this.stop = true
        wanted = false
        try { stopForeground(true) } catch (ignored: Throwable) { }
        try { Adb.get().close() } catch (ignored: Throwable) { }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    companion object {
        const val CH = "adb"
        const val NID = 77

        @Volatile
        private var wanted = false

        @JvmStatic
        fun isWanted(): Boolean {
            return wanted
        }

        @JvmStatic
        fun start(c: Context, host: String, port: Int, tls: Boolean) {
            wanted = true
            val i = Intent(c, AdbService::class.java)
            i.putExtra("host", host).putExtra("port", port).putExtra("tls", tls)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }

        @JvmStatic
        fun stop(c: Context) {
            wanted = false
            try { c.stopService(Intent(c, AdbService::class.java)) } catch (ignored: Throwable) { }
        }
    }
}
