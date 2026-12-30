package com.rigatoni534.hearth.tv

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import com.rigatoni534.hearth.apps.lookAt
import java.text.Collator
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app on the TV, with its [banner], or its [icon] when it has none. */
@Stable
class TvApp(val key: String, val name: String, val open: Intent, val banner: ImageBitmap?, val icon: ImageBitmap?, val rainbow: Float, val updated: Long)

enum class TvSort(val label: String) { Name("A–Z"), Color("Color"), Custom("Custom") }

/** What the screensaver can show. */
enum class SaverPiece { Time, Weather, Song, Wifi, Cast }

/** What only the TV remembers: its apps, the favorites, and the screensaver. The rest is in Hearth's Prefs. */
class TvState private constructor(private val context: Context) {
    private val store = context.getSharedPreferences("tv", Context.MODE_PRIVATE)

    var sort by saved("sort", TvSort.Name, { it.name }) { name -> TvSort.entries.firstOrNull { it.name == name } }
    var favorites by saved("favorites", emptyList<String>(), { it.joinToString("\n") }) { it.split('\n').filter(String::isNotEmpty) }
        private set
    private var order by saved("order", emptyList<String>(), { it.joinToString("\n") }) { it.split('\n').filter(String::isNotEmpty) }

    /** How many shapes there are behind everything. */
    var shapes by saved("shapes", 7, { it.toString() }) { it.toIntOrNull()?.coerceIn(0, 16) }
    var everywhere by flag("weather_everywhere", true)

    var saverBack by saved("saver_back", SaverBack.Shapes, { it.name }) { name -> SaverBack.entries.firstOrNull { it.name == name } }
    var saverEffects by flag("saver_effects", true)
    private var saverSizes by saved("saver_sizes", emptyMap<SaverPiece, Float>(), { all -> all.entries.joinToString(",") { "${it.key.name}=${it.value}" } }) { text ->
        text.split(',').mapNotNull { one ->
            val piece = SaverPiece.entries.firstOrNull { it.name == one.substringBefore('=') } ?: return@mapNotNull null
            one.substringAfter('=').toFloatOrNull()?.let { piece to it.coerceIn(0f, 1.5f) }
        }.toMap()
    }

    /** How big [piece] of the screensaver is, or 0 when it's off. */
    fun saverSize(piece: SaverPiece) = saverSizes[piece] ?: if (store.getString("saver_${piece.name.lowercase()}", null) == "false") 0f else 0.75f

    fun setSaverSize(piece: SaverPiece, size: Float) {
        saverSizes = saverSizes + (piece to size)
    }

    /** The Wi-Fi's name when it was last told: the screensaver isn't always allowed to ask. */
    var wifiSeen by saved("wifi_seen", "", { it }) { it }

    /** The screensaver there was before Hearth's. */
    var oldSaver by saved("old_saver", "", { it }) { it }

    /** Null until they've been read. */
    var apps by mutableStateOf<List<TvApp>?>(null)
        private set

    val sorted: List<TvApp>
        get() = apps.orEmpty().let { all ->
            when (sort) {
                TvSort.Name -> all
                TvSort.Color -> all.sortedBy { it.rainbow }
                TvSort.Custom -> all.inOrder(order) { it.key }
            }
        }

    val favoriteApps: List<TvApp> get() = apps.orEmpty().associateBy { it.key }.let { all -> favorites.mapNotNull(all::get) }

    fun toggleFavorite(app: TvApp) {
        favorites = if (app.key in favorites) favorites - app.key else favorites + app.key
    }

    /** Goes by the ones that are shown: an app that's gone keeps its place for when it's back. */
    fun moveFavorite(key: String, by: Int) {
        val shown = favoriteApps.map { it.key }
        val to = shown.getOrNull(shown.indexOf(key) + by) ?: return
        favorites = favorites.moved(favorites.indexOf(key), favorites.indexOf(to))
    }

    /** From here on they're in the user's order, which starts out as the one that's on screen. */
    fun startMoving() {
        if (order.isEmpty()) order = sorted.map { it.key }
        sort = TvSort.Custom
    }

    fun moveApp(from: Int, to: Int) {
        order = sorted.map { it.key }.moved(from, to)
    }

    /** Looks which apps there are. Pictures that are still right are kept. */
    suspend fun refresh() {
        val known = apps.orEmpty().associateBy { it.key }
        val now = withContext(Dispatchers.IO) { read(known) }
        if (apps?.map { it.key to it.updated } != now.map { it.key to it.updated }) apps = now
    }

    /** Every app made for TVs, and the ones for phones that someone put on here themselves. */
    private fun read(known: Map<String, TvApp>): List<TvApp> {
        val pm = context.packageManager
        fun all(category: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), PackageManager.MATCH_ALL).map { it.activityInfo }.distinctBy { it.packageName }
        val forTv = all(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val mine = forTv.map { it.packageName }.toSet()
        val others = all(Intent.CATEGORY_LAUNCHER).filter { it.packageName !in mine && it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
        val names = Collator.getInstance()
        return (forTv.map { it to true } + others.map { it to false }).filter { it.first.packageName != context.packageName }.map { (info, tv) ->
            val updated = runCatching { pm.getPackageInfo(info.packageName, 0).lastUpdateTime }.getOrDefault(0)
            known[info.packageName]?.takeIf { it.updated == updated } ?: look(info, tv, updated)
        }.sortedWith { a, b -> names.compare(a.name, b.name) }
    }

    private fun look(info: ActivityInfo, tv: Boolean, updated: Long): TvApp {
        val pm = context.packageManager
        val banner = if (tv) runCatching { (info.loadBanner(pm) ?: info.applicationInfo.loadBanner(pm))?.toBitmap(320, 180) }.getOrNull() else null
        val icon = if (banner == null) runCatching { info.loadIcon(pm).toBitmap(128, 128) }.getOrNull() else null
        return TvApp(
            info.packageName, info.loadLabel(pm).toString(),
            Intent(Intent.ACTION_MAIN).addCategory(if (tv) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER).setClassName(info.packageName, info.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            banner?.asImageBitmap(), icon?.asImageBitmap(), (banner ?: icon)?.let { runCatching { lookAt(it).rainbow }.getOrNull() } ?: Float.MAX_VALUE, updated,
        )
    }

    private fun flag(key: String, default: Boolean) = saved(key, default, { it.toString() }) { it.toBooleanStrictOrNull() }

    private fun <T> saved(key: String, default: T, write: (T) -> String, read: (String) -> T?) = object : ReadWriteProperty<TvState, T> {
        private var now by mutableStateOf(store.getString(key, null)?.let(read) ?: default)
        override fun getValue(thisRef: TvState, property: KProperty<*>): T = now
        override fun setValue(thisRef: TvState, property: KProperty<*>, value: T) {
            now = value
            store.edit { putString(key, write(value)) }
        }
    }

    companion object {
        // It only holds on to the application.
        @android.annotation.SuppressLint("StaticFieldLeak")
        private var one: TvState? = null
        fun of(context: Context): TvState = one ?: TvState(context.applicationContext).also { one = it }
    }
}

val Context.tv get() = TvState.of(this)
