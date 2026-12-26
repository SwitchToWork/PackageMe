package com.packageme.installer

import android.content.Context
import android.content.pm.PackageManager

import java.io.File
import java.io.InputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.ArrayList

/**
 * The Android side of cloning, ported from InstallerX: keeps the key clones are signed with, finds a
 * free package name, and rewrites every apk of a package (base and splits) to that name.
 */
object Cloner {

    private const val KEYSTORE = "clone.p12"
    private const val STORE_PASS = "installerx"
    private const val ALIAS = "clone"

    private var key: PrivateKey? = null
    private var cert: X509Certificate? = null

    @Synchronized
    private fun load(ctx: Context) {
        if (key != null && cert != null) return
        val ks = KeyStore.getInstance("PKCS12")
        ctx.assets.open(KEYSTORE).use { input ->
            ks.load(input, STORE_PASS.toCharArray())
        }
        val k = ks.getKey(ALIAS, STORE_PASS.toCharArray()) as PrivateKey?
        val c = ks.getCertificate(ALIAS) as X509Certificate?
        if (k == null || c == null) throw Exception("The clone key is missing from the app")
        key = k
        cert = c
    }

    /** The first clone name that is not installed yet. */
    fun freeName(ctx: Context, pkg: String): String {
        val pm = ctx.packageManager
        for (i in 0 until 200) {
            val candidate = Clone.cloneName(pkg, i)
            try {
                pm.getPackageInfo(candidate, 0)
            } catch (free: PackageManager.NameNotFoundException) {
                return candidate
            }
        }
        return Clone.cloneName(pkg, (System.currentTimeMillis() % 17576).toInt())
    }

    /** Rewrites base + splits to [newPkg]; the results live in the app cache. */
    fun cloneAll(ctx: Context, apks: List<File>, newPkg: String): List<File> {
        return cloneAll(ctx, apks, newPkg, null)
    }

    fun cloneAll(ctx: Context, apks: List<File>, newPkg: String, steps: Clone.Steps?): List<File> {
        load(ctx)
        val dir = File(ctx.cacheDir, "clones/$newPkg")
        if (!dir.exists() && !dir.mkdirs()) throw Exception("Cannot create $dir")
        val out = ArrayList<File>()
        for (apk in apks) {
            val target = File(dir, apk.name)
            val r = Clone.cloneApk(apk, target, newPkg, key!!, cert!!, steps)
            if (!r.ok) throw Exception("Clone failed: " + r.message)
            out.add(target)
        }
        return out
    }

    /** Removes the rewritten copies once they are installed. */
    fun clean(ctx: Context, newPkg: String) {
        try {
            Pkg.deleteTree(File(ctx.cacheDir, "clones/$newPkg"))
        } catch (ignored: Throwable) {
        }
    }
}
