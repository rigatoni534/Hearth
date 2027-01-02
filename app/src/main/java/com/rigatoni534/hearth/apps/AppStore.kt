package com.rigatoni534.hearth.apps

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.rigatoni534.hearth.MainActivity
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.settings.SettingsActivity
import java.text.Collator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One of the user's profiles that has apps: their own, or work, say. */
data class Profile(val user: UserHandle, val serial: Long, val name: String)

/** Every app a homescreen shows, in every profile of the user. Hearth is one of them: it opens its settings. */
class AppStore(
    private val context: Context, private val scope: CoroutineScope, private val layout: HomeLayout, private val usage: Usage,
    private val prefs: Prefs, private val looks: Looks,
    private val betters: Betters,
) {
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val iconPx = (60 * context.resources.displayMetrics.density).toInt()
    private val stale = Channel<Unit>(Channel.CONFLATED)

    /** By name. Empty only until they've been read for the first time. */
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    private var byKey by mutableStateOf<Map<String, AppEntry>>(emptyMap())
    private var infos = emptyMap<String, LauncherActivityInfo>()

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
        // The user customized something.
        scope.launch {
            snapshotFlow { prefs.iconRecipe() to looks.all }.drop(1).collectLatest {
                val before = apps.map { it.label }
                apps.forEach(::dress)
                if (apps.map { it.label } != before) apps = apps.sortedWith(byName())
                drawIcons()
            }
        }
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
        val opening = ActivityOptions.makeScaleUpAnimation(view, from.left, from.top, from.width(), from.height())
        if (isHearth(app)) {
            view.context.startActivity(Intent(view.context, SettingsActivity::class.java), opening.toBundle())
            return
        }
        usage.opened(app.key)
        try {
            launcher.startMainActivity(app.component, app.user, from, opening.toBundle())
        } catch (_: RuntimeException) {
            // It was just removed, or its profile is paused.
            Toast.makeText(context, "${app.label} can't be opened right now", Toast.LENGTH_SHORT).show()
            reload()
        }
    }

    /** The homescreen itself. In the tray it stands for its settings. */
    fun isHearth(app: AppEntry) = app.component.packageName == context.packageName && app.component.className == MainActivity::class.java.name

    /** Android's page about the app of [key]. */
    fun openInfo(key: String) {
        runCatching { launcher.startAppDetailsActivity(componentOf(key) ?: return, userOf(key) ?: return, null, null) }
            .onFailure { Toast.makeText(context, "Android didn't open that page", Toast.LENGTH_SHORT).show() }
    }

    /** Whether it's one the user can take off the phone, and not a part of Android. */
    fun canUninstall(app: AppEntry): Boolean = runCatching {
        // Hearth's weather comes and goes with Hearth.
        if (app.component.packageName == context.packageName && !isHearth(app)) return false
        launcher.getApplicationInfo(app.component.packageName, 0, app.user).flags and ApplicationInfo.FLAG_SYSTEM == 0
    }.getOrDefault(false)

    /** Android asks the user whether they're sure. */
    fun uninstall(app: AppEntry, from: Context) {
        runCatching {
            from.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null)).putExtra(Intent.EXTRA_USER, app.user))
        }.onFailure { Toast.makeText(context, "${app.label} can't be uninstalled from here", Toast.LENGTH_SHORT).show() }
    }

    private fun userOf(key: String): UserHandle? = key.substringAfterLast('#').toLongOrNull()?.let(users::getUserForSerialNumber)

    private fun byName(): Comparator<AppEntry> {
        val names = Collator.getInstance()
        return Comparator { a, b -> names.compare(a.label, b.label).let { if (it != 0) it else a.key.compareTo(b.key) } }
    }

    private fun recipeOf(app: AppEntry) = prefs.iconRecipe(looks.of(app.key))

    /** Gives it the name and the shape the user wants. Its picture comes later. */
    private fun dress(app: AppEntry) {
        app.label = looks.of(app.key).name ?: app.ownLabel
        app.form = recipeOf(app).form
    }

    private suspend fun read() {
        val known = byKey
        val found = withContext(Dispatchers.IO) {
            val order = byName()
            launcher.profiles.flatMap { user ->
                // A profile that's locked has none to show.
                val list = runCatching { launcher.getActivityList(null, user) }.getOrDefault(emptyList())
                val serial = users.getSerialNumberForUser(user)
                list.map { info ->
                    val label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName }
                    val updated = runCatching {
                        launcher.getApplicationInfo(info.componentName.packageName, 0, user)?.let { java.io.File(it.sourceDir).lastModified() }
                    }.getOrNull() ?: 0L
                    val before = known[AppEntry.keyOf(info.componentName, serial)]
                    val entry = if (before != null && before.ownLabel == label && before.updatedAt == updated) before
                    else AppEntry(info.componentName, user, serial, label, updated)
                    dress(entry)
                    entry to info
                }
            }.sortedWith { a, b -> order.compare(a.first, b.first) }
        }
        apps = found.map { it.first }
        byKey = apps.associateBy { it.key }
        infos = found.associate { it.first.key to it.second }
        profiles = apps.distinctBy { it.user }.map { Profile(it.user, it.userSerial, nameOf(it.user)) }.sortedBy { it.user != Process.myUserHandle() }
        val gone = withContext(Dispatchers.IO) { layout.appKeys().filterNot(::installed) }
        layout.forget(gone.toSet())
        layout.fillIfNew(this)
        betters.look()
        drawIcons()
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

    /** Draws the ones that don't look the way they should yet. */
    private suspend fun drawIcons() = coroutineScope {
        // The homescreen's first: those are looked at right away.
        val home = layout.items.map { it.key }.toSet()
        val few = Dispatchers.Default.limitedParallelism(4)
        for (app in apps.filter { it.drawnAs != recipeOf(it) }.sortedBy { it.key !in home }) launch {
            val recipe = recipeOf(app)
            val info = infos[app.key] ?: return@launch
            val drawn = withContext(few) {
                val drawable = recipe.picture?.let(looks::pictureOf) ?: runCatching { info.getIcon(0) }.getOrNull() ?: context.packageManager.defaultActivityIcon
                drawn(context, drawable, iconPx, app.user, recipe)
            }
            // It could have been changed again by now.
            if (recipe == recipeOf(app)) drawn.showOn(app)
        }
    }
}

/** An icon that's ready to be shown. */
internal class Drawn(private val bitmap: Bitmap, private val look: IconLook, private val glass: GlassParts?, private val recipe: IconRecipe) {
    fun showOn(entry: IconEntry) = entry.show(bitmap, look, glass, recipe)
}

internal fun drawn(context: Context, icon: Drawable, px: Int, user: UserHandle, recipe: IconRecipe): Drawn {
    val bitmap = iconIn(context, icon, px, user, recipe.form)
    val glass = if (recipe.kind == IconKind.Glass) glassOf(context, icon, px, user, clear = recipe.tint == GlassTint.Clear) else null
    return Drawn(bitmap, lookAt(bitmap), glass, recipe)
}

/** How the icon of something with this [look] is drawn. */
internal fun Prefs.iconRecipe(look: Look? = null): IconRecipe {
    val kind = (look?.kind ?: if (glassIcons) IconKind.Glass else IconKind.App).let { if (it == IconKind.Picture && look?.picture == null) IconKind.App else it }
    return IconRecipe(look?.form ?: iconForm, kind, look?.picture.takeIf { kind == IconKind.Picture }, glassTint)
}
