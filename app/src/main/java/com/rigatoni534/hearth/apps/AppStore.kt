package com.rigatoni534.hearth.apps

import android.app.ActivityOptions
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import com.rigatoni534.hearth.home.HomeLayout
import java.text.Collator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One of the user's profiles that has apps: their own, or work, say. */
data class Profile(val user: UserHandle, val serial: Long, val name: String)

/** Every app a homescreen shows, in every profile of the user, except Hearth itself. */
class AppStore(private val context: Context, private val scope: CoroutineScope, private val layout: HomeLayout, private val usage: Usage) {
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val iconPx = (60 * context.resources.displayMetrics.density).toInt()
    private val stale = Channel<Unit>(Channel.CONFLATED)

    /** By name. Empty only until they've been read for the first time. */
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    private var byKey by mutableStateOf<Map<String, AppEntry>>(emptyMap())

    /** The user's own profile first. */
    var profiles by mutableStateOf<List<Profile>>(emptyList())
        private set

    init {
        launcher.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageAdded(name: String, user: UserHandle) = reload()
            override fun onPackageChanged(name: String, user: UserHandle) = reload()
            override fun onPackageRemoved(name: String, user: UserHandle) = reload()
            override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
            override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
        })
        scope.launch {
            for (again in stale) read()
        }
        reload()
    }

    /** Reads them again, soon. */
    fun reload() {
        stale.trySend(Unit)
    }

    /** The app saved as [key]. Some apps change icon by swapping activities: then it's the one they have now. */
    fun find(key: String): AppEntry? = byKey[key] ?: run {
        val name = key.substringBefore('/')
        val user = key.substringAfterLast('#')
        apps.firstOrNull { it.component.packageName == name && it.userSerial.toString() == user }
    }

    /** The app [name] in the user's own profile. */
    fun ofPackage(name: String?): AppEntry? = apps.firstOrNull { it.component.packageName == name && it.user == Process.myUserHandle() }

    fun open(app: AppEntry, view: View, from: Rect) {
        usage.opened(app.key)
        val opening = ActivityOptions.makeScaleUpAnimation(view, from.left, from.top, from.width(), from.height())
        try {
            launcher.startMainActivity(app.component, app.user, from, opening.toBundle())
        } catch (_: RuntimeException) {
            // It was just removed, or its profile is paused.
            Toast.makeText(context, "${app.label} can't be opened right now", Toast.LENGTH_SHORT).show()
            reload()
        }
    }

    private suspend fun read() {
        val known = byKey
        val found = withContext(Dispatchers.IO) {
            val names = Collator.getInstance()
            launcher.profiles.flatMap { user ->
                // A profile that's locked has none to show.
                val list = runCatching { launcher.getActivityList(null, user) }.getOrDefault(emptyList())
                val serial = users.getSerialNumberForUser(user)
                list.filter { it.componentName.packageName != context.packageName }.map { info ->
                    val label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName }
                    val updated = runCatching {
                        launcher.getApplicationInfo(info.componentName.packageName, 0, user)?.let { java.io.File(it.sourceDir).lastModified() }
                    }.getOrNull() ?: 0L
                    val before = known[AppEntry.keyOf(info.componentName, serial)]
                    val entry = if (before != null && before.label == label && before.updatedAt == updated) before
                    else AppEntry(info.componentName, user, serial, label, updated)
                    entry to info
                }
            }.sortedWith { a, b -> names.compare(a.first.label, b.first.label).let { if (it != 0) it else a.first.key.compareTo(b.first.key) } }
        }
        apps = found.map { it.first }
        byKey = apps.associateBy { it.key }
        profiles = apps.distinctBy { it.user }.map { Profile(it.user, it.userSerial, nameOf(it.user)) }.sortedBy { it.user != Process.myUserHandle() }
        val gone = withContext(Dispatchers.IO) { layout.appKeys().filterNot(::installed) }
        layout.forget(gone.toSet())
        layout.fillIfNew(this)
        // The homescreen's first: those are looked at right away.
        val home = layout.items.map { it.key }.toSet()
        drawIcons(found.filter { it.first.icon == null }.sortedBy { it.first.key !in home })
    }

    private fun nameOf(user: UserHandle): String {
        if (user == Process.myUserHandle()) return "Default"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            when (runCatching { launcher.getLauncherUserInfo(user)?.userType }.getOrNull()) {
                UserManager.USER_TYPE_PROFILE_CLONE -> return "Clone"
                UserManager.USER_TYPE_PROFILE_PRIVATE -> return "Private"
            }
        }
        // Android calls it "Work Apps", or whatever the phone's maker made of it.
        return runCatching { context.packageManager.getUserBadgedLabel("Apps", user).toString() }.getOrDefault("")
            .replace("Apps", "").trim().ifEmpty { "Work" }
    }

    /** Whether the app of a saved key is still there, even while it can't be opened. */
    private fun installed(key: String): Boolean {
        val user = users.getUserForSerialNumber(key.substringAfterLast('#').toLongOrNull() ?: return false) ?: return false
        return try {
            launcher.getApplicationInfo(key.substringBefore('/'), 0, user) != null
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: SecurityException) {
            true
        }
    }

    private suspend fun drawIcons(apps: List<Pair<AppEntry, LauncherActivityInfo>>) = coroutineScope {
        val few = Dispatchers.Default.limitedParallelism(4)
        for ((app, info) in apps) launch {
            val (bitmap, look) = withContext(few) {
                val drawable = runCatching { info.getBadgedIcon(0) }.getOrNull() ?: context.packageManager.defaultActivityIcon
                val bitmap = drawable.toBitmap(iconPx, iconPx)
                bitmap to lookAt(bitmap)
            }
            app.show(bitmap, look)
        }
    }
}
