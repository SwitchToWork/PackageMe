package com.packageme.installer.ui

import android.content.Context
import com.packageme.installer.Net
import com.packageme.installer.Pkg

/** Downloads an https link and hands the file to the same analysis the picker uses. */
object LinkInstall {
    fun start(context: Context, url: String) {
        Thread {
            try {
                val slot = Pkg.newSlot(context)
                val f = Net.download(slot, url, { _, _, _ -> }, Net.Cancel())
                val gs = Pkg.analyze(context, listOf(f), slot)
                InstallerFlow.publish(context, gs)
            } catch (t: Throwable) {
                Pm.toast("Download failed: ${t.message}")
            }
        }.start()
    }
}
