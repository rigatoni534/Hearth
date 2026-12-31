package com.rigatoni534.hearth.update

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Hearth's own files, for a computer that moves them to a Hearth that's signed with another key: Android
 * makes the user uninstall the old one, and what it remembered goes with it. The manifest only lets adb in.
 *
 *     adb exec-out content read --uri content://com.rigatoni534.hearth.moving/shared_prefs/hearth.xml > hearth.xml
 *     adb shell content write --uri content://com.rigatoni534.hearth.moving/shared_prefs/hearth.xml < hearth.xml
 *
 * Stop Hearth after writing: it has already read the old ones.
 */
class Moving : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val (folder, name) = uri.pathSegments.takeIf { it.size == 2 } ?: throw FileNotFoundException("$uri")
        if (folder !in Folders || !Name.matches(name)) throw FileNotFoundException("$uri")
        val file = File(File(context!!.dataDir, folder), name)
        if (mode != "r") file.parentFile?.mkdirs()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun getType(uri: Uri): String? = null
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    private companion object {
        val Folders = setOf("shared_prefs", "files")
        val Name = Regex("[A-Za-z0-9_-]+\\.(xml|json)")
    }
}
