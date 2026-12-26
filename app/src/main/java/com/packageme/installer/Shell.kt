package com.packageme.installer

import android.content.pm.PackageManager
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.Method

/**
 * Runs shell commands with elevated rights. Two launchers exist:
 *   root    - "su -c"
 *   shizuku - Shizuku's newProcess, used through reflection so the app builds and runs
 *             without the Shizuku libraries (they are picked up automatically if present in libs/).
 */
object Shell {

    interface Launcher {
        fun start(cmd: String): Process

        fun name(): String
    }

    fun interface Progress {
        fun bytes(done: Long)
    }

    class Result {
        @JvmField
        var code: Int = 0

        @JvmField
        var out: String = ""

        fun ok(): Boolean = code == 0
    }

    @Volatile
    private var rootCache: Boolean? = null

    /** Runs commands through the app's own adb connection (wireless or USB debugging). */
    fun adb(): Launcher = object : Launcher {
        override fun start(cmd: String): Process {
            throw UnsupportedOperationException("adb runs through Shell.adbRun")
        }

        override fun name(): String = "ADB"
    }

    fun isAdb(l: Launcher?): Boolean = l != null && "ADB" == l.name()

    fun root(): Launcher = object : Launcher {
        override fun start(cmd: String): Process =
            ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()

        override fun name(): String = "Root"
    }

    /** Blocking: asks the su manager once, then remembers the answer for this process. */
    @Synchronized
    fun rootAvailable(force: Boolean): Boolean {
        val cached = rootCache
        if (cached != null && !force) return cached
        var ok = false
        try {
            val r = run(root(), "id", null, null)
            ok = r.out.contains("uid=0")
        } catch (ignored: Throwable) {
        }
        rootCache = ok
        return ok
    }

    fun rootCached(): Boolean? = rootCache

    // ---------------------------------------------------------------- Shizuku (reflection)
    private fun szClass(): Class<*>? {
        return try {
            Class.forName("rikka.shizuku.Shizuku")
        } catch (t: Throwable) {
            null
        }
    }

    fun shizukuLibPresent(): Boolean = szClass() != null

    fun shizukuRunning(): Boolean {
        try {
            val c = szClass() ?: return false
            return c.getMethod("pingBinder").invoke(null) as Boolean
        } catch (t: Throwable) {
            return false
        }
    }

    fun shizukuGranted(): Boolean {
        try {
            val c = szClass() ?: return false
            val r = c.getMethod("checkSelfPermission").invoke(null)
            return (r as Int) == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            return false
        }
    }

    /** Tells the page when the user answers the Shizuku dialog. */
    fun interface SzResult {
        fun on(granted: Boolean)
    }

    private var szCb: SzResult? = null
    private var szListening = false

    fun onShizukuResult(cb: SzResult?) {
        szCb = cb
        if (szListening) return
        try {
            val c = szClass() ?: return
            val iface = Class.forName("rikka.shizuku.Shizuku\$OnRequestPermissionResultListener")
            val proxy = java.lang.reflect.Proxy.newProxyInstance(
                iface.classLoader,
                arrayOf(iface),
                java.lang.reflect.InvocationHandler { o, m, a ->
                    if (m.name == "onRequestPermissionResult") {
                        val grant = if (a != null && a.size > 1 && a[1] is Int) a[1] as Int else -1
                        val cb2 = szCb
                        if (cb2 != null) cb2.on(grant == PackageManager.PERMISSION_GRANTED)
                    }
                    null
                }
            )
            c.getMethod("addRequestPermissionResultListener", iface).invoke(null, proxy)
            szListening = true
        } catch (ignored: Throwable) {
        }
    }

    fun shizukuRequest() {
        try {
            val c = szClass() ?: return
            c.getMethod("requestPermission", Int::class.java).invoke(null, 4211)
        } catch (ignored: Throwable) {
        }
    }

    fun shizuku(): Launcher? {
        try {
            val c = szClass()
            if (c == null || !shizukuRunning() || !shizukuGranted()) return null
            val np = c.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            np.isAccessible = true
            return object : Launcher {
                override fun start(cmd: String): Process =
                    np.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process

                override fun name(): String = "Shizuku"
            }
        } catch (t: Throwable) {
            return null
        }
    }

    // ---------------------------------------------------------------- execution
    /** Runs one command. stdin (optional) is streamed in; output (stdout+stderr) is returned. */
    fun interface Line {
        fun line(text: String)
    }

    /** Runs a command and hands every complete line to the caller as it arrives, so a long script can be watched. */
    fun runStreaming(l: Launcher, cmd: String, sink: Line?): Result {
        val p = l.start("$cmd 2>&1")
        val `in` = p.inputStream
        val all = StringBuilder()
        val reader = Thread(Runnable {
            try {
                val br = java.io.BufferedReader(java.io.InputStreamReader(`in`, "UTF-8"))
                var line = br.readLine()
                while (line != null) {
                    all.append(line).append('\n')
                    try {
                        sink?.line(line)
                    } catch (ignored: Throwable) {
                    }
                    line = br.readLine()
                }
            } catch (ignored: Throwable) {
            }
        })
        reader.start()
        try {
            p.outputStream.close()
        } catch (ignored: Throwable) {
        }
        val r = Result()
        r.code = p.waitFor()
        reader.join(2000)
        r.out = all.toString().trim()
        return r
    }

    fun run(l: Launcher?, cmd: String, stdin: InputStream?, prog: Progress?): Result {
        if (isAdb(l)) {
            /* the adb daemon runs the command and hands back the text */
            val r = Result()
            val out = Adb.get().shell(cmd)
            r.out = if (out == null) "" else out.trim()
            r.code = if (r.out.contains("Failure") || r.out.contains("Error") || r.out.contains("Exception")) 1 else 0
            return r
        }
        val p = l!!.start("$cmd 2>&1")
        val out = ByteArrayOutputStream()
        val pin = p.inputStream
        val reader = Thread(Runnable {
            try {
                val b = ByteArray(64 * 1024)
                var n = pin.read(b)
                while (n > 0) {
                    out.write(b, 0, n)
                    n = pin.read(b)
                }
            } catch (ignored: Throwable) {
            }
        })
        reader.start()
        try {
            val os: OutputStream = p.outputStream
            if (stdin != null) {
                val buf = ByteArray(512 * 1024)
                var n = stdin.read(buf)
                var done = 0L
                while (n > 0) {
                    os.write(buf, 0, n)
                    os.flush()
                    done += n
                    if (prog != null) prog.bytes(done)
                    n = stdin.read(buf)
                }
            }
            os.flush()
            os.close()
        } catch (ignored: Throwable) {
        }
        val r = Result()
        r.code = p.waitFor()
        reader.join(3000)
        r.out = out.toString("UTF-8").trim()
        return r
    }
}
