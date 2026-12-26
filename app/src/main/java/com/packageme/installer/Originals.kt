package com.packageme.installer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.util.ArrayList
import java.util.concurrent.ConcurrentHashMap

/** Remembers which files the user originally chose, so "delete the original after install" can remove them. */
object Originals {
    private val MAP: ConcurrentHashMap<String, List<Uri>> = ConcurrentHashMap()

    fun remember(slot: File, uris: List<Uri>) {
        try {
            MAP[slot.canonicalPath] = ArrayList(uris)
        } catch (ignored: Throwable) {
        }
    }

    fun deleteFor(c: Context, slot: File) {
        try {
            val l = MAP.remove(slot.canonicalPath) ?: return
            for (u in l) {
                var ok = false
                try {
                    if ("file" == u.scheme) {
                        ok = File(u.path!!).delete()
                    } else if (DocumentsContract.isDocumentUri(c, u)) {
                        ok = DocumentsContract.deleteDocument(c.contentResolver, u)
                    } else {
                        ok = c.contentResolver.delete(u, null, null) > 0
                    }
                } catch (ignored: Throwable) {
                }
                Journal.add("delete original " + (if (ok) "ok" else "not allowed") + ": " + u.lastPathSegment)
            }
        } catch (ignored: Throwable) {
        }
    }
}
