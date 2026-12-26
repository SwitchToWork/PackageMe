package com.packageme.installer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

import org.json.JSONObject

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Runs installs one after another, in the foreground so Android keeps them alive when the app is closed. */
class InstallService : Service() {

    companion object {
        const val CH_PROGRESS = "progress"
        const val CH_QUIET = "progress_quiet"
        const val CH_RESULT = "result"
        private const val FG_ID = 71
        private val POOL: ExecutorService = Executors.newSingleThreadExecutor()
        private val JOBS = ConcurrentHashMap<String, Installer.Job>()
        private val ACTIVE = AtomicInteger(0)
        private val NID = AtomicInteger(200)

        @JvmStatic
        fun enqueue(c: Context, job: Installer.Job) {
            JOBS[job.id] = job
            val i = Intent(c, InstallService::class.java).putExtra("id", job.id)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }

        @JvmStatic
        fun cancel(id: String) {
            val j = JOBS[id]
            if (j != null) j.cancelled = true
        }

        @JvmStatic
        fun ensureChannels(c: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CH_PROGRESS, "Install progress", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_RESULT, "Install results", NotificationManager.IMPORTANCE_DEFAULT)
            )
            val q = NotificationChannel(CH_QUIET, "Install in progress", NotificationManager.IMPORTANCE_MIN)
            q.setShowBadge(false)
            q.setSound(null, null)
            q.enableVibration(false)
            q.setDescription("A quiet note while the install panel is on screen")
            nm.createNotificationChannel(q)
        }

        private fun builder(c: Context, ch: String): Notification.Builder {
            return if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, ch) else Notification.Builder(c)
        }

        private fun openApp(c: Context): PendingIntent {
            val i = Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(
                c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        @JvmStatic
        fun quietNote(c: Context, title: String): Notification {
            return builder(c, CH_QUIET)
                .setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle(title)
                .setContentText("Installing in PackageMe")
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(openApp(c))
                .build()
        }

        @JvmStatic
        fun progressNote(c: Context, title: String, pct: Int, text: String): Notification {
            val b = builder(c, CH_PROGRESS)
                .setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle(title).setContentText(text)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(openApp(c))
            b.setProgress(100, Math.max(0, Math.min(100, pct)), pct <= 0)
            if (Build.VERSION.SDK_INT >= 36) liveActivity(b, pct)
            return b.build()
        }

        /**
         * Android 16+: ask for a "live" (promoted ongoing) notification with a progress style and a short chip text.
         * Everything goes through reflection and is wrapped in try/catch, so older systems and any API
         * difference simply keep the normal progress notification.
         */
        private fun liveActivity(b: Notification.Builder, pct: Int) {
            try {
                val ex = android.os.Bundle()
                ex.putBoolean("android.requestPromotedOngoing", true)
                b.addExtras(ex)
            } catch (ignored: Throwable) {
            }
            try {
                b.javaClass.getMethod("setShortCriticalText", CharSequence::class.java)
                    .invoke(b, Math.max(0, Math.min(100, pct)).toString() + "%")
            } catch (ignored: Throwable) {
            }
            try {
                val c = Class.forName("android.app.Notification\$ProgressStyle")
                val st = c.getConstructor().newInstance()
                c.getMethod("setProgress", Int::class.java).invoke(st, Math.max(0, Math.min(100, pct)))
                c.getMethod("setProgressIndeterminate", Boolean::class.java).invoke(st, pct <= 0)
                c.getMethod("setStyledByProgress", Boolean::class.java).invoke(st, true)
                b.javaClass.getMethod("setStyle", Class.forName("android.app.Notification\$Style")).invoke(b, st)
            } catch (ignored: Throwable) {
            }
        }

        @JvmStatic
        fun notifyResult(c: Context, job: Installer.Job, out: Installer.Outcome) {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val n = builder(c, CH_RESULT)
                .setSmallIcon(R.drawable.ic_stat_packageme)
                .setContentTitle(job.label)
                .setContentText(if (out.ok) "Installed" else ("Failed: " + (if (out.code.length > 0) out.code else out.msg)))
                .setAutoCancel(true)
                .setContentIntent(if (job.quietProgress) null else openApp(c))
            if (out.ok && job.opts.clearSec > 0 && Build.VERSION.SDK_INT >= 26) n.setTimeoutAfter(job.opts.clearSec * 1000L)
            val nn = n.build()
            nm.notify(NID.incrementAndGet(), nn)
        }
    }

    override fun onBind(i: Intent?): IBinder? {
        return null
    }

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val id = if (intent == null) null else intent.getStringExtra("id")
        val job = if (id == null) null else JOBS[id]
        ACTIVE.incrementAndGet()
        val label = if (job == null) "Installer" else job.label
        val n = if (job != null && job.quietProgress) quietNote(this, label)
        else progressNote(this, label, 0, "Queued")
        try {
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(FG_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(FG_ID, n)
        } catch (ignored: Throwable) {
        }
        if (job == null) {
            finishOne()
            return START_NOT_STICKY
        }

        POOL.execute(Runnable {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val out: Installer.Outcome = try {
                Installer.install(this@InstallService, job, Installer.Progress { stage, pct, msg ->
                    try {
                        val e = JSONObject()
                        /* a line of the module's own output: its own event, so it is not mistaken for a stage */
                        e.put("t", if ("log" == stage) "moduleLog" else "progress")
                        e.put("id", job.id)
                        e.put("stage", stage)
                        e.put("pct", pct)
                        e.put("msg", msg)
                        Bus.emit(e.toString())
                        if ("log" != stage) {
                            if (!job.quietProgress)
                                nm.notify(FG_ID, progressNote(this@InstallService, job.label, pct, msg))
                        }
                        /* quiet mode posts nothing at all: the panel already shows the same numbers */
                    } catch (ignored: Throwable) {
                    }
                })
            } catch (t: Throwable) {
                Installer.Outcome(false, "EXCEPTION", t.message.toString())
            }
            JOBS.remove(job.id)
            try {
                val e = JSONObject()
                e.put("t", "result")
                e.put("id", job.id)
                e.put("pkg", job.pkg)
                e.put("label", job.label)
                e.put("ok", out.ok)
                e.put("code", out.code)
                e.put("msg", out.msg)
                if (out.clone.length > 0) e.put("clone", out.clone)
                if (out.method.length > 0) e.put("method", out.method)
                // A result that arrives after the UI was closed has no analysed
                // group to borrow from, so the row used to lose its icon and
                // version. Look them up from the freshly installed package.
                try {
                    val pi: PackageInfo = packageManager.getPackageInfo(job.pkg, 0)
                    e.put("versionName", if (pi.versionName == null) "" else pi.versionName)
                    e.put("icon", Pkg.iconData(packageManager.getApplicationIcon(job.pkg), 72))
                } catch (ignored: Throwable) {
                }
                Bus.emit(e.toString())
            } catch (ignored: Throwable) {
            }
            try {
                notifyResult(this@InstallService, job, out)
            } catch (ignored: Throwable) {
            }
            finishOne()
        })
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun finishOne() {
        if (ACTIVE.decrementAndGet() <= 0) {
            try {
                stopForeground(true)
            } catch (ignored: Throwable) {
            }
            stopSelf()
        }
    }
}
