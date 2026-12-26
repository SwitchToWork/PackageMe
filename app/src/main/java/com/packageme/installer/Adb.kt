package com.packageme.installer

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.zip.CRC32
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * A small ADB client: enough of the protocol to open a shell over TCP and run the commands the
 * debloater and the installer need. This is what lets a phone without root work: enable Wireless
 * debugging (or plug it in and run "adb tcpip 5555" once), let the phone show its "Allow debugging?"
 * dialog for this app's key, and the app talks to its own adb daemon.
 */
class Adb {

    private var sock: Socket? = null
    private var `in`: InputStream? = null
    private var out: OutputStream? = null
    private var nextId = 1
    private var host = "127.0.0.1"
    private var port = 5555
    private var key: KeyPair? = null

    fun isConnected(): Boolean {
        val s = sock ?: return false
        return s.isConnected() && !s.isClosed()
    }

    fun where(): String {
        return "$host:$port"
    }

    /** Android's adbd over Wi-Fi only speaks TLS, and it wants a client certificate: ours is self-signed. */
    private fun tlsContext(): SSLContext {
        if (key == null) throw Exception("No key")
        val der = AdbCert.selfSigned(key!!, "PackageMe")
        val cf = CertificateFactory.getInstance("X.509")
        val cert = cf.generateCertificate(ByteArrayInputStream(der)) as X509Certificate
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        val pw = "adb".toCharArray()
        ks.setKeyEntry("adb", key!!.getPrivate(), pw, arrayOf<Certificate>(cert))
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, pw)
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) { }
            override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) { }
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf<X509Certificate>()
        })
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(kmf.getKeyManagers(), trustAll, null)
        return ctx
    }

    // ------------------------------------------------------------------ packets
    private fun readHead(): IntArray {
        val head = ByteArray(24)
        var got = 0
        while (got < 24) {
            val n = `in`!!.read(head, got, 24 - got)
            if (n <= 0) throw Exception("The connection closed")
            got += n
        }
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = b.getInt()
        val a0 = b.getInt()
        val a1 = b.getInt()
        val len = b.getInt()
        b.getInt() // crc
        val magic = b.getInt()
        if (cmd.inv() != magic) throw Exception("Bad packet")
        return intArrayOf(cmd, a0, a1, len)
    }

    private fun readData(len: Int): ByteArray {
        if (len <= 0) return ByteArray(0)
        val d = ByteArray(len)
        var got = 0
        while (got < len) {
            val n = `in`!!.read(d, got, len - got)
            if (n <= 0) throw Exception("The connection closed")
            got += n
        }
        return d
    }

    // ------------------------------------------------------------------ connect
    @Synchronized
    fun connect(host: String, port: Int, timeoutMs: Int): String {
        return connect(host, port, timeoutMs, false)
    }

    @Synchronized
    fun connect(host: String, port: Int, timeoutMs: Int, tls: Boolean): String {
        close()
        this.host = host
        this.port = port
        if (key == null) throw Exception("No key could be generated")
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), timeoutMs)
        raw.setSoTimeout(20000)
        if (tls) {
            val ssl = tlsContext().getSocketFactory().createSocket(raw, host, port, true) as SSLSocket
            ssl.setUseClientMode(true)
            ssl.startHandshake()
            sock = ssl
        } else {
            sock = raw
        }
        sock!!.setSoTimeout(20000)
        `in` = sock!!.getInputStream()
        out = sock!!.getOutputStream()
        out!!.write(packet(A_CNXN, A_VERSION, MAXDATA, "host::\u0000".toByteArray(Charsets.UTF_8)))
        out!!.flush()
        var auths = 0
        while (true) {
            val h = readHead()
            val data = readData(h[3])
            if (h[0] == A_AUTH) {
                val type = if (data.size >= 4) ByteBuffer.wrap(data, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() else 0
                if (type == 1) {
                    if (auths >= 2) {
                        close()
                        throw Exception("The phone refused the key. Allow this computer in the debugging dialog and try again.")
                    }
                    auths++
                    val s = Signature.getInstance("SHA1withRSA")
                    s.initSign(key!!.getPrivate())
                    s.update(data, 4, data.size - 4)
                    val sig = s.sign()
                    val payload = ByteArray(4 + sig.size)
                    ByteBuffer.wrap(payload, 0, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(2)
                    System.arraycopy(sig, 0, payload, 4, sig.size)
                    out!!.write(packet(A_AUTH, 0, 0, payload))
                    out!!.flush()
                }
            } else if (h[0] == A_CNXN) {
                Journal.add("adb connected to " + where())
                return "Connected to " + where()
            }
        }
    }

    @Synchronized
    fun close() {
        try { if (sock != null) sock!!.close() } catch (ignored: Throwable) { }
        sock = null
    }

    // ------------------------------------------------------------------ shell
    /** Runs a shell command and returns its combined output. */
    @Synchronized
    fun shell(cmd: String): String {
        if (!isConnected()) throw Exception("Not connected to adb")
        val id = nextId++
        out!!.write(packet(A_OPEN, id, 0, (cmd + "\u0000").toByteArray(Charsets.UTF_8)))
        out!!.flush()
        val buf = ByteArrayOutputStream()
        var open = false
        val deadline = System.currentTimeMillis() + 120000
        while (System.currentTimeMillis() < deadline) {
            val h = readHead()
            val data = readData(h[3])
            val cmdId = h[0]
            val remote = h[1]
            if (cmdId == A_OKAY) {
                open = true
            } else if (cmdId == A_WRTE) {
                if (data.size > 0) buf.write(data, 0, data.size)
                out!!.write(packet(A_OKAY, id, remote, null))
                out!!.flush()
            } else if (cmdId == A_CLSE) {
                break
            }
        }
        if (!open) throw Exception("The shell did not open")
        return buf.toString("UTF-8")
    }

    companion object {
        private const val A_CNXN = 0x4e584e43
        private const val A_AUTH = 0x48545541
        private const val A_OPEN = 0x4e45504f
        private const val A_OKAY = 0x59414b4f
        private const val A_WRTE = 0x45545257
        private const val A_CLSE = 0x45534c43
        private const val A_VERSION = 0x01000000
        private const val MAXDATA = 256 * 1024

        @JvmField
        var INSTANCE: Adb? = null
        private var APP: Context? = null

        @JvmStatic
        fun init(c: Context) {
            APP = c.getApplicationContext()
            get()
        }

        @JvmStatic
        @Synchronized
        fun get(): Adb {
            if (INSTANCE == null) INSTANCE = Adb()
            val inst = INSTANCE!!
            if (inst.key == null && APP != null) inst.key = loadKey(APP!!)
            return inst
        }

        // ------------------------------------------------------------------ keys
        private fun loadKey(c: Context): KeyPair? {
            val sp: SharedPreferences = c.getSharedPreferences("adb", Context.MODE_PRIVATE)
            try {
                val priv = sp.getString("priv", "") ?: ""
                val pub = sp.getString("pub", "") ?: ""
                if (priv.length > 0 && pub.length > 0) {
                    val f = KeyFactory.getInstance("RSA")
                    return KeyPair(
                            f.generatePublic(X509EncodedKeySpec(Base64.decode(pub, Base64.NO_WRAP))),
                            f.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(priv, Base64.NO_WRAP))))
                }
            } catch (ignored: Throwable) { }
            try {
                val g = KeyPairGenerator.getInstance("RSA")
                g.initialize(2048)
                val kp = g.generateKeyPair()
                sp.edit()
                        .putString("priv", Base64.encodeToString(kp.getPrivate().getEncoded(), Base64.NO_WRAP))
                        .putString("pub", Base64.encodeToString(kp.getPublic().getEncoded(), Base64.NO_WRAP))
                        .apply()
                return kp
            } catch (t: Throwable) {
                return null
            }
        }

        // ------------------------------------------------------------------ packets
        private fun packet(cmd: Int, a0: Int, a1: Int, data: ByteArray?): ByteArray {
            val head = ByteArray(24)
            val crc = CRC32()
            if (data != null) crc.update(data, 0, data.size)
            val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(cmd).putInt(a0).putInt(a1)
            b.putInt(if (data == null) 0 else data.size)
            b.putInt(crc.getValue().toInt())
            b.putInt(cmd.inv())
            if (data == null || data.size == 0) return head
            val all = ByteArray(24 + data.size)
            System.arraycopy(head, 0, all, 0, 24)
            System.arraycopy(data, 0, all, 24, data.size)
            return all
        }
    }
}
