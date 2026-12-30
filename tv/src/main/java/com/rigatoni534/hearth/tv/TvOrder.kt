package com.rigatoni534.hearth.tv

/** The same list, with the one at [from] taken to [to]. */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Sorted the way [order] says. What's not in there yet comes last, as it was. */
internal fun <T> List<T>.inOrder(order: List<String>, key: (T) -> String): List<T> {
    val place = order.withIndex().associate { (i, k) -> k to i }
    return sortedBy { place[key(it)] ?: Int.MAX_VALUE }
}

/** Where the arrows take the one at [at] in a grid of [n] that's [columns] wide. The same place if there's nothing there. */
internal fun step(at: Int, n: Int, columns: Int, right: Int, down: Int): Int {
    val column = at % columns + right
    if (column !in 0 until columns) return at
    val to = at + right + down * columns
    return when {
        to < 0 -> at
        to < n -> to
        // The last row can be shorter: down goes to its end.
        down > 0 && at / columns < (n - 1) / columns -> n - 1
        else -> at
    }
}
