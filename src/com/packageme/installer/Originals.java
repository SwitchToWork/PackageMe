package com.packageme.installer;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers which files the user originally chose, so "delete the original after install" can remove them. */
final class Originals {
    private static final ConcurrentHashMap<String, List<Uri>> MAP = new ConcurrentHashMap<String, List<Uri>>();

    static void remember(File slot, List<Uri> uris) {
        try { MAP.put(slot.getCanonicalPath(), new ArrayList<Uri>(uris)); } catch (Throwable ignored) { }
    }

    static void deleteFor(Context c, File slot) {
        try {
            List<Uri> l = MAP.remove(slot.getCanonicalPath());
            if (l == null) return;
            for (Uri u : l) {
                boolean ok = false;
                try {
                    if ("file".equals(u.getScheme())) ok = new File(u.getPath()).delete();
                    else if (DocumentsContract.isDocumentUri(c, u)) ok = DocumentsContract.deleteDocument(c.getContentResolver(), u);
                    else ok = c.getContentResolver().delete(u, null, null) > 0;
                } catch (Throwable ignored) { }
                Journal.add("delete original " + (ok ? "ok" : "not allowed") + ": " + u.getLastPathSegment());
            }
        } catch (Throwable ignored) { }
    }
}
