package com.packageme.installer;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.Signature;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Builds a minimal self-signed X.509 certificate for the adb key. Android's adbd over TLS asks for a
 * client certificate, and the framework has no API to create one, so the DER is written by hand here.
 */
final class AdbCert {

    private AdbCert() {
    }

    // ---- tiny DER writer
    private static byte[] len(int n) {
        if (n < 0x80) return new byte[]{(byte) n};
        if (n < 0x100) return new byte[]{(byte) 0x81, (byte) n};
        if (n < 0x10000) return new byte[]{(byte) 0x82, (byte) (n >> 8), (byte) n};
        return new byte[]{(byte) 0x83, (byte) (n >> 16), (byte) (n >> 8), (byte) n};
    }

    private static byte[] tlv(int tag, byte[]... parts) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (byte[] p : parts) body.write(p, 0, p.length);
        byte[] b = body.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write((byte) tag);
        byte[] l = len(b.length);
        out.write(l, 0, l.length);
        out.write(b, 0, b.length);
        return out.toByteArray();
    }

    private static byte[] seq(byte[]... parts) { return tlv(0x30, parts); }
    private static byte[] set(byte[]... parts) { return tlv(0x31, parts); }

    private static byte[] oid(int... arcs) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(arcs[0] * 40 + arcs[1]);
        for (int i = 2; i < arcs.length; i++) {
            int v = arcs[i];
            if (v < 128) o.write(v);
            else {
                byte[] tmp = new byte[5];
                int n = 0;
                while (v > 0) { tmp[n++] = (byte) (v & 0x7F); v >>= 7; }
                for (int k = n - 1; k >= 0; k--) o.write(k == 0 ? tmp[k] : (tmp[k] | 0x80));
            }
        }
        return tlv(0x06, o.toByteArray());
    }

    private static byte[] utf8(String s) {
        try { return tlv(0x0C, s.getBytes("UTF-8")); } catch (Exception e) { return tlv(0x0C, s.getBytes()); }
    }

    private static byte[] integer(BigInteger v) { return tlv(0x02, v.toByteArray()); }

    private static byte[] time(Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try { return tlv(0x17, f.format(d).getBytes("UTF-8")); } catch (Exception e) { return tlv(0x17, f.format(d).getBytes()); }
    }

    /** A self-signed certificate for the pair, valid from 2000 to 2049. */
    static byte[] selfSigned(KeyPair kp, String commonName) throws Exception {
        byte[] sha256rsa = seq(oid(1, 2, 840, 113549, 1, 1, 11), tlv(0x05));
        byte[] name = seq(set(seq(oid(2, 5, 4, 3), utf8(commonName))));
        byte[] validity = seq(time(new Date(946684800000L)), time(new Date(2493072000000L)));
        byte[] spki = kp.getPublic().getEncoded();
        byte[] version = tlv(0xA0, integer(BigInteger.valueOf(2)));
        byte[] tbs = seq(version, integer(BigInteger.ONE), sha256rsa, name, validity, name, spki);
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(kp.getPrivate());
        s.update(tbs);
        byte[] sig = s.sign();
        byte[] bitString = new byte[sig.length + 1];
        bitString[0] = 0;
        System.arraycopy(sig, 0, bitString, 1, sig.length);
        return seq(tbs, sha256rsa, tlv(0x03, bitString));
    }
}
