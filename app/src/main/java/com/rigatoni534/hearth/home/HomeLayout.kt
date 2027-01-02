package com.rigatoni534.hearth.home

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.apps.AppStore
import com.rigatoni534.hearth.ui.isTablet
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** How the tray is sorted. */
enum class TraySort(val label: String) { Name("A–Z"), Color("Color"), Custom("Custom") }

/** Something on the homescreen: [w] by [h] cells of the grid, or one place in the dock, with its top left one at [x], [y] of [page]. */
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
    /** The dock is on every page. In there it's 0. */
    val page: Int = 0,
) {
    enum class Kind { App, Shortcut, Widget, Better }
    enum class Place { Grid, Dock }

    /** Whether it's an icon, which can go in the dock. */
    val isIcon get() = kind == Kind.App || kind == Kind.Shortcut

    fun touches(o: HomeItem) = place == o.place && page == o.page && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** What the user arranged: the homescreen's pages, the dock and the tray. Saved as soon as it changes. */
class HomeLayout(private val context: Context, private val scope: CoroutineScope) {
    private val file = AtomicFile(File(context.filesDir, "layout.json"))
    private val writer = Dispatchers.IO.limitedParallelism(1)

    var items by mutableStateOf<List<HomeItem>>(emptyList())
        private set
    var size by mutableStateOf(GridSize.usual(context.isTablet))
        private set
    val pages get() = items.pages

    /** The page that's in front. What's added goes there if there's room. */
    var shownPage = 0

    /** The last thing that was put on the homescreen, for its page to come to the front. */
    var added by mutableStateOf<HomeItem?>(null)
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

    /** How it was before the size was changed, so trying out a few leaves things where they were. */
    private var before: List<HomeItem>? = null

    init {
        load()
    }

    fun newId() = (items.maxOfOrNull { it.id } ?: 0L) + 1

    /** Where [item] would land if it's let go over [x], [y] of [place]: there, or as near to it as there's room. */
    fun spotFor(item: HomeItem, place: HomeItem.Place, x: Int, y: Int, page: Int = 0): HomeItem? {
        val dock = place == HomeItem.Place.Dock
        val w = if (dock) 1 else item.w.coerceAtMost(size.columns)
        val h = if (dock) 1 else item.h.coerceAtMost(size.rows)
        val wanted = item.copy(
            place = place, w = w, h = h, page = if (dock) 0 else page.coerceIn(0, pages),
            x = x.coerceIn(0, (if (dock) size.dock else size.columns) - w), y = y.coerceIn(0, (if (dock) 1 else size.rows) - h),
        )
        if (items.leaves(wanted) || swapFor(wanted) != null) return wanted
        return items.filter { it.id != item.id }.nearest(wanted, size)
    }

    /** The first place with room for [item]: on the page in front, one after it, one before it, or a new one. */
    fun roomFor(item: HomeItem): HomeItem? {
        val from = shownPage.coerceIn(0, pages - 1)
        val all = (from until pages) + (0 until from) + if (pages < MaxPages) listOf(pages) else emptyList()
        return all.firstNotNullOfOrNull { spotFor(item, HomeItem.Place.Grid, 0, 0, it) }
    }

    /** Puts [item] in the spot [spotFor] gave. An icon that's dropped on another trades places with it. Gives back the page it's on now, or null if its spot is taken. */
    fun place(item: HomeItem): Int? {
        val old = items.firstOrNull { it.id == item.id }
        val other = swapFor(item)
        if (other == null && !items.leaves(item)) return null
        val now = items.filter { it.id != item.id && it.id != other?.id } + item +
            listOfNotNull(if (old != null) other?.copy(place = old.place, x = old.x, y = old.y, page = old.page) else null)
        change(now)
        val placed = items.first { it.id == item.id }
        if (old == null) added = placed
        return placed.page
    }

    /** Gives something another size, if there's room. Call [save] when it's let go. */
    fun resize(to: HomeItem) {
        if (!size.fits(to) || !items.leaves(to)) return
        before = null
        items = items.map { if (it.id == to.id) to else it }
    }

    /** Gives the pages and the dock another size. What doesn't fit where it is moves over (see [fitTo]). */
    fun resizeGrid(to: GridSize) {
        if (to == size) return
        val from = before ?: items
        size = to
        items = from.fitTo(to)
        before = from
        save()
    }

    fun remove(id: Long) = change(items.filter { it.id != id })

    private fun change(to: List<HomeItem>) {
        before = null
        items = to.withoutEmptyPages()
        save()
    }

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
        order = order.filterNot { it in keys }
        change(items.filterNot { it.kind != HomeItem.Kind.Better && it.key in keys })
    }

    /** The first time, there's the Better Widget. The dock fills itself. */
    fun fillIfNew(apps: AppStore, pasta: Boolean) {
        if (!fresh || apps.apps.isEmpty()) return
        fresh = false
        items = listOfNotNull(better().takeIf { pasta && apps.ofPackage(BuildConfig.PASTAPLAYER) != null })
        save()
    }

    /** A new one of Hearth's own widgets: [BetterPasta] or [BetterWeather]. */
    fun better(which: String = BetterPasta) = HomeItem(
        newId(), HomeItem.Kind.Better, key = which,
        // The whole width of a phone. That's too much on a tablet.
        w = if (size.columns >= 8) size.columns / 2 else size.columns,
        h = (size.rows / if (which == BetterWeather) 3f else 2f).roundToInt(),
    )

    /** Back to how it was the first time. */
    fun startOver(apps: AppStore, pasta: Boolean) {
        before = null
        size = GridSize.usual(context.isTablet)
        items = emptyList()
        order = emptyList()
        sort = TraySort.Name
        fresh = true
        fillIfNew(apps, pasta)
    }

    fun save() {
        val json = JSONObject()
            .put("version", 3)
            .put("columns", size.columns).put("rows", size.rows).put("dock", size.dock)
            .put("sort", sort.name)
            .put("order", JSONArray(order))
            .put("search", searchWidgetId)
            .put("filled", !fresh)
            .put("items", JSONArray(items.map {
                JSONObject().put("id", it.id).put("kind", it.kind.name).put("key", it.key).put("place", it.place.name)
                    .put("page", it.page).put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h).put("widget", it.widget).put("label", it.label)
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
                    o.optInt("page"),
                )
            }
            // Before it could be changed, it was the usual one.
            size = GridSize(json.optInt("columns", size.columns).coerceIn(1, 20), json.optInt("rows", size.rows).coerceIn(1, 20), json.optInt("dock", size.dock).coerceIn(1, 20))
            // Before there was a dock, the bottom row was in its place.
            items = (if (json.optInt("version") >= 2) read else read.map { if (it.isIcon && it.y == 5) it.copy(place = HomeItem.Place.Dock, y = 0) else it }).fitTo(size)
        } catch (e: Exception) {
            // Start over, but keep what was there.
            Log.w("Hearth", "The layout couldn't be read", e)
            file.baseFile.renameTo(File(context.filesDir, "layout.broken.json"))
        }
    }

    companion object {
        const val MaxPages = 9
        const val BetterPasta = "pastaplayer"
        const val BetterWeather = "weather"
    }
}
