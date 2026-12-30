package com.rigatoni534.hearth.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class TvOrderTest {
    @Test
    fun movesOne() {
        val all = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), all.moved(0, 2))
        assertEquals(listOf("d", "a", "b", "c"), all.moved(3, 0))
        assertEquals(all, all.moved(1, 9))
    }

    @Test
    fun newAppsComeLast() {
        assertEquals(listOf("c", "a", "new", "newer"), listOf("a", "new", "c", "newer").inOrder(listOf("c", "gone", "a")) { it })
    }

    @Test
    fun arrowsStayInTheGrid() {
        // Two rows of five, and two in the third.
        assertEquals(1, step(0, 12, 5, 1, 0))
        assertEquals(0, step(0, 12, 5, -1, 0))
        assertEquals(4, step(4, 12, 5, 1, 0))
        assertEquals(6, step(1, 12, 5, 0, 1))
        assertEquals(11, step(9, 12, 5, 0, 1))
        assertEquals(10, step(10, 12, 5, 0, 1))
        assertEquals(11, step(11, 12, 5, 1, 0))
        assertEquals(2, step(2, 12, 5, 0, -1))
    }
}
