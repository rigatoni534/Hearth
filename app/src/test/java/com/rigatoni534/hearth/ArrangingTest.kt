package com.rigatoni534.hearth

import com.rigatoni534.hearth.home.GridSize
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeItem.Kind
import com.rigatoni534.hearth.home.HomeItem.Place
import com.rigatoni534.hearth.home.fitTo
import com.rigatoni534.hearth.home.nearest
import com.rigatoni534.hearth.home.pages
import com.rigatoni534.hearth.home.withoutEmptyPages
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrangingTest {
    private fun app(id: Long, x: Int, y: Int, page: Int = 0) = HomeItem(id, Kind.App, x, y, page = page)
    private fun widget(id: Long, x: Int, y: Int, w: Int, h: Int, page: Int = 0) = HomeItem(id, Kind.Widget, x, y, w, h, page = page)
    private fun docked(id: Long, x: Int) = HomeItem(id, Kind.App, x, place = Place.Dock)

    private fun check(items: List<HomeItem>, size: GridSize) {
        for (a in items) {
            assertTrue("$a isn't inside $size", size.fits(a))
            for (b in items) assertTrue("$a is on top of $b", a.id == b.id || !a.touches(b))
        }
        val used = items.filter { it.place == Place.Grid }.map { it.page }.toSet() + 0
        assertEquals((0 until items.pages).toSet(), used)
    }

    @Test
    fun whatFitsStaysWhereItIs() {
        val items = listOf(widget(1, 0, 0, 4, 3), app(2, 3, 5), docked(3, 4), app(4, 1, 1, page = 1))
        assertEquals(items, items.fitTo(GridSize.Phone))
        assertEquals(items, items.fitTo(GridSize.Tablet))
    }

    @Test
    fun smallerGridMovesTheRest() {
        val full = (0 until 24).map { app(it + 1L, it % 4, it / 4) }
        val to = GridSize(3, 6, 5)
        val now = full.fitTo(to)
        check(now, to)
        assertEquals(24, now.size)
        assertEquals(2, now.pages)
        // The ones in the columns that are still there didn't move.
        for (item in full.filter { it.x < 3 }) assertTrue(item in now)
    }

    @Test
    fun wideWidgetsGetNarrower() {
        val now = listOf(widget(1, 0, 0, 4, 3)).fitTo(GridSize(3, 6, 5)).single()
        assertEquals(widget(1, 0, 0, 3, 3), now)
    }

    @Test
    fun smallerDockGoesToTheGrid() {
        val to = GridSize(4, 6, 3)
        val now = (0 until 5).map { docked(it + 1L, it) }.fitTo(to)
        check(now, to)
        assertEquals(3, now.count { it.place == Place.Dock })
        assertEquals(2, now.count { it.place == Place.Grid })
    }

    @Test
    fun nothingIsEverLost() {
        val random = Random(1)
        repeat(300) {
            var items = emptyList<HomeItem>()
            var size = GridSize(random.nextInt(3, 13), random.nextInt(4, 10), random.nextInt(3, 11))
            repeat(random.nextInt(1, 60)) { i ->
                val dock = random.nextInt(5) == 0
                val item = if (dock) docked(i + 1L, 0) else widget(i + 1L, 0, 0, random.nextInt(1, size.columns + 1), random.nextInt(1, size.rows + 1), random.nextInt(3))
                items.nearest(item, size)?.let { items = items + it }
            }
            items = items.withoutEmptyPages()
            repeat(4) {
                size = GridSize(random.nextInt(3, 13), random.nextInt(4, 10), random.nextInt(3, 11))
                val now = items.fitTo(size)
                check(now, size)
                assertEquals(items.map { it.id }, now.map { it.id })
                items = now
            }
        }
    }

    @Test
    fun emptyPagesGoExceptTheFirst() {
        val now = listOf(app(1, 0, 0, page = 2), app(2, 0, 0, page = 4), docked(3, 0)).withoutEmptyPages()
        assertEquals(listOf(1, 2, 0), now.map { it.page })
        assertEquals(3, now.pages)
        assertEquals(1, emptyList<HomeItem>().pages)
    }

    @Test
    fun nearestSpotIsOnItsOwnPage() {
        val full = (0 until 24).map { app(it + 1L, it % 4, it / 4) }
        assertNull(full.nearest(app(99, 0, 0), GridSize.Phone))
        assertEquals(app(99, 2, 2, page = 1), full.nearest(app(99, 2, 2, page = 1), GridSize.Phone))
        assertEquals(app(99, 1, 2), (full - full[9]).nearest(app(99, 0, 0), GridSize.Phone))
    }
}
