package com.rigatoni534.hearth.home

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.apps.AppStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** How the tray is sorted. */
enum class TraySort(val label: String) { Name("A–Z"), Color("Color"), Custom("Custom") }

/** Something on the homescreen: [w] by [h] cells of the grid, or one place in the dock, with its top left one at [x], [y]. */
data class HomeItem(
    val id: Long,
    val kind: Kind,
    val x: Int = 0,
    val y: Int = 0,
    val w: Int = 1,
    val h: Int = 1,
    /** The app, shortcut or widget (see AppEntry.keyOf), or which Better Widget. */
    val key: String = "",
    val place: Place = Place.Grid,
    /** Android's number for a widget. */
    val widget: Int = 0,
    /** A shortcut's or widget's name. */
    val label: String = "",
) {
    enum class Kind { App, Shortcut, Widget, Better }
    enum class Place { Grid, Dock }

    /** Whether it's an icon, which can go in the dock. */
    val isIcon get() = kind == Kind.App || kind == Kind.Shortcut

    fun touches(o: HomeItem) = place == o.place && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** What the user arranged: the homescreen's grid, the dock and the tray. Saved as soon as it changes. */
class HomeLayout(private val context: Context, private val scope: CoroutineScope) {
    private val file = AtomicFile(File(context.filesDir, "layout.json"))
    private val writer = Dispatchers.IO.limitedParallelism(1)

    var items by mutableStateOf<List<HomeItem>>(emptyList())
        private set
    var sort by mutableStateOf(TraySort.Name)
        private set

    /** The tray's own order. Apps that aren't in it yet come after the ones that are, by name. */
    var order by mutableStateOf<List<String>>(emptyList())
        private set

    /** The browser's search widget, or 0. */
    var searchWidgetId = 0
        private set
    private var fresh = true

    init {
        load()
    }

    fun newId() = (items.maxOfOrNull { it.id } ?: 0L) + 1

    /** Where [item] would land if it's let go over [x], [y] of [place]: there, or as near to it as there's room. */
    fun spotFor(item: HomeItem, place: HomeItem.Place, x: Int, y: Int): HomeItem? {
        val columns = if (place == HomeItem.Place.Dock) DockColumns else Columns
        val rows = if (place == HomeItem.Place.Dock) 1 else Rows
        val wanted = item.copy(place = place, x = x.coerceIn(0, columns - item.w), y = y.coerceIn(0, rows - item.h))
        if (isFree(wanted) || swapFor(wanted) != null) return wanted
        val spots = (0..rows - item.h).flatMap { r -> (0..columns - item.w).map { c -> wanted.copy(x = c, y = r) } }
        return spots.filter(::isFree).minByOrNull { (it.x - wanted.x) * (it.x - wanted.x) + (it.y - wanted.y) * (it.y - wanted.y) }
    }

    /** The first place on the grid with room for [item]. */
    fun roomFor(item: HomeItem) = spotFor(item, HomeItem.Place.Grid, 0, 0)

    /** Puts [item] in the spot [spotFor] gave. An icon that's dropped on another trades places with it. */
    fun place(item: HomeItem): Boolean {
        val before = items.firstOrNull { it.id == item.id }
        val other = swapFor(item)
        if (other == null && !isFree(item)) return false
        items = items.filter { it.id != item.id && it.id != other?.id } + item +
            listOfNotNull(if (before != null) other?.copy(place = before.place, x = before.x, y = before.y) else null)
        save()
        return true
    }

    /** Gives something another size, if there's room. Call [save] when it's let go. */
    fun resize(to: HomeItem) {
        if (to.x < 0 || to.y < 0 || to.x + to.w > Columns || to.y + to.h > Rows || !isFree(to)) return
        items = items.map { if (it.id == to.id) to else it }
    }

    fun remove(id: Long) {
        items = items.filter { it.id != id }
        save()
    }

    private fun isFree(item: HomeItem) = items.none { it.id != item.id && it.touches(item) }

    private fun swapFor(item: HomeItem): HomeItem? {
        if (!item.isIcon || items.none { it.id == item.id }) return null
        return items.firstOrNull { it.id != item.id && it.isIcon && it.touches(item) }
    }

    fun sortBy(by: TraySort) {
        sort = by
        save()
    }

    /** Moves an app in the tray's own order. [now] is that order as it's shown. Call [save] when it's let go. */
    fun moveInTray(now: List<String>, from: Int, to: Int) {
        order = now.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun setSearchWidget(id: Int) {
        searchWidgetId = id
        save()
    }

    /** The keys of everything that comes from another app. */
    fun appKeys(): Set<String> = (items.filter { it.kind != HomeItem.Kind.Better }.map { it.key } + order).toSet()

    /** The apps of these are gone. */
    fun forget(keys: Set<String>) {
        if (keys.isEmpty()) return
        items = items.filterNot { it.kind != HomeItem.Kind.Better && it.key in keys }
        order = order.filterNot { it in keys }
        save()
    }

    /** The first time, there's the Better Widget. The dock fills itself. */
    fun fillIfNew(apps: AppStore) {
        if (!fresh || apps.apps.isEmpty()) return
        fresh = false
        items = listOfNotNull(better().takeIf { apps.ofPackage(BuildConfig.PASTAPLAYER) != null })
        save()
    }

    /** A new one of Hearth's own widgets: [BetterPasta] or [BetterWeather]. */
    fun better(which: String = BetterPasta) = HomeItem(newId(), HomeItem.Kind.Better, w = Columns, h = if (which == BetterWeather) 2 else 3, key = which)

    /** Back to how it was the first time. */
    fun startOver(apps: AppStore) {
        items = emptyList()
        order = emptyList()
        sort = TraySort.Name
        fresh = true
        fillIfNew(apps)
    }

    fun save() {
        val json = JSONObject()
            .put("version", 2)
            .put("sort", sort.name)
            .put("order", JSONArray(order))
            .put("search", searchWidgetId)
            .put("filled", !fresh)
            .put("items", JSONArray(items.map {
                JSONObject().put("id", it.id).put("kind", it.kind.name).put("key", it.key).put("place", it.place.name)
                    .put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h).put("widget", it.widget).put("label", it.label)
            }))
            .toString()
        scope.launch(writer) {
            runCatching {
                val out = file.startWrite()
                try {
                    out.write(json.toByteArray())
                    file.finishWrite(out)
                } catch (e: java.io.IOException) {
                    file.failWrite(out)
                    throw e
                }
            }.onFailure { Log.w("Hearth", "The layout couldn't be saved", it) }
        }
    }

    private fun load() {
        if (!file.baseFile.exists()) return
        try {
            val json = JSONObject(String(file.readFully()))
            sort = TraySort.entries.firstOrNull { it.name == json.optString("sort") } ?: TraySort.Name
            order = json.optJSONArray("order")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty().distinct()
            searchWidgetId = json.optInt("search")
            fresh = !json.optBoolean("filled")
            val saved = json.getJSONArray("items")
            val read = (0 until saved.length()).mapNotNull { i ->
                val o = saved.getJSONObject(i)
                // Something a newer Hearth put there.
                val kind = HomeItem.Kind.entries.firstOrNull { it.name == o.getString("kind") } ?: return@mapNotNull null
                HomeItem(
                    o.getLong("id"), kind, o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"), o.optString("key"),
                    HomeItem.Place.entries.firstOrNull { it.name == o.optString("place") } ?: HomeItem.Place.Grid, o.optInt("widget"), o.optString("label"),
                )
            }
            // Before there was a dock, the bottom row was in its place.
            items = if (json.optInt("version") >= 2) read
            else read.map { if (it.isIcon && it.y == Rows - 1) it.copy(place = HomeItem.Place.Dock, y = 0) else it }
        } catch (e: Exception) {
            // Start over, but keep what was there.
            Log.w("Hearth", "The layout couldn't be read", e)
            file.baseFile.renameTo(File(context.filesDir, "layout.broken.json"))
        }
    }

    companion object {
        const val Columns = 4
        const val Rows = 6
        const val DockColumns = 5
        const val BetterPasta = "pastaplayer"
        const val BetterWeather = "weather"
    }
}
