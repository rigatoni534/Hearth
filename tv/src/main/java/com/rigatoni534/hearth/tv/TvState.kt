package com.rigatoni534.hearth.tv

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Process
import android.util.DisplayMetrics
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.get
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.apps.iconIn
import com.rigatoni534.hearth.apps.lookAt
import com.rigatoni534.hearth.saver.SaverBack
import com.rigatoni534.hearth.saver.SaverPiece
import java.text.Collator
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app on the TV, with its [banner] if it has one, and its [icon] in the shape of [form]. */
@Stable
class TvApp(val key: String, val name: String, val open: Intent, val banner: ImageBitmap?, val icon: ImageBitmap?, val form: IconForm, val rainbow: Float, val updated: Long)

enum class TvSort(val label: String) { Name("A–Z"), Color("Color"), Custom("Custom") }

/** What's at the top left. */
enum class Brand(val label: String) { Android("Android"), Hearth("Hearth"), Own("Your own") }

/** What only the TV remembers: its apps, the favorites, and the screensaver. The rest is in Hearth's Prefs. */
class TvState private constructor(private val context: Context) {
    private val store = context.getSharedPreferences("tv", Context.MODE_PRIVATE)

    var sort by saved("sort", TvSort.Name, { it.name }) { name -> TvSort.entries.firstOrNull { it.name == name } }
    var favorites by saved("favorites", emptyList<String>(), { it.joinToString("\n") }) { it.split('\n').filter(String::isNotEmpty) }
        private set
    private var order by saved("order", emptyList<String>(), { it.joinToString("\n") }) { it.split('\n').filter(String::isNotEmpty) }

    /** What's at the top left, and the user's own name and picture for there. */
    var brand by saved("brand", Brand.Android, { it.name }) { name -> Brand.entries.firstOrNull { it.name == name } }
    var brandName by saved("brand_name", "", { it }) { it }
    var brandPicture by saved("brand_picture", "", { it }) { it }

    /** Apps as their icons instead of their banners, and the shape those have. */
    var square by flag("square", false)
    var form by saved("icon_form", IconForm.Rounded, { it.name }) { name -> IconForm.entries.firstOrNull { it.name == name } }

    /** The widgets on the homescreen: [Playing], [Weather] or a Better Widget's key. */
    var showWidgets by flag("widgets", true)
    var widgets by saved("widget_list", listOf(Playing, Weather), { it.joinToString("\n") }) { it.split('\n').filter(String::isNotEmpty) }

    /** PastaPlayer was there before there was anything to allow. */
    var metPlayer by flag("met_player", false)

    var sounds by saved("menu_sounds", MenuSound.Soft, { it.name }) { name -> MenuSound.entries.firstOrNull { it.name == name } }
    var soundVolume by saved("menu_volume", 0.6f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 1f) }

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
        val form = form
        val now = withContext(Dispatchers.IO) { read(known, form) }
        fun List<TvApp>.looks() = map { Triple(it.key, it.updated, it.form) }
        if (apps?.looks() != now.looks()) apps = now
    }

    /** Every app made for TVs, and the ones for phones that someone put on here themselves. */
    private fun read(known: Map<String, TvApp>, form: IconForm): List<TvApp> {
        val pm = context.packageManager
        fun all(category: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), PackageManager.MATCH_ALL).map { it.activityInfo }.distinctBy { it.packageName }
        val forTv = all(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val mine = forTv.map { it.packageName }.toSet()
        val others = all(Intent.CATEGORY_LAUNCHER).filter { it.packageName !in mine && it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
        val names = Collator.getInstance()
        return (forTv.map { it to true } + others.map { it to false }).filter { it.first.packageName != context.packageName }.map { (info, tv) ->
            val updated = runCatching { pm.getPackageInfo(info.packageName, 0).lastUpdateTime }.getOrDefault(0)
            known[info.packageName]?.takeIf { it.updated == updated && it.form == form } ?: look(info, tv, updated, form)
        }.sortedWith { a, b -> names.compare(a.name, b.name) }
    }

    private fun look(info: ActivityInfo, tv: Boolean, updated: Long, form: IconForm): TvApp {
        val pm = context.packageManager
        val banner = if (tv) runCatching { (info.loadBanner(pm) ?: info.applicationInfo.loadBanner(pm))?.toBitmap(320, 180) }.getOrNull() else null
        val icon = runCatching { iconOf(info, banner, form) }.getOrNull()
        return TvApp(
            info.packageName, info.loadLabel(pm).toString(),
            Intent(Intent.ACTION_MAIN).addCategory(if (tv) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER).setClassName(info.packageName, info.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            banner?.asImageBitmap(), icon?.asImageBitmap(), form, (banner ?: icon)?.let { runCatching { lookAt(it).rainbow }.getOrNull() } ?: Float.MAX_VALUE, updated,
        )
    }

    /** Its icon, as sharp as there is one. Some apps for TVs only have a banner: that goes on a plate in its own colour. */
    private fun iconOf(info: ActivityInfo, banner: Bitmap?, form: IconForm): Bitmap {
        val pm = context.packageManager
        val id = info.iconResource
        if (id == 0 && banner != null) {
            val plate = createBitmap(IconPx, IconPx)
            Canvas(plate).apply {
                drawColor(banner[2, 2] or (0xFF shl 24))
                val high = IconPx * banner.height / banner.width
                drawBitmap(banner, null, Rect(0, (IconPx - high) / 2, IconPx, (IconPx + high) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            return iconIn(context, plate.toDrawable(context.resources), IconPx, Process.myUserHandle(), form)
        }
        val sharp = runCatching { ResourcesCompat.getDrawableForDensity(pm.getResourcesForApplication(info.packageName), id, DisplayMetrics.DENSITY_XXXHIGH, null) }.getOrNull()
        return iconIn(context, sharp ?: info.loadIcon(pm), IconPx, Process.myUserHandle(), form)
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
        const val Playing = "playing"
        const val Weather = "weather"

        /** More don't fit next to each other. */
        const val MostWidgets = 3
        private const val IconPx = 192

        // It only holds on to the application.
        @android.annotation.SuppressLint("StaticFieldLeak")
        private var one: TvState? = null
        fun of(context: Context): TvState = one ?: TvState(context.applicationContext).also { one = it }
    }
}

val Context.tv get() = TvState.of(this)
