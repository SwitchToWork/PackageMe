package com.packageme.installer.ui

import android.content.Context
import com.packageme.installer.Net
import com.packageme.installer.Pkg

/** Downloads an https link and hands the file to the same analysis the picker uses. */
object LinkInstall {
    fun start(context: Context, url: String) {
        val cancel = Net.Cancel()
        InstallerFlow.beginDownload(cancel)
        Thread {
            try {
                val slot = Pkg.newSlot(context)
                val f =
                    Net.download(
                        slot,
                        url,
                        { pct, done, total -> InstallerFlow.downloadProgress(pct, done, total) },
                        cancel,
                    )
                InstallerFlow.endDownload()
                if (!cancel.on) {
                    val gs = Pkg.analyze(context, listOf(f), slot)
                    InstallerFlow.publish(context, gs)
                }
            } catch (t: Throwable) {
                InstallerFlow.endDownload()
                Pm.toast("Download failed: ${t.message}")
            }
        }.start()
    }
}
