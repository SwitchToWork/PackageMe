package com.packageme.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

import org.json.JSONArray
import org.json.JSONObject

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.ArrayList
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.regex.Pattern

/** The install / uninstall engine. One code path for Root and Shizuku (pm), one for the system PackageInstaller. */
object Installer {

    const val ACTION_RESULT = "com.packageme.installer.RESULT"
    private val PKG = Pattern.compile("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
    private val IDS = AtomicInteger(1000)

    // ------------------------------------------------------------------ options
    class Opts {
        @JvmField
        var mode: String = "auto"          // auto | root | shizuku | system

        @JvmField
        var replace: Boolean = true        // -r

        @JvmField
        var downgrade: Boolean = false     // -d

        @JvmField
        var testOnly: Boolean = false      // -t

        @JvmField
        var grantAll: Boolean = false      // -g

        @JvmField
        var allUsers: Boolean = false      // --user all

        @JvmField
        var userId: Int = 0

        @JvmField
        var bypassTarget: Boolean = false  // --bypass-low-target-sdk-block

        @JvmField
        var skipVerify: Boolean = true     // --skip-verification: the scan reads the whole package again

        @JvmField
        var installer: String = ""         // -i <package>, declares the install source

        @JvmField
        var reason: Int = 0                // --install-reason

        @JvmField
        var dexopt: String = ""            // "", speed-profile, speed, everything, quicken

        @JvmField
        var deleteSource: Boolean = true

        @JvmField
        var copyObb: Boolean = true

        @JvmField
        var sigCheck: Boolean = true          // compare certificates before installing (a client-side check)

        @JvmField
        var deleteOriginal: Boolean = false // also remove the file the user picked (when Android allows it)

        @JvmField
        var clearSec: Int = 0               // success notification disappears after this many seconds (0 = stays)

        companion object {
            fun from(o: JSONObject?): Opts {
                val p = Opts()
                if (o == null) return p
                p.mode = o.optString("mode", "auto")
                p.replace = o.optBoolean("replace", true)
                p.downgrade = o.optBoolean("downgrade", false)
                p.skipVerify = o.optBoolean("skipVerify", true)
                p.testOnly = o.optBoolean("testOnly", false)
                p.grantAll = o.optBoolean("grantAll", false)
                p.allUsers = o.optBoolean("allUsers", false)
                p.userId = o.optInt("userId", 0)
                p.bypassTarget = o.optBoolean("bypassTarget", false)
                p.installer = o.optString("installer", "")
                p.reason = o.optInt("reason", 0)
                p.dexopt = o.optString("dexopt", "")
                p.deleteSource = o.optBoolean("deleteSource", true)
                p.copyObb = o.optBoolean("copyObb", true)
                p.sigCheck = o.optBoolean("sigCheck", true)
                p.deleteOriginal = o.optBoolean("deleteOriginal", false)
                p.clearSec = Math.max(0, Math.min(600, o.optInt("clearSec", 0)))
                return p
            }
        }
    }

    class Job {
        @JvmField
        var id: String = ""

        @JvmField
        var pkg: String = ""

        @JvmField
        var label: String = ""

        @JvmField
        var clone: Boolean = false                 // install a second copy under a free package name

        @JvmField
        var cloneName: String = ""         // set once the rewrite succeeded

        @JvmField
        val files: MutableList<File> = ArrayList()

        @JvmField
        val obbFiles: MutableList<File> = ArrayList()

        @JvmField
        val obbRel: MutableList<String> = ArrayList()

        @JvmField
        var opts: Opts = Opts()

        @JvmField
        var background: Boolean = false

        @JvmField
        var module: Boolean = false

        @JvmField
        var quietProgress: Boolean = false          // the panel is on screen, so the notification stays quiet

        @Volatile
        @JvmField
        var cancelled: Boolean = false
    }

    class Outcome(@JvmField var ok: Boolean, @JvmField var code: String, @JvmField var msg: String) {
        @JvmField
        var clone: String = ""

        @JvmField
        var method: String = ""
    }

    fun interface Progress {
        fun on(stage: String, pct: Int, msg: String)
    }

    // ------------------------------------------------------------------ parsing a job from the UI
    fun parse(c: Context, o: JSONObject): Job {
        val j = Job()
        j.id = o.getString("id")
        j.pkg = o.optString("pkg", "")
        j.label = o.optString("label", j.pkg)
        j.background = o.optBoolean("background", false)
        j.quietProgress = o.optBoolean("quietProgress", false)
        j.clone = o.optBoolean("clone", false)
        j.module = o.optBoolean("module", false)
        j.opts = Opts.from(o.optJSONObject("opts"))
        if (j.opts.installer.length > 0 && !PKG.matcher(j.opts.installer).matches())
            throw IllegalArgumentException("Invalid installer package name")
        val fs = o.getJSONArray("files")
        for (i in 0 until fs.length()) {
            val f = File(fs.getString(i))
            if (!Pkg.insideCache(c, f) || !f.isFile) throw IllegalArgumentException("Unknown file")
            j.files.add(f)
        }
        if (j.files.isEmpty()) throw IllegalArgumentException("Nothing selected")
        val ob = o.optJSONArray("obbs")
        if (ob != null) {
            for (i in 0 until ob.length()) {
                val b = ob.getJSONObject(i)
                val f = File(b.getString("path"))
                val rel = b.optString("rel", "")
                if (!Pkg.insideCache(c, f) || !f.isFile) continue
                if (!rel.startsWith("Android/obb/") || rel.contains("..")) continue
                j.obbFiles.add(f)
                j.obbRel.add(rel)
            }
        }
        return j
    }

    // ------------------------------------------------------------------ which authorizer
    /** Returns a shell launcher for the requested mode, or null for the system installer. Sets modeUsed[0]. */
    fun pick(mode: String, modeUsed: Array<String?>): Shell.Launcher? {
        if ("adb" == mode) {
            if (Adb.get().isConnected()) {
                modeUsed[0] = "ADB"
                return Shell.adb()
            }
            modeUsed[0] = "none"
            return null
        }
        if ("auto" == mode && Adb.get().isConnected()) {
            modeUsed[0] = "ADB"
            return Shell.adb()
        }
        if ("shizuku" == mode || "auto" == mode) {
            val s = Shell.shizuku()
            if (s != null) {
                modeUsed[0] = "Shizuku"
                return s
            }
            if ("shizuku" == mode) {
                modeUsed[0] = "none"
                return null
            }
        }
        if ("root" == mode || "auto" == mode) {
            if (Shell.rootAvailable(false)) {
                modeUsed[0] = "Root"
                return Shell.root()
            }
            if ("root" == mode) {
                modeUsed[0] = "none"
                return null
            }
        }
        modeUsed[0] = "System"
        return null
    }

    // ------------------------------------------------------------------ install
    fun install(c: Context, j: Job, p: Progress?): Outcome {
        if (j.clone) {
            val bad = cloneJob(c, j, p)
            if (bad != null) return bad
        }
        /* "system" means hand the package to Android's own installer — the only install path that needs no
           root, no Shizuku and no system-app rights. */
        val used = arrayOfNulls<String>(1)
        val l = pick(if (j.module) "root" else j.opts.mode, used)
        if ("none" == used[0]) {
            return Outcome(
                false, "NO_AUTHORIZER",
                if (j.opts.mode == "root") "Root access was not granted." else "Shizuku is not running or has not been allowed."
            )
        }
        Journal.add(
            "install " + j.pkg + " via " + used[0] + " (" + j.files.size + " file(s)"
                    + (if (j.opts.sigCheck) ", signature check on" else ", signature check off") + ")"
        )
        var r: Outcome
        try {
            if (j.module) r = flashModule(c, l, j, p)
            else r = if (l != null) installShell(c, l, j, p) else installSession(c, j, p)
        } catch (t: Throwable) {
            r = Outcome(false, "EXCEPTION", t.message.toString())
        }
        Journal.add((if (r.ok) "OK   " else "FAIL ") + j.pkg + " " + r.code + " " + r.msg)

        if (r.ok && l != null) {
            try {
                if (j.opts.copyObb && j.obbFiles.isNotEmpty()) copyObbs(l, j, p)
                if (j.opts.dexopt.length > 0 && j.pkg.length > 0 && PKG.matcher(j.pkg).matches()) {
                    val pp = p!!
                    pp.on("dexopt", 96, "Optimising")
                    val why = optimise(l, j.pkg, safeMode(j.opts.dexopt), p)
                    if (why == null) {
                        pp.on("dexopt", 98, "Optimised")
                    } else {
                        Journal.add("dexopt " + j.pkg + " failed: " + why)
                        var shortWhy = why.replace("\n", " ")
                        if (shortWhy.length > 90) shortWhy = shortWhy.substring(0, 90) + "…"
                        pp.on("dexopt", 98, "Installed, but optimising failed: " + shortWhy)
                    }
                }
            } catch (t: Throwable) {
                Journal.add("post-install step failed: " + t.message)
            }
        }
        if (r.ok && j.opts.deleteOriginal) {
            try {
                for (f in j.files) {
                    val sl = Pkg.slotOf(c, f)
                    if (sl != null) Originals.deleteFor(c, sl)
                }
            } catch (ignored: Throwable) {
            }
        }
        if (r.ok && j.opts.deleteSource) {
            for (f in j.files) {
                try {
                    f.delete()
                } catch (ignored: Throwable) {
                }
            }
            if (j.cloneName.length > 0) Cloner.clean(c, j.cloneName)
        }
        r.clone = j.cloneName
        r.method = used[0] ?: ""
        return r
    }

    /**
     * Rewrites the package (base and every split) under a free name, so it installs beside the original.
     * Returns null when the clone is ready to install, or the outcome to report when it is not.
     */
    private fun cloneJob(c: Context, j: Job, p: Progress?): Outcome? {
        var name: String? = null
        try {
            p!!.on("clone", 1, "Cloning")
            val newName = Cloner.freeName(c, j.pkg)
            name = newName
            val pp = p
            val stage = intArrayOf(1)
            val out = Cloner.cloneAll(c, j.files, newName, Clone.Steps { what ->
                stage[0] = Math.min(stage[0] + 1, 4)
                pp!!.on("clone", stage[0], what)
            })
            val readBack = Clone.packageOf(out[0])
            if (newName != readBack) {
                Cloner.clean(c, newName)
                return Outcome(
                    false, "CLONE_FAILED", "The clone still carries the package name "
                            + readBack + ". This APK cannot be rewritten, so installing it would replace the original."
                )
            }
            j.files.clear()
            j.files.addAll(out)
            j.pkg = newName
            j.cloneName = newName
            j.opts.replace = false    // a clone is a fresh package
            j.opts.downgrade = false
            p!!.on("clone", 5, "Installing as $newName")
            Journal.add("clone " + newName + " from " + out.size + " file(s)")
            return null
        } catch (t: Throwable) {
            val n = name
            if (n != null) Cloner.clean(c, n)
            Journal.add("clone failed: " + t.message)
            return Outcome(false, "CLONE_FAILED", t.message.toString())
        }
    }

    /** A shell-safe single-quoted path. */
    fun q(s: String?): String {
        return "'" + (if (s == null) "" else s.replace("'", "'\\''")) + "'"
    }

    // ------------------------------------------------------------------ root modules (Magisk / KernelSU / APatch)

    /**
     * Compiles a package, trying every form the platform accepts. One command is not enough: `cmd package compile`
     * is missing on some ROMs, `-f` is refused for system apps on others, and a large game needs far longer than
     * the default wait. Returns null on success, or the last error text.
     */
    fun optimiseNow(l: Shell.Launcher?, pkg: String, mode: String, p: Progress?): String? =
        optimise(l, pkg, mode, p)

    private fun optimise(l: Shell.Launcher?, pkg: String, mode: String, p: Progress?): String? {
        /* dex2oat on a big game can run for minutes; the panel keeps showing the stage meanwhile */
        val tries = arrayOf(
            arrayOf("cmd package compile -m $mode -f $pkg", "compile $mode"),
            arrayOf("cmd package compile -m $mode $pkg", "compile without force"),
            arrayOf("pm compile -m $mode -f $pkg", "pm compile"),
            arrayOf("cmd package compile --full -m speed -f $pkg", "full speed"),
            arrayOf("cmd package compile -m verify -f $pkg", "verify only")
        )
        var last: String? = null
        for (i in tries.indices) {
            try {
                p!!.on("dexopt", 96, "Optimising · " + tries[i][1])
                val r = Shell.run(l, tries[i][0], null, null)
                val out = r.out.trim()
                val bad = r.code != 0 || out.contains("Failure") || out.contains("Error:") || out.contains("Exception")
                if (!bad) return null
                last = if (out.length > 0) out else ("exit " + r.code)
                Journal.add("dexopt try " + tries[i][1] + " -> " + last)
            } catch (t: Throwable) {
                last = t.message.toString()
            }
        }
        return last
    }

    private fun flashModule(c: Context, l: Shell.Launcher?, j: Job, p: Progress?): Outcome {
        if (l == null || "Root" != l.name()) return Outcome(false, "NEEDS_ROOT", "Flashing a module needs root access.")
        val zip = j.files[0]
        val path = zip.absolutePath
        if (!path.matches(Regex("[A-Za-z0-9_./-]+"))) return Outcome(false, "BAD_PATH", "Unsafe file path")
        p!!.on("prepare", 10, "Looking for a module manager")
        var cmd: String? = null
        var mgr: String? = null
        /* the manager binaries live in different folders per root solution, so extend PATH first */
        val env = "export PATH=\$PATH:/data/adb/ksu/bin:/data/adb/ap/bin:/data/adb/magisk:/debug_ramdisk; "
        if (Shell.run(l, env + "command -v ksud", null, null).out.contains("ksud")) {
            cmd = "ksud module install " + q(path)
            mgr = "KernelSU"
        } else if (Shell.run(l, env + "command -v apd", null, null).out.contains("apd")) {
            cmd = "apd module install " + q(path)
            mgr = "APatch"
        } else if (Shell.run(l, env + "command -v magisk", null, null).out.contains("magisk")) {
            cmd = "magisk --install-module " + q(path)
            mgr = "Magisk"
        }
        if (cmd == null) return Outcome(false, "NO_MANAGER", "No Magisk, KernelSU or APatch command line was found.")
        p!!.on("commit", 40, "Flashing with $mgr")
        /* the manager prints what it is doing — the volume-key questions, the extraction, every step. Streamed
           line by line instead of being swallowed, which is what "Flashing Magisk module" with no detail was. */
        val r = Shell.runStreaming(l, env + cmd, Shell.Line { text -> p!!.on("log", -1, text) })
        Journal.add("module " + j.pkg + " via " + mgr + " exit " + r.code)
        if (r.ok()) return Outcome(true, "OK", "Flashed with $mgr. Reboot to apply.")
        /* managers often exit 0 but print a failure, and the last lines say why */
        val out = r.out
        val failed = out.contains("! Failed") || out.contains("Installation failed") || out.contains("abort")
                || out.contains("Error") || out.contains("not found")
        if (!failed && out.lowercase().contains("done")) return Outcome(true, "OK", "Flashed with $mgr. Reboot to apply.")
        return Outcome(false, "MODULE_FAILED", if (out.length > 800) out.substring(out.length - 800) else out)
    }

    fun reboot(): Outcome {
        if (!Shell.rootAvailable(false)) return Outcome(false, "NEEDS_ROOT", "Root is needed to reboot.")
        try {
            Shell.run(Shell.root(), "svc power reboot || reboot", null, null)
            return Outcome(true, "OK", "")
        } catch (t: Throwable) {
            return Outcome(false, "FAILED", t.message.toString())
        }
    }

    private fun safeMode(m: String): String {
        if ("speed-profile" == m || "speed" == m || "everything" == m || "quicken" == m || "verify" == m) return m
        return "speed-profile"
    }

    private fun installShell(c: Context, l: Shell.Launcher?, j: Job, p: Progress?): Outcome {
        val o = j.opts
        var total = 0L
        for (f in j.files) total += f.length()

        val cmd = StringBuilder("pm install-create")
        if (o.replace) cmd.append(" -r")
        if (o.downgrade) cmd.append(" -d")
        if (o.testOnly) cmd.append(" -t")
        if (o.grantAll) cmd.append(" -g")
        if (o.installer.length > 0) cmd.append(" -i ").append(o.installer)
        cmd.append(" --user ").append(if (o.allUsers) "all" else Math.max(0, o.userId).toString())
        if (o.reason > 0) cmd.append(" --install-reason ").append(o.reason)
        if (o.bypassTarget && Build.VERSION.SDK_INT >= 34) cmd.append(" --bypass-low-target-sdk-block")
        /* the verifier reads the whole package again before installing; skipping it is a real saving */
        if (o.skipVerify) cmd.append(" --skip-verification")
        cmd.append(" -S ").append(total)

        p!!.on("prepare", 4, "Preparing")

        /* With root the file can go straight to pm: root reads our own private path, so the package is never
           copied a second time. Only if that is refused do we stage it in /data/local/tmp. */
        var direct: String? = null
        if (l != null && "Root" == l.name() && j.files.size == 1) {
            val path = j.files[0].absolutePath
            if (path.indexOf('\'') < 0) {
                val pathCmd = "pm install" +
                        (if (o.replace) " -r" else "") + (if (o.downgrade) " -d" else "") + (if (o.testOnly) " -t" else "") +
                        (if (o.grantAll) " -g" else "") +
                        (if (o.installer.length > 0) " -i " + o.installer else "") +
                        " --user " + (if (o.allUsers) "all" else Math.max(0, o.userId).toString()) +
                        (if (o.reason > 0) " --install-reason " + o.reason else "") +
                        (if (o.bypassTarget && Build.VERSION.SDK_INT >= 34) " --bypass-low-target-sdk-block" else "") +
                        (if (o.skipVerify) " --skip-verification" else "") +
                        " '" + path + "'"
                p!!.on("write", 55, "Installing")
                val r = Shell.run(l, pathCmd, null, null)
                p!!.on("commit", 94, "Checking the result")
                if (r.ok() && r.out.indexOf("Success") >= 0) return Outcome(true, "OK", "Installed")
                /* not readable from there: fall through to the staging copy */
                Journal.add("direct install failed: " + r.out.trim())
            }
        }

        val cr = Shell.run(l, cmd.toString(), null, null)
        val m = Pattern.compile("\\[(\\d+)\\]").matcher(cr.out)
        if (!cr.ok() || !m.find()) return Outcome(false, failCode(cr.out), cr.out)
        val sid = m.group(1)

        try {
            var done = 0L
            var idx = 0
            for (f in j.files) {
                if (j.cancelled) throw InterruptedException("cancelled")
                val nm = (idx++).toString() + "_" + f.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val base = done
                val tot = total
                val pp = p
                val `in` = FileInputStream(f)
                val wr: Shell.Result
                try {
                    wr = Shell.run(
                        l, "pm install-write -S " + f.length() + " " + sid + " " + nm + " -", `in`,
                        Shell.Progress { d ->
                            pp!!.on(
                                "write",
                                5 + (80L * (base + d) / Math.max(1L, tot)).toInt(),
                                "Installing"
                            )
                        }
                    )
                } finally {
                    `in`.close()
                }
                if (!wr.ok() || wr.out.lowercase().contains("error")) {
                    Shell.run(l, "pm install-abandon $sid", null, null)
                    return Outcome(false, failCode(wr.out), wr.out)
                }
                done += f.length()
            }
            p!!.on("commit", 90, "Installing")
            val cm = Shell.run(l, "pm install-commit $sid", null, null)
            if (cm.out.contains("Success")) return Outcome(true, "OK", "Installed")
            return Outcome(false, failCode(cm.out), cm.out)
        } catch (ie: InterruptedException) {
            Shell.run(l, "pm install-abandon $sid", null, null)
            return Outcome(false, "CANCELLED", "Cancelled")
        } catch (t: Throwable) {
            try {
                Shell.run(l, "pm install-abandon $sid", null, null)
            } catch (ignored: Throwable) {
            }
            throw if (t is Exception) t else Exception(t)
        }
    }

    fun failCode(out: String?): String {
        val m = Pattern.compile("(INSTALL_[A-Z_]+|DELETE_[A-Z_]+)").matcher(if (out == null) "" else out)
        if (m.find()) return m.group(1)
        return "FAILED"
    }

    private fun copyObbs(l: Shell.Launcher?, j: Job, p: Progress?) {
        p!!.on("obb", 94, "Copying OBB data")
        for (i in 0 until j.obbFiles.size) {
            val rel = j.obbRel[i]
            val dir = "/sdcard/" + rel.substring(0, rel.lastIndexOf('/'))
            val name = rel.substring(rel.lastIndexOf('/') + 1).replace(Regex("[^A-Za-z0-9._-]"), "_")
            Shell.run(l, "mkdir -p $dir", null, null)
            val `in` = FileInputStream(j.obbFiles[i])
            try {
                Shell.run(l, "cat > $dir/$name", `in`, null)
            } finally {
                `in`.close()
            }
        }
    }

    // ------------------------------------------------------------------ system PackageInstaller
    val WAIT: ConcurrentHashMap<Int, CountDownLatch> = ConcurrentHashMap()
    val DONE: ConcurrentHashMap<Int, Outcome> = ConcurrentHashMap()

    /** True when this app runs as a system app, the only case where we may install by ourselves. */
    fun isPrivileged(c: Context): Boolean {
        try {
            val f = c.applicationInfo.flags
            val sys = (f and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    || (f and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (sys) return true
            /* a granted INSTALL_PACKAGES is what actually matters: it is what lets a session skip the dialog */
            return c.checkSelfPermission("android.permission.INSTALL_PACKAGES") == android.content.pm.PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            return false
        }
    }

    /**
     * Hands the package to Android's own installer. The chooser excludes this app: with PackageMe set as the
     * default installer it would otherwise be offered its own file and the install would loop for ever.
     */

    /** Copies one file into the cache so the system installer can be handed a content URI for it. */
    private fun copyForView(c: Context, f: File): String {
        val dir = File(c.cacheDir, "apks")
        if (!dir.exists()) dir.mkdirs()
        val dst = File(dir, "handoff-" + f.name)
        val `in` = FileInputStream(f)
        try {
            val out: OutputStream = FileOutputStream(dst)
            try {
                val b = ByteArray(256 * 1024)
                var n = `in`.read(b)
                while (n > 0) {
                    out.write(b, 0, n)
                    n = `in`.read(b)
                }
            } finally {
                out.close()
            }
        } finally {
            `in`.close()
        }
        return dst.name
    }

    private fun installSession(c: Context, j: Job, p: Progress?): Outcome {
        val pi = c.packageManager.packageInstaller
        val sp = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (j.pkg.length > 0) sp.setAppPackageName(j.pkg)
        var total = 0L
        for (f in j.files) total += f.length()
        sp.setSize(total)
        /* USER_ACTION_NOT_REQUIRED is only honoured for privileged callers; asking for it as a normal app
           makes some ROMs drop the session without showing anything. */
        if (Build.VERSION.SDK_INT >= 31) {
            val privileged = (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            sp.setRequireUserAction(
                if (privileged)
                    PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                else
                    PackageInstaller.SessionParams.USER_ACTION_REQUIRED
            )
        }
        p!!.on("prepare", 4, "Preparing")
        val sid = pi.createSession(sp)
        val s = pi.openSession(sid)
        try {
            var done = 0L
            var idx = 0
            for (f in j.files) {
                if (j.cancelled) {
                    s.abandon()
                    return Outcome(false, "CANCELLED", "Cancelled")
                }
                val nm = (idx++).toString() + "_" + f.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val `in` = FileInputStream(f)
                val out: OutputStream = s.openWrite(nm, 0, f.length())
                try {
                    val b = ByteArray(256 * 1024)
                    var n = `in`.read(b)
                    while (n > 0) {
                        out.write(b, 0, n)
                        done += n
                        p!!.on("write", 5 + (80L * done / Math.max(1L, total)).toInt(), "Installing")
                        n = `in`.read(b)
                    }
                    s.fsync(out)
                } finally {
                    `in`.close()
                    out.close()
                }
            }
            val rid = IDS.incrementAndGet()
            val latch = CountDownLatch(1)
            WAIT[rid] = latch
            val it = Intent(ACTION_RESULT).setPackage(c.packageName)
            it.putExtra("rid", rid)
            it.putExtra("kind", "install")
            it.putExtra("pkg", j.pkg)
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pend = PendingIntent.getBroadcast(c, rid, it, fl)
            p!!.on("commit", 90, "Waiting for the system installer")
            s.commit(pend.intentSender)
            val got = latch.await(180, TimeUnit.SECONDS)
            WAIT.remove(rid)
            val r = DONE.remove(rid)
            if (got && r != null) return r

            /* no answer came back — ask the package manager whether it happened anyway */
            p!!.on("commit", 94, "Checking the result")
            val end = System.currentTimeMillis() + 20000
            while (System.currentTimeMillis() < end) {
                try {
                    val now = c.packageManager.getPackageInfo(j.pkg, 0)
                    if (now != null) return Outcome(true, "OK", "Installed")
                } catch (ignored: Throwable) {
                }
                try {
                    Thread.sleep(500)
                } catch (ignored: InterruptedException) {
                }
            }
            return Outcome(false, "TIMEOUT", "The system installer did not answer. Check the notification it showed.")
        } catch (t: Throwable) {
            try {
                s.abandon()
            } catch (ignored: Throwable) {
            }
            throw if (t is Exception) t else Exception(t)
        } finally {
            try {
                s.close()
            } catch (ignored: Throwable) {
            }
        }
    }

    // ------------------------------------------------------------------ uninstall & app actions
    fun uninstall(c: Context, pkg: String, mode: String, keepData: Boolean, userId: Int, allUsers: Boolean): Outcome {
        if (!PKG.matcher(pkg).matches()) return Outcome(false, "BAD_PACKAGE", "Invalid package name")
        val used = arrayOfNulls<String>(1)
        /* "system" is not an uninstaller: it hands the job to Android's dialog, which is what this app exists
           to avoid. Always look for a real authorizer first. */
        val l = pick(if ("system" == mode) "auto" else mode, used)
        if ("none" == used[0] || l == null)
            return Outcome(
                false, "NO_AUTHORIZER",
                "Uninstalling needs Root, Shizuku or wireless debugging. Grant one of them in Settings › Authorizer."
            )
        Journal.add("uninstall $pkg via " + used[0])
        try {
            if (l != null) {
                val cmd = "pm uninstall" + (if (keepData) " -k" else "") + " --user " +
                        (if (allUsers) "all" else Math.max(0, userId).toString()) + " " + pkg
                val r = Shell.run(l, cmd, null, null)
                if (r.out.contains("Success")) return Outcome(true, "OK", "Uninstalled")
                return Outcome(false, failCode(r.out), r.out)
            }
            val pi = c.packageManager.packageInstaller
            val rid = IDS.incrementAndGet()
            val latch = CountDownLatch(1)
            WAIT[rid] = latch
            val it = Intent(ACTION_RESULT).setPackage(c.packageName)
            it.putExtra("rid", rid)
            it.putExtra("kind", "uninstall")
            it.putExtra("pkg", pkg)
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pend = PendingIntent.getBroadcast(c, rid, it, fl)
            pi.uninstall(pkg, pend.intentSender)
            val got = latch.await(5, TimeUnit.MINUTES)
            WAIT.remove(rid)
            val r = DONE.remove(rid)
            if (!got || r == null) return Outcome(false, "TIMEOUT", "No answer from the system.")
            return r
        } catch (t: Throwable) {
            return Outcome(false, "EXCEPTION", t.message.toString())
        }
    }

    /** Shell output cut down to one readable line (pm prints a Java stack trace on failure). */
    fun tidy(out: String?): String {
        if (out == null) return ""
        var t = out.replace("\r", "").trim()
        val i = t.indexOf("Exception occurred while executing")
        if (i >= 0) {
            var rest = t.substring(i)
            val nl = rest.indexOf('\n')
            if (nl > 0) rest = rest.substring(0, nl)
            rest = rest.replace(Regex("^Exception occurred while executing '[^']*':\\s*"), "")
            val colon = rest.lastIndexOf(':')
            if (colon > 0 && colon < rest.length - 1) rest = rest.substring(colon + 1).trim()
            if (rest.length > 0) return rest
        }
        if (t.startsWith("Error:")) t = t.substring(6).trim()
        val nl = t.indexOf('\n')
        if (nl > 0) t = t.substring(0, nl).trim()
        return t
    }

    /** Runs one specific shell command with the best authorizer available. */
    fun appAction(action: String, pkg: String, mode: String, userId: Int, cmd: String): Outcome {
        val used = arrayOfNulls<String>(1)
        val l = pick(if (mode == "system") "auto" else mode, used)
        if (l == null) return Outcome(false, "NO_AUTHORIZER", "This needs Root or Shizuku.")
        try {
            val r = Shell.run(l, cmd, null, null)
            val out = r.out
            val bad = out.contains("Error:") || out.contains("Can't use") || out.contains("Exception")
                    || out.contains("Failed") || out.contains("not found") || out.contains("No activities")
            val ok = r.ok() && !bad
            Journal.add(action + " " + pkg + " -> " + (if (ok) "ok" else out))
            return Outcome(ok, if (ok) "OK" else "FAILED", tidy(out))
        } catch (t: Throwable) {
            return Outcome(false, "EXCEPTION", t.message.toString())
        }
    }

    /** freeze | unfreeze | clear | stop - these need Root or Shizuku. */
    fun appAction(action: String, pkg: String, mode: String, userId: Int): Outcome {
        if (!PKG.matcher(pkg).matches()) return Outcome(false, "BAD_PACKAGE", "Invalid package name")
        val used = arrayOfNulls<String>(1)
        val l = pick(if (mode == "system") "auto" else mode, used)
        if (l == null) return Outcome(false, "NO_AUTHORIZER", "This needs Root or Shizuku.")
        val u = Math.max(0, userId)
        val cmd: String
        if ("freeze" == action) cmd = "pm disable-user --user $u $pkg"
        else if ("unfreeze" == action) cmd = "pm enable --user $u $pkg"
        else if ("clear" == action) cmd = "pm clear --user $u $pkg"
        else if ("stop" == action) cmd = "am force-stop --user $u $pkg"
        /* debloater: remove for this user only, data kept so it can be put back */
        else if ("uninstall-user" == action) cmd = "pm uninstall -k --user $u $pkg"
        else if ("restore" == action) cmd = "pm install-existing --user $u $pkg"
        /* opening an app through the shell works even when the launcher intent cannot be resolved */
        else if ("launch" == action)
            /* "-p" is rejected by modern am, so only the plain monkey form is used here */
            cmd = "monkey -p $pkg -c android.intent.category.LAUNCHER 1"
        else return Outcome(false, "BAD_ACTION", action)
        try {
            val r = Shell.run(l, cmd, null, null)
            val ok = r.ok() && !r.out.lowercase().contains("exception") && !r.out.contains("Failed")
            Journal.add(action + " " + pkg + " -> " + (if (ok) "ok" else r.out))
            return Outcome(ok, if (ok) "OK" else "FAILED", tidy(r.out))
        } catch (t: Throwable) {
            return Outcome(false, "EXCEPTION", t.message.toString())
        }
    }
}
