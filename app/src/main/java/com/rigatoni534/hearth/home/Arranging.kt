package com.rigatoni534.hearth.home

import com.rigatoni534.hearth.home.HomeItem.Place

/** How many places there are: [columns] by [rows] on each page, and [dock] next to each other in the dock. */
data class GridSize(val columns: Int, val rows: Int, val dock: Int) {
    fun fits(item: HomeItem) = item.x >= 0 && item.y >= 0 && item.page >= 0 &&
        if (item.place == Place.Dock) item.x + item.w <= dock && item.y + item.h <= 1 else item.x + item.w <= columns && item.y + item.h <= rows

    companion object {
        val Phone = GridSize(4, 6, 5)
        val Tablet = GridSize(8, 6, 7)
        fun usual(tablet: Boolean) = if (tablet) Tablet else Phone

        /** What can be picked. */
        fun columns(tablet: Boolean) = if (tablet) 4..12 else 3..7
        val rows = 4..9
        fun dock(tablet: Boolean) = if (tablet) 4..10 else 3..7
    }
}

/** How many pages these take. There's always a first one. */
val List<HomeItem>.pages get() = (filter { it.place == Place.Grid }.maxOfOrNull { it.page } ?: 0) + 1

/** Whether nothing else has [item]'s place. */
fun List<HomeItem>.leaves(item: HomeItem) = none { it.id != item.id && it.touches(item) }

/** The free spot for [item] that's nearest to where it is, on its own page or in the dock. */
fun List<HomeItem>.nearest(item: HomeItem, size: GridSize): HomeItem? {
    val columns = if (item.place == Place.Dock) size.dock else size.columns
    val rows = if (item.place == Place.Dock) 1 else size.rows
    val near = filter { it.place == item.place && it.page == item.page }
    return (0..rows - item.h).flatMap { r -> (0..columns - item.w).map { c -> item.copy(x = c, y = r) } }
        .filter(near::leaves).minByOrNull { (it.x - item.x) * (it.x - item.x) + (it.y - item.y) * (it.y - item.y) }
}

/** The pages that are left when the ones with nothing on them go, except for the ones in [stay]. */
fun List<HomeItem>.usedPages(stay: Set<Int>): List<Int> = (filter { it.place == Place.Grid }.map { it.page } + stay).distinct().sorted()

/** Takes out the pages with nothing on them, except for the ones in [stay]: the first can be left empty to see the wallpaper. */
fun List<HomeItem>.withoutEmptyPages(stay: Set<Int> = setOf(0)): List<HomeItem> {
    val used = usedPages(stay)
    if (used.last() == used.lastIndex) return this
    return map { if (it.place == Place.Grid) it.copy(page = used.indexOf(it.page)) else it }
}

/**
 * The same things on a grid of [size]. What still fits stays where it is. The rest goes to the nearest
 * free spot on its page, or else to the first page after it with room. Nothing's ever left out. On [free]
 * pages there's no grid to fit.
 */
fun List<HomeItem>.fitTo(size: GridSize, stay: Set<Int> = setOf(0), free: Set<Int> = emptySet()): List<HomeItem> {
    val placed = ArrayList<HomeItem>()
    val rest = ArrayList<HomeItem>()
    for (item in this) {
        val now = if (item.place == Place.Dock) item else item.copy(w = item.w.coerceIn(1, size.columns), h = item.h.coerceIn(1, size.rows))
        when {
            item.place == Place.Grid && item.page in free -> placed += now.copy(x = now.x.coerceIn(0, size.columns - now.w), y = now.y.coerceIn(0, size.rows - now.h))
            size.fits(now) && placed.leaves(now) -> placed += now
            else -> rest += now
        }
    }
    // The big ones first: small ones fit in anywhere.
    for (item in rest.sortedByDescending { it.w * it.h }) {
        val inDock = if (item.place == Place.Dock) placed.nearest(item, size) else null
        placed += inDock ?: run {
            val start = if (item.place == Place.Dock) item.copy(place = Place.Grid, page = 0, y = size.rows - 1) else item
            generateSequence(start.page.coerceAtLeast(0)) { it + 1 }.firstNotNullOf { placed.nearest(start.copy(page = it), size) }
        }
    }
    val now = placed.associateBy { it.id }
    return mapNotNull { now[it.id] }.withoutEmptyPages(stay)
}
