package com.packageme.installer

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.Signature
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Builds a minimal self-signed X.509 certificate for the adb key. Android's adbd over TLS asks for a
 * client certificate, and the framework has no API to create one, so the DER is written by hand here.
 */
object AdbCert {

    // ---- tiny DER writer
    private fun len(n: Int): ByteArray {
        if (n < 0x80) return byteArrayOf(n.toByte())
        if (n < 0x100) return byteArrayOf(0x81.toByte(), n.toByte())
        if (n < 0x10000) return byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
        return byteArrayOf(0x83.toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())
    }

    private fun tlv(tag: Int, vararg parts: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        for (p in parts) body.write(p, 0, p.size)
        val b = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(tag.toByte())
        val l = len(b.size)
        out.write(l, 0, l.size)
        out.write(b, 0, b.size)
        return out.toByteArray()
    }

    private fun seq(vararg parts: ByteArray): ByteArray = tlv(0x30, *parts)
    private fun set(vararg parts: ByteArray): ByteArray = tlv(0x31, *parts)

    private fun oid(vararg arcs: Int): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            if (v < 128) o.write(v)
            else {
                val tmp = ByteArray(5)
                var n = 0
                while (v > 0) { tmp[n++] = (v and 0x7F).toByte(); v = v shr 7 }
                for (k in n - 1 downTo 0) o.write(if (k == 0) tmp[k].toInt() else (tmp[k].toInt() or 0x80))
            }
        }
        return tlv(0x06, o.toByteArray())
    }

    private fun utf8(s: String): ByteArray {
        return try { tlv(0x0C, s.toByteArray(Charsets.UTF_8)) } catch (e: Exception) { tlv(0x0C, s.toByteArray()) }
    }

    private fun integer(v: BigInteger): ByteArray = tlv(0x02, v.toByteArray())

    private fun time(d: Date): ByteArray {
        val f = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
        f.setTimeZone(TimeZone.getTimeZone("UTC"))
        return try { tlv(0x17, f.format(d).toByteArray(Charsets.UTF_8)) } catch (e: Exception) { tlv(0x17, f.format(d).toByteArray()) }
    }

    /** A self-signed certificate for the pair, valid from 2000 to 2049. */
    @JvmStatic
    fun selfSigned(kp: KeyPair, commonName: String): ByteArray {
        val sha256rsa = seq(oid(1, 2, 840, 113549, 1, 1, 11), tlv(0x05))
        val name = seq(set(seq(oid(2, 5, 4, 3), utf8(commonName))))
        val validity = seq(time(Date(946684800000L)), time(Date(2493072000000L)))
        val spki = kp.getPublic().getEncoded()
        val version = tlv(0xA0, integer(BigInteger.valueOf(2)))
        val tbs = seq(version, integer(BigInteger.ONE), sha256rsa, name, validity, name, spki)
        val s = Signature.getInstance("SHA256withRSA")
        s.initSign(kp.getPrivate())
        s.update(tbs)
        val sig = s.sign()
        val bitString = ByteArray(sig.size + 1)
        bitString[0] = 0
        System.arraycopy(sig, 0, bitString, 1, sig.size)
        return seq(tbs, sha256rsa, tlv(0x03, bitString))
    }
}
