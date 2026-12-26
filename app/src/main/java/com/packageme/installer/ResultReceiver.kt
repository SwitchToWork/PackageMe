package com.packageme.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import java.util.concurrent.CountDownLatch

/** Receives the PackageInstaller status for both installs and uninstalls. */
class ResultReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try {
            val rid = i.getIntExtra("rid", -1)
            val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                val confirm: Intent? = i.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    c.startActivity(confirm)
                }
                return // the final status arrives in a second broadcast
            }
            val code: String
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> code = "OK"
                PackageInstaller.STATUS_FAILURE_ABORTED -> code = "USER_ABORTED"
                PackageInstaller.STATUS_FAILURE_BLOCKED -> code = "BLOCKED"
                PackageInstaller.STATUS_FAILURE_CONFLICT -> code = "CONFLICT"
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> code = "INCOMPATIBLE"
                PackageInstaller.STATUS_FAILURE_INVALID -> code = "INVALID"
                PackageInstaller.STATUS_FAILURE_STORAGE -> code = "STORAGE"
                else -> code = "FAILED"
            }
            val o = Installer.Outcome(
                status == PackageInstaller.STATUS_SUCCESS, code,
                if (msg == null) "" else msg
            )
            Installer.DONE[rid] = o
            val l: CountDownLatch? = Installer.WAIT[rid]
            if (l != null) l.countDown()
        } catch (ignored: Throwable) {
        }
    }
}
