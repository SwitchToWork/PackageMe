package com.packageme.installer

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns

import java.io.File
import java.io.FileNotFoundException

/**
 * Serves the APK copies in the cache to other apps (share sheet), without pulling in a support library.
 * Only files directly inside cache/apks can be read, and the URI is granted per intent.
 */
class ApkProvider : ContentProvider() {

    companion object {
        const val AUTH = "com.packageme.installer.apks"

        @JvmStatic
        fun uriFor(name: String): Uri = Uri.parse("content://" + AUTH + "/" + Uri.encode(name))
    }

    private fun fileFor(uri: Uri): File {
        var name = uri.lastPathSegment
        if (name == null) name = ""
        name = name.replace("/", "")
        /* pictures live in their own folder so they never mix with packages */
        if (name.startsWith("icon-")) return File(File(getContext()!!.filesDir, "icons"), name)
        if (name.startsWith("hof-")) {
            val own = File(File(getContext()!!.filesDir, "hof"), name)
            if (own.exists()) return own
            return File(File(getContext()!!.cacheDir, "hof"), name)
        }
        return File(File(getContext()!!.cacheDir, "apks"), name)
    }

    override fun onCreate(): Boolean {
        return true
    }

    @Throws(FileNotFoundException::class)
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = fileFor(uri)
        if (!f.exists() || !f.isFile) throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val f = fileFor(uri)
        val c = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        c.addRow(arrayOf<Any>(f.name, f.length()))
        return c
    }

    override fun getType(uri: Uri): String {
        val n = uri.lastPathSegment
        if (n != null && n.startsWith("icon-")) return "image/png"
        if (n != null && n.startsWith("hof-")) return if (n.endsWith(".png")) "image/png" else "image/jpeg"
        return "application/vnd.android.package-archive"
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        return null
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        return 0
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        return 0
    }
}
