package com.packageme.installer;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;

/**
 * Finds the ports Android 11+ opens for wireless debugging. adbd advertises "_adb-tls-connect._tcp"
 * (the port to connect to) and "_adb-tls-pairing._tcp" (the port used to pair), so the app can fill
 * them in instead of asking the user to read them off the developer-options screen.
 */
final class AdbFind {

    interface Done {
        void on(int connectPort, int pairingPort, String host);
    }

    /**
     * Fallback for ROMs where mDNS returns nothing: sweep the ports Android uses for wireless debugging on the
     * loopback interface. A successful connection means adbd is listening there.
     */
    static void scan(final Done done) {
        new Thread(new Runnable() { public void run() {
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(160);
            final java.util.concurrent.atomic.AtomicInteger found = new java.util.concurrent.atomic.AtomicInteger(0);
            for (int port = 30000; port <= 50000; port++) {
                final int p = port;
                pool.execute(new Runnable() { public void run() {
                    java.net.Socket sock = new java.net.Socket();
                    try {
                        sock.connect(new java.net.InetSocketAddress("127.0.0.1", p), 80);
                        found.compareAndSet(0, p);
                    } catch (Throwable ignored) { }
                    finally { try { sock.close(); } catch (Throwable ignored) { } }
                }});
            }
            pool.shutdown();
            try { pool.awaitTermination(25, java.util.concurrent.TimeUnit.SECONDS); } catch (Throwable ignored) { }
            done.on(found.get(), 0, "127.0.0.1");
        }}).start();
    }


    private AdbFind() {
    }

    static void discover(Context c, final Done done) {
        if (Build.VERSION.SDK_INT < 30) {
            done.on(0, 0, "");
            return;
        }
        final NsdManager nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) {
            done.on(0, 0, "");
            return;
        }
        final int[] ports = {0, 0};
        final String[] host = {""};
        final boolean[] reported = {false};
        final NsdManager.DiscoveryListener[] ls = new NsdManager.DiscoveryListener[2];

        final Runnable report = new Runnable() {
            public void run() {
                synchronized (reported) {
                    if (reported[0]) return;
                    reported[0] = true;
                }
                try { if (ls[0] != null) nsd.stopServiceDiscovery(ls[0]); } catch (Throwable ignored) { }
                try { if (ls[1] != null) nsd.stopServiceDiscovery(ls[1]); } catch (Throwable ignored) { }
                done.on(ports[0], ports[1], host[0]);
            }
        };

        ls[0] = new NsdManager.DiscoveryListener() {
            public void onStartDiscoveryFailed(String t, int e) { report.run(); }
            public void onStopDiscoveryFailed(String t, int e) { }
            public void onDiscoveryStarted(String t) { }
            public void onDiscoveryStopped(String t) { }
            public void onServiceLost(NsdServiceInfo s) { }
            public void onServiceFound(NsdServiceInfo s) {
                if (s.getPort() > 0) {
                    ports[0] = s.getPort();
                    if (s.getHost() != null) host[0] = s.getHost().getHostAddress();
                }
                if (ports[0] > 0) report.run();
            }
        };
        ls[1] = new NsdManager.DiscoveryListener() {
            public void onStartDiscoveryFailed(String t, int e) { }
            public void onStopDiscoveryFailed(String t, int e) { }
            public void onDiscoveryStarted(String t) { }
            public void onDiscoveryStopped(String t) { }
            public void onServiceLost(NsdServiceInfo s) { }
            public void onServiceFound(NsdServiceInfo s) {
                if (s.getPort() > 0) ports[1] = s.getPort();
            }
        };

        try { nsd.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, ls[0]); } catch (Throwable t) { report.run(); return; }
        try { nsd.discoverServices("_adb-tls-pairing._tcp", NsdManager.PROTOCOL_DNS_SD, ls[1]); } catch (Throwable ignored) { }

        new Thread(new Runnable() {
            public void run() {
                try { Thread.sleep(4000); } catch (InterruptedException ignored) { }
                report.run();
            }
        }).start();
    }
}
