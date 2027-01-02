package com.rigatoni534.hearth.better

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.hearth

/**
 * Where an app with Better Widgets can ask how it stands with the user, and ask for one of them to be added. Android tells
 * who's calling, so an app only ever speaks for itself. Nothing here changes the homescreen: that takes the user.
 */
class HostProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val context = requireNotNull(context)
        val betters = context.hearth.betters
        val app = callingPackage
        return Bundle().apply {
            putInt("protocol", Protocol.Version)
            putString("host", "Hearth")
            putString("host_version", BuildConfig.VERSION_NAME)
            if (app == null) return@apply putString("error", "unknown_app")
            val access = betters.access(app)
            putString("status", when (access) { Betters.Access.Allowed -> "allowed"; Betters.Access.Blocked -> "blocked"; null -> "new" })
            putStringArray("elements", Elements)
            putStringArray("added", context.hearth.layout.items.map { it.key }.filter { it.substringBefore('/') == app }.map { it.substringAfter('/') }.toTypedArray())
            when (method) {
                Protocol.Hello -> Unit
                // The app opens the question itself, so it can only come up while the user's looking at that app.
                Protocol.RequestAdd -> if (arg.isNullOrBlank()) putString("error", "no_widget") else if (access != Betters.Access.Blocked) putParcelable("confirm", betters.asks(app, arg))
                else -> putString("error", "unknown_method")
            }
        }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}
