package com.packageme.installer;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.zip.CRC32;
import java.io.ByteArrayInputStream;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * A small ADB client: enough of the protocol to open a shell over TCP and run the commands the
 * debloater and the installer need. This is what lets a phone without root work: enable Wireless
 * debugging (or plug it in and run "adb tcpip 5555" once), let the phone show its "Allow debugging?"
 * dialog for this app's key, and the app talks to its own adb daemon.
 */
final class Adb {

    private static final int A_CNXN = 0x4e584e43, A_AUTH = 0x48545541, A_OPEN = 0x4e45504f,
            A_OKAY = 0x59414b4f, A_WRTE = 0x45545257, A_CLSE = 0x45534c43;
    private static final int A_VERSION = 0x01000000;
    private static final int MAXDATA = 256 * 1024;

    private Socket sock;
    private InputStream in;
    private OutputStream out;
    private int nextId = 1;
    private String host = "127.0.0.1";
    private int port = 5555;
    private KeyPair key;

    static Adb INSTANCE;
    private static Context APP;

    static void init(Context c) {
        APP = c.getApplicationContext();
        get();
    }

    static synchronized Adb get() {
        if (INSTANCE == null) INSTANCE = new Adb();
        if (INSTANCE.key == null && APP != null) INSTANCE.key = loadKey(APP);
        return INSTANCE;
    }

    boolean isConnected() {
        return sock != null && sock.isConnected() && !sock.isClosed();
    }

    String where() {
        return host + ":" + port;
    }

    // ------------------------------------------------------------------ keys
    private static KeyPair loadKey(Context c) {
        SharedPreferences sp = c.getSharedPreferences("adb", Context.MODE_PRIVATE);
        try {
            String priv = sp.getString("priv", ""), pub = sp.getString("pub", "");
            if (priv.length() > 0 && pub.length() > 0) {
                KeyFactory f = KeyFactory.getInstance("RSA");
                return new KeyPair(
                        f.generatePublic(new X509EncodedKeySpec(Base64.decode(pub, Base64.NO_WRAP))),
                        f.generatePrivate(new PKCS8EncodedKeySpec(Base64.decode(priv, Base64.NO_WRAP))));
            }
        } catch (Throwable ignored) { }
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair kp = g.generateKeyPair();
            sp.edit()
                    .putString("priv", Base64.encodeToString(kp.getPrivate().getEncoded(), Base64.NO_WRAP))
                    .putString("pub", Base64.encodeToString(kp.getPublic().getEncoded(), Base64.NO_WRAP))
                    .apply();
            return kp;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Android's adbd over Wi-Fi only speaks TLS, and it wants a client certificate: ours is self-signed. */
    private SSLContext tlsContext() throws Exception {
        if (key == null) throw new Exception("No key");
        byte[] der = AdbCert.selfSigned(key, "PackageMe");
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        X509Certificate cert = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(der));
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        char[] pw = "adb".toCharArray();
        ks.setKeyEntry("adb", key.getPrivate(), pw, new Certificate[]{cert});
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, pw);
        TrustManager[] trustAll = new TrustManager[]{new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] c, String a) { }
            public void checkServerTrusted(X509Certificate[] c, String a) { }
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }};
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), trustAll, null);
        return ctx;
    }

    // ------------------------------------------------------------------ packets
    private static byte[] packet(int cmd, int a0, int a1, byte[] data) {
        byte[] head = new byte[24];
        CRC32 crc = new CRC32();
        if (data != null) crc.update(data, 0, data.length);
        ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(a0).putInt(a1);
        b.putInt(data == null ? 0 : data.length);
        b.putInt((int) crc.getValue());
        b.putInt(cmd ^ 0xFFFFFFFF);
        if (data == null || data.length == 0) return head;
        byte[] all = new byte[24 + data.length];
        System.arraycopy(head, 0, all, 0, 24);
        System.arraycopy(data, 0, all, 24, data.length);
        return all;
    }

    private int[] readHead() throws Exception {
        byte[] head = new byte[24];
        int got = 0;
        while (got < 24) {
            int n = in.read(head, got, 24 - got);
            if (n <= 0) throw new Exception("The connection closed");
            got += n;
        }
        ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = b.getInt(), a0 = b.getInt(), a1 = b.getInt();
        int len = b.getInt();
        b.getInt(); // crc
        int magic = b.getInt();
        if ((cmd ^ 0xFFFFFFFF) != magic) throw new Exception("Bad packet");
        return new int[]{cmd, a0, a1, len};
    }

    private byte[] readData(int len) throws Exception {
        if (len <= 0) return new byte[0];
        byte[] d = new byte[len];
        int got = 0;
        while (got < len) {
            int n = in.read(d, got, len - got);
            if (n <= 0) throw new Exception("The connection closed");
            got += n;
        }
        return d;
    }

    // ------------------------------------------------------------------ connect
    synchronized String connect(String host, int port, int timeoutMs) throws Exception {
        return connect(host, port, timeoutMs, false);
    }

    synchronized String connect(String host, int port, int timeoutMs, boolean tls) throws Exception {
        close();
        this.host = host;
        this.port = port;
        if (key == null) throw new Exception("No key could be generated");
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(host, port), timeoutMs);
        raw.setSoTimeout(20000);
        if (tls) {
            SSLSocket ssl = (SSLSocket) tlsContext().getSocketFactory().createSocket(raw, host, port, true);
            ssl.setUseClientMode(true);
            ssl.startHandshake();
            sock = ssl;
        } else {
            sock = raw;
        }
        sock.setSoTimeout(20000);
        in = sock.getInputStream();
        out = sock.getOutputStream();
        out.write(packet(A_CNXN, A_VERSION, MAXDATA, "host::\0".getBytes("UTF-8")));
        out.flush();
        int auths = 0;
        while (true) {
            int[] h = readHead();
            byte[] data = readData(h[3]);
            if (h[0] == A_AUTH) {
                int type = data.length >= 4 ? ByteBuffer.wrap(data, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() : 0;
                if (type == 1) {
                    if (auths >= 2) {
                        close();
                        throw new Exception("The phone refused the key. Allow this computer in the debugging dialog and try again.");
                    }
                    auths++;
                    Signature s = Signature.getInstance("SHA1withRSA");
                    s.initSign(key.getPrivate());
                    s.update(data, 4, data.length - 4);
                    byte[] sig = s.sign();
                    byte[] payload = new byte[4 + sig.length];
                    ByteBuffer.wrap(payload, 0, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(2);
                    System.arraycopy(sig, 0, payload, 4, sig.length);
                    out.write(packet(A_AUTH, 0, 0, payload));
                    out.flush();
                }
            } else if (h[0] == A_CNXN) {
                Journal.add("adb connected to " + where());
                return "Connected to " + where();
            }
        }
    }

    synchronized void close() {
        try { if (sock != null) sock.close(); } catch (Throwable ignored) { }
        sock = null;
    }

    // ------------------------------------------------------------------ shell
    /** Runs a shell command and returns its combined output. */
    synchronized String shell(String cmd) throws Exception {
        if (!isConnected()) throw new Exception("Not connected to adb");
        int id = nextId++;
        out.write(packet(A_OPEN, id, 0, (cmd + "\0").getBytes("UTF-8")));
        out.flush();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        boolean open = false;
        long deadline = System.currentTimeMillis() + 120000;
        while (System.currentTimeMillis() < deadline) {
            int[] h = readHead();
            byte[] data = readData(h[3]);
            int cmdId = h[0], remote = h[1];
            if (cmdId == A_OKAY) {
                open = true;
            } else if (cmdId == A_WRTE) {
                if (data.length > 0) buf.write(data, 0, data.length);
                out.write(packet(A_OKAY, id, remote, null));
                out.flush();
            } else if (cmdId == A_CLSE) {
                break;
            }
        }
        if (!open) throw new Exception("The shell did not open");
        return buf.toString("UTF-8");
    }
}
