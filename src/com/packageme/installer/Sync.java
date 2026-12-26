package com.packageme.installer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLSocketFactory;

/**
 * A small MQTT 3.1.1 client, used to keep the Hall of Fame in step between devices.
 *
 * The messages go through a public broker (no account, no key, no server of our own): the owner publishes a
 * retained message, and every device that subscribes afterwards receives it straight away.
 */
class Sync {
    interface Sink {
        void onMessage(String payload);
        void onState(boolean connected, String why);
    }

    private Socket sock;
    private InputStream in;
    private OutputStream out;
    private Thread reader;
    private Thread pinger;
    private volatile boolean running = false;
    private Sink sink;
    private String host = "";
    private int port = 8883;
    private boolean tls = true;
    private String topic = "";
    private final AtomicInteger pid = new AtomicInteger(1);

    /* ---- packet helpers ---- */
    static byte[] str(String s) throws Exception {
        byte[] b = s.getBytes("UTF-8");
        byte[] o = new byte[b.length + 2];
        o[0] = (byte) (b.length >> 8);
        o[1] = (byte) (b.length & 255);
        System.arraycopy(b, 0, o, 2, b.length);
        return o;
    }

    static byte[] packet(int type, int flags, byte[] body) {
        int n = body.length;
        ByteArrayOutputStream rl = new ByteArrayOutputStream();
        do {
            int b = n % 128;
            n /= 128;
            if (n > 0) b |= 0x80;
            rl.write(b);
        } while (n > 0);
        byte[] r = rl.toByteArray();
        byte[] o = new byte[1 + r.length + body.length];
        o[0] = (byte) ((type << 4) | flags);
        System.arraycopy(r, 0, o, 1, r.length);
        System.arraycopy(body, 0, o, 1 + r.length, body.length);
        return o;
    }

    static byte[] cat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] o = new byte[n];
        int i = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, o, i, p.length); i += p.length; }
        return o;
    }

    static int readRemaining(InputStream in) throws Exception {
        int mul = 1, len = 0, b;
        do { b = in.read(); if (b < 0) throw new Exception("closed"); len += (b & 127) * mul; mul *= 128; } while ((b & 128) != 0);
        return len;
    }

    static void readFully(InputStream in, byte[] buf) throws Exception {
        int got = 0;
        while (got < buf.length) {
            int n = in.read(buf, got, buf.length - got);
            if (n < 0) throw new Exception("closed");
            got += n;
        }
    }

    /** parse the URL form wss://host:port/path — TLS unless the scheme is plain */
    void setUrl(String url) {
        try {
            URI u = URI.create(url);
            host = u.getHost() == null ? "" : u.getHost();
            port = u.getPort() > 0 ? u.getPort() : (url.startsWith("wss") ? 8883 : 1883);
            tls = url.startsWith("wss") || url.startsWith("ssl") || url.startsWith("mqtts");
        } catch (Throwable e) {
            host = ""; port = 0;
        }
    }

    boolean connected() { return running && sock != null && sock.isConnected(); }

    synchronized void start(final String url, final String topicName, Sink s) {
        stop();
        sink = s;
        topic = topicName;
        setUrl(url);
        if (host.isEmpty()) { if (sink != null) sink.onState(false, "bad broker url"); return; }
        final int p = port;
        final boolean secure = tls;
        running = true;
        reader = new Thread(new Runnable() {
            @Override public void run() { loop(url, p, secure); }
        });
        reader.setDaemon(true);
        reader.start();
    }

    private void loop(String url, int p, boolean secure) {
        try {
            Socket s;
            if (secure) {
                /* createSocket(host, port) puts the hostname in the handshake (SNI); without it the broker's
                   load balancer answers with the wrong certificate and the connection is dropped. */
                /* this overload connects and carries the hostname into the handshake (SNI) */
                javax.net.ssl.SSLSocket ssl = (javax.net.ssl.SSLSocket)
                        SSLSocketFactory.getDefault().createSocket(host, p);
                try { ssl.startHandshake(); } catch (Throwable ignored) { }
                s = ssl;
            } else {
                s = new Socket();
                s.connect(new InetSocketAddress(host, p), 15000);
            }
            s.setSoTimeout(0);
            sock = s;
            in = s.getInputStream();
            out = s.getOutputStream();

            String cid = "m3e" + Long.toHexString(System.currentTimeMillis()).substring(6) + (int) (Math.random() * 9999);
            byte[] connect = packet(1, 0, cat(str("MQTT"), new byte[]{4, 2}, new byte[]{0, 30}, str(cid)));
            out.write(connect);
            out.flush();

            byte[] head = new byte[4];
            readFully(in, head);
            if ((head[0] >> 4) != 2) throw new Exception("no CONNACK");
            if (head[3] != 0) throw new Exception("broker refused (" + head[3] + ")");

            int id = pid.getAndIncrement();
            byte[] sub = packet(8, 2, cat(new byte[]{(byte) (id >> 8), (byte) (id & 255)}, str(topic), new byte[]{0}));
            out.write(sub);
            out.flush();

            if (sink != null) sink.onState(true, "connected");

            pinger = new Thread(new Runnable() {
                @Override public void run() {
                    while (running) {
                        try { Thread.sleep(25000); out.write(packet(12, 0, new byte[0])); out.flush(); }
                        catch (Throwable e) { return; }
                    }
                }
            });
            pinger.setDaemon(true);
            pinger.start();

            while (running) {
                int b = in.read();
                if (b < 0) throw new Exception("closed");
                int type = b >> 4;
                int len = readRemaining(in);
                byte[] body = new byte[len];
                readFully(in, body);
                if (type == 3 && body.length > 2) {
                    int tl = ((body[0] & 255) << 8) | (body[1] & 255);
                    if (2 + tl <= body.length) {
                        String payload = new String(body, 2 + tl, body.length - 2 - tl, "UTF-8");
                        if (sink != null) sink.onMessage(payload);
                    }
                }
            }
        } catch (Throwable e) {
            if (sink != null) sink.onState(false, e.getMessage() == null ? "failed" : e.getMessage());
        } finally {
            running = false;
            try { if (sock != null) sock.close(); } catch (Throwable ignored) {}
            sock = null;
        }
    }

    boolean publish(String payload, boolean retain) {
        try {
            if (!connected() || out == null) return false;
            byte[] body = cat(str(topic), payload.getBytes("UTF-8"));
            out.write(packet(3, retain ? 1 : 0, body));
            out.flush();
            return true;
        } catch (Throwable e) { return false; }
    }

    synchronized void stop() {
        running = false;
        try { if (sock != null) sock.close(); } catch (Throwable ignored) {}
        sock = null; in = null; out = null;
        reader = null; pinger = null;
    }
}
