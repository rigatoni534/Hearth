package com.rigatoni534.hearth.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.UserHandle
import android.os.UserManager
import android.widget.Toast
import androidx.compose.runtime.mutableStateMapOf
import com.rigatoni534.hearth.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A shortcut into an app, like a chat or a new note. */
class ShortcutEntry(key: String, label: String) : IconEntry(key, label)

/** The shortcuts of other apps. Android only shares them with the phone's homescreen. */
class ShortcutStore(private val context: Context, private val scope: CoroutineScope, private val prefs: Prefs) {
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val iconPx = (60 * context.resources.displayMetrics.density).toInt()
    private val known = mutableStateMapOf<String, ShortcutEntry>()

    fun keyOf(info: ShortcutInfo) = "${info.`package`}/${info.id}#${users.getSerialNumberForUser(info.userHandle)}"

    /** The shortcut that's saved as [key]. It's called [label] until (or unless) Android says what it is. */
    fun find(key: String, label: String): ShortcutEntry = known[key] ?: ShortcutEntry(key, label)

    /** Reads the ones that are on the homescreen. */
    fun load(keys: List<String>) {
        if (!launcher.hasShortcutHostPermission()) return
        for (key in keys) if (known[key].let { it?.icon == null || it.drawnAs != recipe() }) scope.launch {
            val info = withContext(Dispatchers.IO) {
                runCatching {
                    val query = LauncherApps.ShortcutQuery().setPackage(packageOf(key)).setShortcutIds(listOf(idOf(key)))
                        .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                    launcher.getShortcuts(query, userOf(key) ?: return@runCatching null)?.firstOrNull()
                }.getOrNull()
            } ?: return@launch
            known[key] = entry(info)
        }
    }

    suspend fun entry(info: ShortcutInfo): ShortcutEntry {
        val entry = ShortcutEntry(keyOf(info), (info.shortLabel ?: info.longLabel ?: "").toString())
        val recipe = recipe()
        entry.form = recipe.form
        val drawn = withContext(Dispatchers.IO) { runCatching { launcher.getShortcutIconDrawable(info, 0)?.let { drawn(context, it, iconPx, info.userHandle, recipe) } }.getOrNull() }
        drawn?.showOn(entry)
        return entry
    }

    private fun recipe() = prefs.iconRecipe()

    /** What [app] offers for the homescreen right now. */
    suspend fun of(app: AppEntry): List<ShortcutInfo> = withContext(Dispatchers.IO) {
        if (!launcher.hasShortcutHostPermission()) return@withContext emptyList()
        runCatching {
            val query = LauncherApps.ShortcutQuery().setActivity(app.component)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
            launcher.getShortcuts(query, app.user).orEmpty().filter { it.isEnabled }.sortedBy { it.rank }
        }.getOrDefault(emptyList())
    }

    /** Tells Android it's on the homescreen, so the app can't take it back. */
    fun pin(key: String) = setPinned(key, true)
    fun unpin(key: String) = setPinned(key, false)

    private fun setPinned(key: String, on: Boolean) {
        val user = userOf(key) ?: return
        runCatching {
            val query = LauncherApps.ShortcutQuery().setPackage(packageOf(key)).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            val ids = launcher.getShortcuts(query, user).orEmpty().map { it.id }.toSet()
            launcher.pinShortcuts(packageOf(key), (if (on) ids + idOf(key) else ids - idOf(key)).toList(), user)
        }
    }

    fun open(entry: ShortcutEntry, from: Rect) {
        try {
            launcher.startShortcut(packageOf(entry.key), idOf(entry.key), from, null, userOf(entry.key) ?: return)
        } catch (_: ActivityNotFoundException) {
            gone(entry)
        } catch (_: RuntimeException) {
            gone(entry)
        }
    }

    private fun gone(entry: ShortcutEntry) = Toast.makeText(context, "${entry.label} can't be opened right now", Toast.LENGTH_SHORT).show()

    private fun packageOf(key: String) = key.substringBefore('/')
    private fun idOf(key: String) = key.substringAfter('/').substringBeforeLast('#')
    private fun userOf(key: String): UserHandle? = key.substringAfterLast('#').toLongOrNull()?.let(users::getUserForSerialNumber)
}

/** The component of a widget's or app's key. */
fun componentOf(key: String): ComponentName? = ComponentName.unflattenFromString(key.substringBeforeLast('#'))
