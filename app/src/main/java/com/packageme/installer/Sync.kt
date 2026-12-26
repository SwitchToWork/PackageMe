package com.packageme.installer

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger

import javax.net.ssl.SSLSocketFactory

/**
 * A small MQTT 3.1.1 client, used to keep the Hall of Fame in step between devices.
 *
 * The messages go through a public broker (no account, no key, no server of our own): the owner publishes a
 * retained message, and every device that subscribes afterwards receives it straight away.
 */
class Sync {

    interface Sink {
        fun onMessage(payload: String)
        fun onState(connected: Boolean, why: String)
    }

    private var sock: Socket? = null
    private var `in`: InputStream? = null
    private var out: OutputStream? = null
    private var reader: Thread? = null
    private var pinger: Thread? = null
    @Volatile
    private var running = false
    private var sink: Sink? = null
    private var host = ""
    private var port = 8883
    private var tls = true
    private var topic = ""
    private val pid = AtomicInteger(1)

    /** parse the URL form wss://host:port/path — TLS unless the scheme is plain */
    fun setUrl(url: String) {
        try {
            val u = URI.create(url)
            host = if (u.getHost() == null) "" else u.getHost()
            port = if (u.getPort() > 0) u.getPort() else (if (url.startsWith("wss")) 8883 else 1883)
            tls = url.startsWith("wss") || url.startsWith("ssl") || url.startsWith("mqtts")
        } catch (e: Throwable) {
            host = ""; port = 0
        }
    }

    fun connected(): Boolean { return running && sock != null && sock!!.isConnected() }

    @Synchronized
    fun start(url: String, topicName: String, s: Sink?) {
        stop()
        sink = s
        topic = topicName
        setUrl(url)
        if (host.isEmpty()) { if (sink != null) sink!!.onState(false, "bad broker url"); return }
        val p = port
        val secure = tls
        running = true
        reader = Thread(Runnable {
            loop(url, p, secure)
        })
        reader!!.setDaemon(true)
        reader!!.start()
    }

    private fun loop(url: String, p: Int, secure: Boolean) {
        try {
            val s: Socket
            if (secure) {
                /* createSocket(host, port) puts the hostname in the handshake (SNI); without it the broker's
                   load balancer answers with the wrong certificate and the connection is dropped. */
                /* this overload connects and carries the hostname into the handshake (SNI) */
                val ssl = SSLSocketFactory.getDefault().createSocket(host, p) as javax.net.ssl.SSLSocket
                try { ssl.startHandshake() } catch (ignored: Throwable) { }
                s = ssl
            } else {
                s = Socket()
                s.connect(InetSocketAddress(host, p), 15000)
            }
            s.setSoTimeout(0)
            sock = s
            `in` = s.getInputStream()
            out = s.getOutputStream()

            val cid = "m3e" + java.lang.Long.toHexString(System.currentTimeMillis()).substring(6) + (Math.random() * 9999).toInt()
            val connect = packet(1, 0, cat(str("MQTT"), byteArrayOf(4, 2), byteArrayOf(0, 30), str(cid)))
            out!!.write(connect)
            out!!.flush()

            val head = ByteArray(4)
            readFully(`in`!!, head)
            if ((head[0].toInt() shr 4) != 2) throw Exception("no CONNACK")
            if (head[3].toInt() != 0) throw Exception("broker refused (" + head[3] + ")")

            val id = pid.getAndIncrement()
            val sub = packet(8, 2, cat(byteArrayOf((id shr 8).toByte(), (id and 255).toByte()), str(topic), byteArrayOf(0)))
            out!!.write(sub)
            out!!.flush()

            if (sink != null) sink!!.onState(true, "connected")

            pinger = Thread(Runnable {
                while (running) {
                    try { Thread.sleep(25000L); out!!.write(packet(12, 0, ByteArray(0))); out!!.flush() }
                    catch (e: Throwable) { return@Runnable }
                }
            })
            pinger!!.setDaemon(true)
            pinger!!.start()

            while (running) {
                val b = `in`!!.read()
                if (b < 0) throw Exception("closed")
                val type = b shr 4
                val len = readRemaining(`in`!!)
                val body = ByteArray(len)
                readFully(`in`!!, body)
                if (type == 3 && body.size > 2) {
                    val tl = ((body[0].toInt() and 255) shl 8) or (body[1].toInt() and 255)
                    if (2 + tl <= body.size) {
                        val payload = String(body, 2 + tl, body.size - 2 - tl, Charsets.UTF_8)
                        if (sink != null) sink!!.onMessage(payload)
                    }
                }
            }
        } catch (e: Throwable) {
            if (sink != null) sink!!.onState(false, if (e.message == null) "failed" else e.message!!)
        } finally {
            running = false
            try { if (sock != null) sock!!.close() } catch (ignored: Throwable) { }
            sock = null
        }
    }

    fun publish(payload: String, retain: Boolean): Boolean {
        try {
            if (!connected() || out == null) return false
            val body = cat(str(topic), payload.toByteArray(Charsets.UTF_8))
            out!!.write(packet(3, if (retain) 1 else 0, body))
            out!!.flush()
            return true
        } catch (e: Throwable) { return false }
    }

    @Synchronized
    fun stop() {
        running = false
        try { if (sock != null) sock!!.close() } catch (ignored: Throwable) { }
        sock = null; `in` = null; out = null
        reader = null; pinger = null
    }

    companion object {
        /* ---- packet helpers ---- */
        @JvmStatic
        fun str(s: String): ByteArray {
            val b = s.toByteArray(Charsets.UTF_8)
            val o = ByteArray(b.size + 2)
            o[0] = (b.size shr 8).toByte()
            o[1] = (b.size and 255).toByte()
            System.arraycopy(b, 0, o, 2, b.size)
            return o
        }

        @JvmStatic
        fun packet(type: Int, flags: Int, body: ByteArray): ByteArray {
            var n = body.size
            val rl = ByteArrayOutputStream()
            do {
                var b = n % 128
                n /= 128
                if (n > 0) b = b or 0x80
                rl.write(b)
            } while (n > 0)
            val r = rl.toByteArray()
            val o = ByteArray(1 + r.size + body.size)
            o[0] = ((type shl 4) or flags).toByte()
            System.arraycopy(r, 0, o, 1, r.size)
            System.arraycopy(body, 0, o, 1 + r.size, body.size)
            return o
        }

        @JvmStatic
        fun cat(vararg parts: ByteArray): ByteArray {
            var n = 0
            for (p in parts) n += p.size
            val o = ByteArray(n)
            var i = 0
            for (p in parts) { System.arraycopy(p, 0, o, i, p.size); i += p.size }
            return o
        }

        @JvmStatic
        fun readRemaining(inp: InputStream): Int {
            var mul = 1
            var len = 0
            var b = 0
            do {
                b = inp.read()
                if (b < 0) throw Exception("closed")
                len += (b and 127) * mul
                mul *= 128
            } while ((b and 128) != 0)
            return len
        }

        @JvmStatic
        fun readFully(inp: InputStream, buf: ByteArray) {
            var got = 0
            while (got < buf.size) {
                val n = inp.read(buf, got, buf.size - got)
                if (n < 0) throw Exception("closed")
                got += n
            }
        }
    }
}
