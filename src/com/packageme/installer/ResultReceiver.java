package com.packageme.installer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import java.util.concurrent.CountDownLatch;

/** Receives the PackageInstaller status for both installs and uninstalls. */
public class ResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            int rid = i.getIntExtra("rid", -1);
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(confirm);
                }
                return; // the final status arrives in a second broadcast
            }
            String code;
            switch (status) {
                case PackageInstaller.STATUS_SUCCESS: code = "OK"; break;
                case PackageInstaller.STATUS_FAILURE_ABORTED: code = "USER_ABORTED"; break;
                case PackageInstaller.STATUS_FAILURE_BLOCKED: code = "BLOCKED"; break;
                case PackageInstaller.STATUS_FAILURE_CONFLICT: code = "CONFLICT"; break;
                case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE: code = "INCOMPATIBLE"; break;
                case PackageInstaller.STATUS_FAILURE_INVALID: code = "INVALID"; break;
                case PackageInstaller.STATUS_FAILURE_STORAGE: code = "STORAGE"; break;
                default: code = "FAILED";
            }
            Installer.Outcome o = new Installer.Outcome(status == PackageInstaller.STATUS_SUCCESS, code, msg == null ? "" : msg);
            Installer.DONE.put(rid, o);
            CountDownLatch l = Installer.WAIT.get(rid);
            if (l != null) l.countDown();
        } catch (Throwable ignored) { }
    }
}
