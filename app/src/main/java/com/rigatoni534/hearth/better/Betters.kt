package com.rigatoni534.hearth.better

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageItemInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeLayout
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

/** An app with Better Widgets. */
class BetterApp(val name: String, val label: String, val widgets: List<BetterKind>) {
    val plays get() = widgets.any { it.service != null }
}

/** One of an app's Better Widgets, as its manifest tells it. None of the app's code runs for this. */
class BetterKind(
    val app: String,
    val appLabel: String,
    val id: String,
    val label: String,
    val about: String,
    /** A picture in the app's resources. 0 is the app's own icon. */
    val icon: Int,
    val cells: Pair<Int, Int>,
    val least: Pair<Int, Int>,
    val most: Pair<Int, Int>?,
    /** Where it's asked what's in the widget. */
    val authority: String? = null,
    /** Or, for what a music app plays, its playback service. */
    val service: ComponentName? = null,
) {
    /** What it's saved as on the homescreen. */
    val key get() = "$app/$id"
}

/**
 * The apps that registered Better Widgets, and which of them the user allows. An app registers by having it in
 * its manifest. Until the user says yes, Hearth doesn't start it, and ignores what it asks for.
 */
class Betters(private val context: Context, private val scope: CoroutineScope, private val layout: HomeLayout) {
    enum class Access { Allowed, Blocked }

    /** Something the user has to say yes or no to. [spot] is where it goes, or null for wherever there's room. */
    class Question(val kind: BetterKind, val spot: HomeItem?, val fromApp: Boolean = false)

    private val saved = context.getSharedPreferences("betters", Context.MODE_PRIVATE)
    private val packages = context.packageManager

    var apps by mutableStateOf<List<BetterApp>>(emptyList())
        private set

    /** They've been looked for at least once. */
    var looked by mutableStateOf(false)
        private set

    /** What the user decided, by the app's package. */
    private val decided = mutableStateMapOf<String, Access>()
    var question by mutableStateOf<Question?>(null)
        private set

    /** What apps asked to have added, until the user gets to see the question. */
    private val asked = ConcurrentHashMap<String, String>()

    /** What the widgets showed last, by their place on the homescreen, so they don't start out empty. */
    internal val shown = mutableStateMapOf<Long, BetterReply>()

    /** One thread for each app, so one that hangs only keeps itself waiting. */
    private val lanes = ConcurrentHashMap<String, CoroutineDispatcher>()

    fun find(key: String): BetterKind? = apps.firstNotNullOfOrNull { app -> app.widgets.firstOrNull { it.key == key } }
    fun access(app: String): Access? = decided[app]
    fun allowed(app: String) = decided[app] == Access.Allowed

    /** The music apps that the user allows. */
    val players: List<String> get() = apps.filter { it.plays && allowed(it.name) }.map { it.name }

    /** Looks for them again: after an app was installed, updated or removed. */
    suspend fun look() {
        val found = withContext(Dispatchers.IO) { runCatching { find() }.onFailure { Log.w(Tag, "Couldn't look for Better Widgets", it) }.getOrDefault(emptyList()) }
        decided.keys.retainAll(found.map { it.name }.toSet())
        for (app in found) {
            val said = saved.getString(app.name, null)?.split(':')
            // Another app with the same name, signed by someone else, has to be allowed again.
            val access = said?.takeIf { it.getOrNull(1) == signer(app.name) }?.let { runCatching { Access.valueOf(it[0]) }.getOrNull() }
            if (access == null) decided.remove(app.name) else decided[app.name] = access
        }
        apps = found
        looked = true
        // Ones that were on the homescreen before there was anything to allow: the user put them there.
        if (!BuildConfig.TV && !saved.getBoolean(Moved, false)) {
            layout.items.filter { it.kind == HomeItem.Kind.Better }.mapNotNull { find(it.key) }.forEach { set(it.app, Access.Allowed) }
            saved.edit { putBoolean(Moved, true) }
        }
    }

    fun set(app: String, access: Access) {
        decided[app] = access
        saved.edit { putString(app, "${access.name}:${signer(app)}") }
    }

    // ---- Asking the user ----

    fun ask(kind: BetterKind, spot: HomeItem? = null) {
        question = Question(kind, spot)
    }

    fun answered() {
        question = null
    }

    /** [app] wants [id] on the homescreen. Comes from any thread. Gives back what it takes for the user to see the question. */
    internal fun asks(app: String, id: String): PendingIntent {
        asked[app] = id
        return PendingIntent.getActivity(
            context, app.hashCode(), Intent().setClassName(context, homescreen).putExtra(Asked, app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** The app sent the user here with what it asked for. Anyone can open Hearth like this, so only what was really asked counts. */
    fun showAsked(app: String) {
        val id = asked.remove(app) ?: return
        scope.launch {
            if (apps.none { it.name == app }) look()
            val kind = find("$app/$id") ?: return@launch
            if (decided[app] != Access.Blocked) question = Question(kind, null, fromApp = true)
        }
    }

    // ---- Talking to an app ----

    /** What [item] shows at this size, or null when its app doesn't answer. */
    internal suspend fun content(item: HomeItem, kind: BetterKind, size: BetterSize): BetterReply? = call(kind, Protocol.Content, kind.id, item, size)

    /** Does [action] in the app. Gives back what the widget shows after that, if the app says so right away. */
    internal suspend fun act(item: HomeItem, kind: BetterKind, size: BetterSize, action: Does.Call, value: Any?): BetterReply? =
        call(kind, Protocol.Action, action.id, item, size) {
            when (val v = value ?: action.value) {
                is Boolean -> putBoolean("value", v)
                is Number -> putDouble("value", v.toDouble())
                is String -> putString("value", v)
            }
        }

    fun added(item: HomeItem) = tell(item, Protocol.Added)
    fun removed(item: HomeItem) {
        shown.remove(item.id)
        tell(item, Protocol.Removed)
    }

    private fun tell(item: HomeItem, what: String) {
        val kind = find(item.key)?.takeIf { it.authority != null && allowed(it.app) } ?: return
        scope.launch { call(kind, what, kind.id, item, null) }
    }

    private suspend fun call(kind: BetterKind, method: String, arg: String, item: HomeItem, size: BetterSize?, more: Bundle.() -> Unit = {}): BetterReply? {
        val authority = kind.authority ?: return null
        if (!allowed(kind.app)) return null
        val extras = Bundle().apply {
            putInt("protocol", Protocol.Version)
            putString("widget", kind.id)
            putString("instance", item.id.toString())
            putStringArray("elements", Elements)
            if (size != null) {
                putInt("width_dp", size.width)
                putInt("height_dp", size.height)
                putBoolean("dark", size.dark)
            }
            more()
        }
        return withContext(lanes.getOrPut(kind.app) { Dispatchers.IO.limitedParallelism(1) }) {
            try {
                // Unstable, so Hearth stays when the app crashes in the middle of it.
                val answer = context.contentResolver.acquireUnstableContentProviderClient(authority)?.use { it.call(method, arg, extras) }
                if (method == Protocol.Added || method == Protocol.Removed) null else answer?.let { readReply(it, kind, context) }
            } catch (e: Exception) {
                Log.i(Tag, "${kind.app} didn't answer $method: $e")
                null
            }
        }
    }

    /** Each time the app says that there's something new in [kind]. */
    internal fun changes(kind: BetterKind) = callbackFlow {
        val watcher = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // Android refuses when the app just went away.
        runCatching { context.contentResolver.registerContentObserver(Uri.parse("content://${kind.authority}/${Uri.encode(kind.id)}"), false, watcher) }
        awaitClose { context.contentResolver.unregisterContentObserver(watcher) }
    }.conflate()

    fun open(app: String) {
        val intent = packages.getLaunchIntentForPackage(app) ?: packages.getLeanbackLaunchIntentForPackage(app) ?: return
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---- Finding them ----

    private fun find(): List<BetterApp> {
        val kinds = ArrayList<BetterKind>()
        for (found in packages.queryIntentContentProviders(Intent(Protocol.ActionProvider), PackageManager.GET_META_DATA)) {
            val info = found.providerInfo ?: continue
            if (!info.exported && info.packageName != context.packageName) continue
            val label = labelOf(info.packageName) ?: continue
            try {
                val resources = packages.getResourcesForApplication(info.packageName)
                info.loadXmlMetaData(packages, Protocol.Meta)?.use { xml -> kinds += read(xml, resources, info, label, info.authority.substringBefore(';')) }
            } catch (e: Exception) {
                Log.w(Tag, "${info.packageName}'s list of Better Widgets can't be read", e)
            }
        }
        for (found in packages.queryIntentServices(Intent(Protocol.ActionPlayer), 0)) {
            val info = found.serviceInfo?.takeIf { it.exported } ?: continue
            val label = labelOf(info.packageName) ?: continue
            kinds += BetterKind(
                info.packageName, label, Protocol.PlayerId, label, "The song, its lyrics and the buttons. Shows more the bigger you make it.", 0,
                Whole to 3, 1 to 1, null, service = ComponentName(info.packageName, info.name),
            )
        }
        return kinds.distinctBy { it.key }.groupBy { it.app }.map { (name, all) -> BetterApp(name, all[0].appLabel, all) }.sortedBy { it.label.lowercase() }
    }

    private fun labelOf(app: String): String? = runCatching { packages.getApplicationInfo(app, 0).loadLabel(packages).toString() }.getOrNull()

    private fun read(xml: XmlResourceParser, resources: Resources, info: PackageItemInfo, appLabel: String, authority: String): List<BetterKind> {
        val all = ArrayList<BetterKind>()
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG || xml.name != "better-widget") continue
            fun text(name: String, space: String? = null): String? {
                val from = xml.getAttributeResourceValue(space, name, 0)
                return if (from != 0) resources.getString(from) else xml.getAttributeValue(space, name)
            }
            fun size(name: String): Pair<Int, Int>? = text(name)?.split('x')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 2 && it.all { n -> n in 1..12 } }?.let { it[0] to it[1] }
            val id = text("id")?.takeIf { it.isNotBlank() && it.length <= 64 && '/' !in it } ?: continue
            all += BetterKind(
                info.packageName, appLabel, id, text("label", Android)?.take(60) ?: appLabel, text("description", Android)?.take(200).orEmpty(),
                xml.getAttributeResourceValue(Android, "icon", 0), size("size") ?: (4 to 2), size("min_size") ?: (1 to 1), size("max_size"), authority,
            )
        }
        return all
    }

    /** Who signed the app, or an empty text when that can't be told. */
    private fun signer(app: String): String = runCatching {
        @Suppress("DEPRECATION")
        val from = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packages.getPackageInfo(app, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else packages.getPackageInfo(app, PackageManager.GET_SIGNATURES).signatures
        // The first one stays the same when an app changes its key.
        from?.firstOrNull()?.let { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }
    }.getOrNull().orEmpty()

    companion object {
        /** As wide as the homescreen. */
        const val Whole = 99
        const val Asked = "better_asked"
        private const val Moved = "#moved"

        /** The TV has a homescreen of its own. */
        private val homescreen = if (BuildConfig.TV) "com.rigatoni534.hearth.tv.TvActivity" else "com.rigatoni534.hearth.MainActivity"
        private const val Android = "http://schemas.android.com/apk/res/android"
        internal const val Tag = "BetterWidgets"
    }
}

/** How much room a widget has, in dp, and whether the phone's in dark mode. */
internal data class BetterSize(val width: Int, val height: Int, val dark: Boolean)
