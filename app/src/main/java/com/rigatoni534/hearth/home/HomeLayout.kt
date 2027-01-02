package com.rigatoni534.hearth.home

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.better.Protocol
import com.rigatoni534.hearth.apps.AppStore
import com.rigatoni534.hearth.ui.isTablet
import com.rigatoni534.hearth.weather.WeatherWidgets
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** How the tray is sorted. */
enum class TraySort(val label: String) { Name("A–Z"), Color("Color"), Custom("Custom") }

/** A place on a page without a grid, in parts of the room there is. */
data class Spot(val left: Float, val top: Float, val width: Float, val height: Float)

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
    /** Where it is on a freeform page. Null is where it'd be on the grid. [x] and [y] are about the same place. */
    val at: Spot? = null,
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

    /** The pages the user made. They stay, also with nothing on them. */
    var kept by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** The pages without a grid: things can be anywhere, also on top of each other. */
    var free by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** The page the home button goes to. It can be empty too, to see the wallpaper. */
    var start by mutableIntStateOf(0)
        private set
    val pages get() = maxOf(items.pages, (kept.maxOrNull() ?: 0) + 1, start + 1)
    private val staying get() = kept + start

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
        shownPage = start
    }

    fun newId() = (items.maxOfOrNull { it.id } ?: 0L) + 1

    /** Where [item] would land if it's let go over [x], [y] of [place]: there, or as near to it as there's room. */
    fun spotFor(item: HomeItem, place: HomeItem.Place, x: Int, y: Int, page: Int = 0): HomeItem? {
        val dock = place == HomeItem.Place.Dock
        if (!dock && page in free && item.at != null) return item.copy(place = place, page = page)
        val w = if (dock) 1 else item.w.coerceAtMost(size.columns)
        val h = if (dock) 1 else item.h.coerceAtMost(size.rows)
        val wanted = item.copy(
            place = place, w = w, h = h, page = if (dock) 0 else page.coerceIn(0, pages),
            at = null, x = x.coerceIn(0, (if (dock) size.dock else size.columns) - w), y = y.coerceIn(0, (if (dock) 1 else size.rows) - h),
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
        val loose = isFree(item)
        val other = if (loose) null else swapFor(item)
        if (!loose && other == null && !items.leaves(item)) return null
        val now = items.filter { it.id != item.id && it.id != other?.id } + item +
            listOfNotNull(if (old != null) other?.copy(place = old.place, x = old.x, y = old.y, page = old.page, at = old.at) else null)
        change(now)
        val placed = items.first { it.id == item.id }
        if (old == null) added = placed
        return placed.page
    }

    /** Gives something another size, if there's room. Call [save] when it's let go. */
    fun resize(to: HomeItem) {
        if (!isFree(to) && (!size.fits(to) || !items.leaves(to))) return
        before = null
        items = items.map { if (it.id == to.id) to else it }
    }

    /** Gives the pages and the dock another size. What doesn't fit where it is moves over (see [fitTo]). */
    fun resizeGrid(to: GridSize) {
        if (to == size) return
        val from = before ?: items
        size = to
        items = from.fitTo(to, staying, free)
        before = from
        save()
    }

    fun remove(id: Long) = change(items.filter { it.id != id })

    private fun change(to: List<HomeItem>) {
        items = to
        renumber(to.usedPages(staying))
    }

    // ---- Pages ----

    fun isFree(item: HomeItem) = item.place == HomeItem.Place.Grid && item.page in free

    /** A new page at the end, that stays until the user removes it. Gives back its number, or null when there are enough. */
    fun addPage(): Int? {
        val new = pages
        if (new >= MaxPages) return null
        before = null
        kept = kept + new
        save()
        return new
    }

    /** Whether [page] stays when there's nothing on it. */
    fun keep(page: Int, on: Boolean) {
        kept = if (on) kept + page else kept - page
        change(items)
    }

    /** Makes [page] the one the home button goes to. */
    fun startAt(page: Int) {
        start = page
        change(items)
    }

    /** With or without a grid. Going back to one, everything takes the nearest place. */
    fun setFree(page: Int, on: Boolean) {
        before = null
        if (on) {
            free = free + page
            return save()
        }
        free = free - page
        items = items.map {
            val at = it.at
            if (it.page != page || it.place != HomeItem.Place.Grid || at == null) it else {
                val w = (at.width * size.columns).roundToInt().coerceIn(1, size.columns)
                val h = (at.height * size.rows).roundToInt().coerceIn(1, size.rows)
                it.copy(
                    at = null, w = w, h = h,
                    x = (at.left * size.columns).roundToInt().coerceIn(0, size.columns - w), y = (at.top * size.rows).roundToInt().coerceIn(0, size.rows - h),
                )
            }
        }.fitTo(size, staying, free)
        save()
    }

    /** Puts page [from] where [to] is. The ones in between move over. */
    fun movePage(from: Int, to: Int) = renumber((0 until pages).toMutableList().apply { add(to, removeAt(from)) })

    /** Takes [page] away with everything that's still on it. */
    fun removePage(page: Int) {
        if (pages == 1) return
        items = items.filterNot { it.place == HomeItem.Place.Grid && it.page == page }
        if (start == page) start = if (page == 0) 1 else 0
        renumber((0 until pages).filter { it != page })
    }

    /** The pages that are left, by the numbers they had, in the order they have now. */
    private fun renumber(now: List<Int>) {
        before = null
        if (now.withIndex().any { (i, page) -> i != page }) items = items.map { if (it.place == HomeItem.Place.Grid) it.copy(page = now.indexOf(it.page)) else it }
        fun Set<Int>.moved() = map(now::indexOf).filter { it >= 0 }.toSet()
        kept = kept.moved()
        free = free.moved()
        start = now.indexOf(start).coerceAtLeast(0)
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

    /** The first time, there's the weather. The dock fills itself, and the rest is up to the user. */
    fun fillIfNew(apps: AppStore) {
        if (!fresh || apps.apps.isEmpty()) return
        fresh = false
        items = listOf(better())
        save()
    }

    /** A new one of Hearth's own widgets (see WeatherWidgets). */
    fun better(which: String = BetterWeather) = HomeItem(
        newId(), HomeItem.Kind.Better, key = which,
        // The whole width of a phone. That's too much on a tablet.
        w = (if (size.columns >= 8) size.columns / 2 else size.columns).let { if (WeatherWidgets.of(which)?.wide != false) it else (it + 1) / 2 },
        h = (size.rows * (WeatherWidgets.of(which)?.tall ?: 4) / 12f).roundToInt().coerceAtLeast(1),
    )

    /** Back to how it was the first time. */
    fun startOver(apps: AppStore) {
        before = null
        size = GridSize.usual(context.isTablet)
        items = emptyList()
        kept = emptySet()
        free = emptySet()
        start = 0
        order = emptyList()
        sort = TraySort.Name
        fresh = true
        fillIfNew(apps)
    }

    fun save() {
        val json = JSONObject()
            .put("version", 3)
            .put("columns", size.columns).put("rows", size.rows).put("dock", size.dock)
            .put("sort", sort.name)
            .put("order", JSONArray(order))
            .put("search", searchWidgetId)
            .put("filled", !fresh)
            .put("start", start).put("kept", JSONArray(kept)).put("free", JSONArray(free))
            .put("items", JSONArray(items.map {
                JSONObject().put("id", it.id).put("kind", it.kind.name).put("key", it.key).put("place", it.place.name)
                    .put("page", it.page).put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h).put("widget", it.widget).put("label", it.label)
                    .apply { it.at?.let { at -> put("at", JSONArray(listOf(at.left, at.top, at.width, at.height).map(Float::toDouble))) } }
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
                    o.getLong("id"), kind, o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"), o.optString("key").let { if (it in OldPasta && kind == HomeItem.Kind.Better) "${BuildConfig.PASTAPLAYER}/${Protocol.PlayerId}" else it },
                    HomeItem.Place.entries.firstOrNull { it.name == o.optString("place") } ?: HomeItem.Place.Grid, o.optInt("widget"), o.optString("label"),
                    o.optInt("page"),
                    o.optJSONArray("at")?.takeIf { it.length() == 4 }?.let { a -> List(4) { a.getDouble(it).toFloat() } }?.let { (l, t, w, h) -> Spot(l, t, w, h) },
                )
            }
            // Before it could be changed, it was the usual one.
            size = GridSize(json.optInt("columns", size.columns).coerceIn(1, 20), json.optInt("rows", size.rows).coerceIn(1, 20), json.optInt("dock", size.dock).coerceIn(1, 20))
            fun pagesIn(key: String) = json.optJSONArray(key)?.let { a -> List(a.length()) { a.getInt(it) } }.orEmpty().filter { it in 0 until MaxPages }.toSet()
            kept = pagesIn("kept")
            free = pagesIn("free")
            start = json.optInt("start").coerceIn(0, MaxPages - 1)
            // Before there was a dock, the bottom row was in its place.
            items = (if (json.optInt("version") >= 2) read else read.map { if (it.isIcon && it.y == 5) it.copy(place = HomeItem.Place.Dock, y = 0) else it }).fitTo(size, staying, free)
        } catch (e: Exception) {
            // Start over, but keep what was there.
            Log.w("Hearth", "The layout couldn't be read", e)
            file.baseFile.renameTo(File(context.filesDir, "layout.broken.json"))
        }
    }

    companion object {
        const val MaxPages = 9
        const val BetterWeather = "weather"

        /** What PastaPlayer's widget was called before any app could have one. In the first Hearth it was the only one, and had no name. */
        private val OldPasta = setOf("pastaplayer", "")
    }
}
