package com.packageme.installer

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build

/**
 * Finds the ports Android 11+ opens for wireless debugging. adbd advertises "_adb-tls-connect._tcp"
 * (the port to connect to) and "_adb-tls-pairing._tcp" (the port used to pair), so the app can fill
 * them in instead of asking the user to read them off the developer-options screen.
 */
object AdbFind {

    fun interface Done {
        fun on(connectPort: Int, pairingPort: Int, host: String)
    }

    /**
     * Fallback for ROMs where mDNS returns nothing: sweep the ports Android uses for wireless debugging on the
     * loopback interface. A successful connection means adbd is listening there.
     */
    @JvmStatic
    fun scan(done: Done) {
        Thread(Runnable {
            val pool = java.util.concurrent.Executors.newFixedThreadPool(160)
            val found = java.util.concurrent.atomic.AtomicInteger(0)
            for (port in 30000..50000) {
                val p = port
                pool.execute(Runnable {
                    val sock = java.net.Socket()
                    try {
                        sock.connect(java.net.InetSocketAddress("127.0.0.1", p), 80)
                        found.compareAndSet(0, p)
                    } catch (ignored: Throwable) { }
                    finally { try { sock.close() } catch (ignored: Throwable) { } }
                })
            }
            pool.shutdown()
            try { pool.awaitTermination(25, java.util.concurrent.TimeUnit.SECONDS) } catch (ignored: Throwable) { }
            done.on(found.get(), 0, "127.0.0.1")
        }).start()
    }

    @JvmStatic
    fun discover(c: Context, done: Done) {
        if (Build.VERSION.SDK_INT < 30) {
            done.on(0, 0, "")
            return
        }
        val nsd = c.getSystemService(Context.NSD_SERVICE) as NsdManager?
        if (nsd == null) {
            done.on(0, 0, "")
            return
        }
        val ports = intArrayOf(0, 0)
        val host = arrayOf("")
        val reported = booleanArrayOf(false)
        val ls = arrayOfNulls<NsdManager.DiscoveryListener>(2)

        val report = Runnable {
            var go = true
            synchronized(reported) {
                if (reported[0]) go = false else reported[0] = true
            }
            if (go) {
                try { ls[0]?.let { nsd.stopServiceDiscovery(it) } } catch (ignored: Throwable) { }
                try { ls[1]?.let { nsd.stopServiceDiscovery(it) } } catch (ignored: Throwable) { }
                done.on(ports[0], ports[1], host[0])
            }
        }

        ls[0] = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String, e: Int) { report.run() }
            override fun onStopDiscoveryFailed(t: String, e: Int) { }
            override fun onDiscoveryStarted(t: String) { }
            override fun onDiscoveryStopped(t: String) { }
            override fun onServiceLost(s: NsdServiceInfo) { }
            override fun onServiceFound(s: NsdServiceInfo) {
                if (s.getPort() > 0) {
                    ports[0] = s.getPort()
                    if (s.getHost() != null) host[0] = s.getHost().getHostAddress() ?: ""
                }
                if (ports[0] > 0) report.run()
            }
        }
        ls[1] = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String, e: Int) { }
            override fun onStopDiscoveryFailed(t: String, e: Int) { }
            override fun onDiscoveryStarted(t: String) { }
            override fun onDiscoveryStopped(t: String) { }
            override fun onServiceLost(s: NsdServiceInfo) { }
            override fun onServiceFound(s: NsdServiceInfo) {
                if (s.getPort() > 0) ports[1] = s.getPort()
            }
        }

        try { nsd.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, ls[0]) } catch (t: Throwable) { report.run(); return }
        try { nsd.discoverServices("_adb-tls-pairing._tcp", NsdManager.PROTOCOL_DNS_SD, ls[1]) } catch (ignored: Throwable) { }

        Thread(Runnable {
            try { Thread.sleep(4000L) } catch (ignored: InterruptedException) { }
            report.run()
        }).start()
    }
}
