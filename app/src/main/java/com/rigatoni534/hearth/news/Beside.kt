package com.rigatoni534.hearth.news

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What's to the left of the first page. */
sealed interface Beside {
    data object Nothing : Beside

    /** Hearth's own, on glass. */
    data object News : Beside

    /** Another app's page that slides over the homescreen, like Google's Discover. */
    data class Over(val app: String) : Beside

    /** An app that opens with the same swipe, by its key. */
    data class App(val key: String) : Beside

    fun encode() = when (this) {
        Nothing -> ""
        News -> "news"
        is Over -> "over:$app"
        is App -> "app:$key"
    }

    companion object {
        const val Google = "com.google.android.googlequicksearchbox"
        fun decode(text: String): Beside? = when {
            text == "" -> Nothing
            text == "news" -> News
            text.startsWith("over:") -> Over(text.substring(5))
            text.startsWith("app:") -> App(text.substring(4))
            else -> null
        }

        /** The apps that have a page for homescreens. */
        fun all(context: Context): List<String> =
            context.packageManager.queryIntentServices(Intent(OverlayLink.Action).setData(Uri.parse("app://${context.packageName}:${Process.myUid()}")), 0).map { it.serviceInfo.packageName }.distinct().filter { it != context.packageName }
    }
}

/**
 * Another app's page over the homescreen. It's how Google's own homescreen shows Discover, and other apps made for that
 * work the same way: they draw a window of their own on top of this one, and the homescreen tells them how far the finger went.
 *
 * Google's only answers homescreens that came with the phone, or that are still being made. To others it never says it's [ready].
 */
class OverlayLink(private val activity: ComponentActivity, val app: String, private val onMoved: (Float) -> Unit) : ServiceConnection {
    /** It's attached, and can be pulled in. */
    var ready by mutableStateOf(false)
        private set
    private var it: IBinder? = null
    private var bound = false
    private var version = 0
    private var resumed = false
    private var open = false

    private val answers = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in 1..2) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(Answers)
            if (code == 1) data.readFloat().let { far -> activity.runOnUiThread { open = far > 0f; onMoved(far) } }
            else data.readInt().let { status -> activity.runOnUiThread { ready = status and 1 != 0 } }
            return true
        }
    }

    fun connect() {
        if (bound) return
        val to = Intent(Action).setPackage(app).setData(Uri.parse("app://${activity.packageName}:${Process.myUid()}").buildUpon().appendQueryParameter("v", "7").appendQueryParameter("cv", "9").build())
        version = runCatching { activity.packageManager.queryIntentServices(to, android.content.pm.PackageManager.GET_META_DATA).first().serviceInfo.metaData?.getInt("service.api.version", 1) ?: 1 }.getOrDefault(0)
        bound = version > 0 && runCatching { activity.bindService(to, this, Context.BIND_AUTO_CREATE or Context.BIND_WAIVE_PRIORITY) }.onFailure { e -> Log.w("Hearth", "$app's page can't be used: $e") }.getOrDefault(false)
    }

    override fun onServiceConnected(name: ComponentName, service: IBinder) {
        it = service
        attach()
    }

    override fun onServiceDisconnected(name: ComponentName) {
        it = null
        ready = false
        if (open) onMoved(0f)
        open = false
    }

    /** Gives it this window to go over. */
    private fun attach() {
        val params = activity.window.attributes
        if (params.token == null) {
            activity.window.decorView.post { if (it != null && activity.window.attributes.token != null) attach() }
            return
        }
        if (version >= 3) call(14) {
            writeInt(1)
            Bundle().apply {
                putParcelable("layout_params", params)
                putParcelable("configuration", activity.resources.configuration)
                // 1 is for a page to the left.
                putInt("client_options", 1)
            }.writeToParcel(this, 0)
            writeStrongBinder(answers)
        } else call(4) {
            writeInt(1)
            params.writeToParcel(this, 0)
            writeStrongBinder(answers)
            writeInt(1)
        }
        tellState()
    }

    private fun tellState() = if (version >= 4) call(16) { writeInt(if (resumed) 3 else 1) } else call(if (resumed) 8 else 7)

    fun resume() { resumed = true; tellState() }
    fun pause() { resumed = false; tellState() }

    fun start() = call(1)
    fun scroll(far: Float) = call(2) { writeFloat(far) }
    fun end() = call(3)
    fun close(slowly: Boolean) = call(6) { writeInt(if (slowly) 1 else 0) }

    fun disconnect() {
        call(5) { writeInt(0) }
        if (bound) runCatching { activity.unbindService(this) }
        bound = false
        it = null
        ready = false
        if (open) onMoved(0f)
        open = false
    }

    private fun call(code: Int, write: Parcel.() -> Unit = {}) {
        val to = it ?: return
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken(Overlay)
            data.write()
            to.transact(code, data, null, IBinder.FLAG_ONEWAY)
        } catch (e: Exception) {
            Log.w("Hearth", "$app's page didn't answer: $e")
            ready = false
        } finally {
            data.recycle()
        }
    }

    companion object {
        const val Action = "com.android.launcher3.WINDOW_OVERLAY"
        private const val Overlay = "com.google.android.libraries.launcherclient.ILauncherOverlay"
        private const val Answers = "com.google.android.libraries.launcherclient.ILauncherOverlayCallback"
    }
}
