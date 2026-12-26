package com.packageme.installer;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.File;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

/**
 * The Android side of cloning, ported from InstallerX: keeps the key clones are signed with, finds a
 * free package name, and rewrites every apk of a package (base and splits) to that name.
 */
final class Cloner {

    private static final String KEYSTORE = "clone.p12";
    private static final String STORE_PASS = "installerx";
    private static final String ALIAS = "clone";

    private static PrivateKey key;
    private static X509Certificate cert;

    private Cloner() {
    }

    private static synchronized void load(Context ctx) throws Exception {
        if (key != null && cert != null) return;
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = ctx.getAssets().open(KEYSTORE)) {
            ks.load(in, STORE_PASS.toCharArray());
        }
        PrivateKey k = (PrivateKey) ks.getKey(ALIAS, STORE_PASS.toCharArray());
        X509Certificate c = (X509Certificate) ks.getCertificate(ALIAS);
        if (k == null || c == null) throw new Exception("The clone key is missing from the app");
        key = k;
        cert = c;
    }

    /** The first clone name that is not installed yet. */
    static String freeName(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        for (int i = 0; i < 200; i++) {
            String candidate = Clone.cloneName(pkg, i);
            try {
                pm.getPackageInfo(candidate, 0);
            } catch (PackageManager.NameNotFoundException free) {
                return candidate;
            }
        }
        return Clone.cloneName(pkg, (int) (System.currentTimeMillis() % 17576));
    }

    /** Rewrites base + splits to {@code newPkg}; the results live in the app cache. */
    static List<File> cloneAll(Context ctx, List<File> apks, String newPkg) throws Exception {
        return cloneAll(ctx, apks, newPkg, null);
    }

    static List<File> cloneAll(Context ctx, List<File> apks, String newPkg, Clone.Steps steps) throws Exception {
        load(ctx);
        File dir = new File(ctx.getCacheDir(), "clones/" + newPkg);
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create " + dir);
        List<File> out = new ArrayList<File>();
        for (File apk : apks) {
            File target = new File(dir, apk.getName());
            Clone.Result r = Clone.cloneApk(apk, target, newPkg, key, cert, steps);
            if (!r.ok) throw new Exception("Clone failed: " + r.message);
            out.add(target);
        }
        return out;
    }

    /** Removes the rewritten copies once they are installed. */
    static void clean(Context ctx, String newPkg) {
        try { Pkg.deleteTree(new File(ctx.getCacheDir(), "clones/" + newPkg)); } catch (Throwable ignored) { }
    }
}
