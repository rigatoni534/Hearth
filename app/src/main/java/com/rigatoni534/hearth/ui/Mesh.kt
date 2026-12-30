package com.rigatoni534.hearth.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import kotlin.math.hypot

/**
 * Many lines and surfaces that are drawn in one go, in the order they're added. Drawn one by one, a few
 * hundred of them take longer than a frame. Only for one thread.
 */
class Mesh {
    // Older phones can't draw these on the graphics chip. There it's one by one after all.
    private val whole = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    private var spots = FloatArray(2_048)
    private var colors = IntArray(2_048)
    private var corners = ShortArray(4_096)
    private var n = 0
    private var m = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val path = Path()

    private fun spot(x: Float, y: Float, color: Int) {
        if (2 * n + 2 > spots.size) { spots = spots.copyOf(spots.size * 2); colors = colors.copyOf(colors.size * 2) }
        spots[2 * n] = x
        spots[2 * n + 1] = y
        colors[n++] = color
    }

    /** Fills what's between spots [a] and [b], and the ones [next] after them. */
    private fun fill(a: Int, b: Int, next: Int) {
        if (m + 6 > corners.size) corners = corners.copyOf(corners.size * 2)
        corners[m++] = a.toShort(); corners[m++] = b.toShort(); corners[m++] = (a + next).toShort()
        corners[m++] = b.toShort(); corners[m++] = (a + next).toShort(); corners[m++] = (b + next).toShort()
    }

    private fun makeRoom(canvas: Canvas, more: Int) { if (n + more > Short.MAX_VALUE) draw(canvas) }

    fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        if (!whole) {
            paint.color = color
            paint.strokeWidth = width
            canvas.drawLine(x1, y1, x2, y2, paint)
            return
        }
        makeRoom(canvas, 8)
        val long = hypot(x2 - x1, y2 - y1)
        val dx = if (long > 0) (x2 - x1) / long else 0f
        val dy = if (long > 0) (y2 - y1) / long else 1f
        // Its ends stick out a bit, and its sides fade over a pixel.
        val end = width * 0.4f
        val outer = width / 2 + 0.5f
        val inner = (width / 2 - 0.5f).coerceAtLeast(0f)
        val clear = color and 0xFFFFFF
        val a = n
        for (side in 0..1) {
            val x = if (side == 0) x1 - dx * end else x2 + dx * end
            val y = if (side == 0) y1 - dy * end else y2 + dy * end
            spot(x - dy * outer, y + dx * outer, clear)
            spot(x - dy * inner, y + dx * inner, color)
            spot(x + dy * inner, y - dx * inner, color)
            spot(x + dy * outer, y - dx * outer, clear)
        }
        for (i in 0..2) fill(a + i, a + i + 1, 4)
    }

    /** Fills everything from [top] down to [bottom], for the first [count] of [x]. */
    fun surface(canvas: Canvas, count: Int, x: FloatArray, top: FloatArray, bottom: FloatArray, color: Int) {
        if (!whole) {
            path.rewind()
            for (i in 0 until count) if (i == 0) path.moveTo(x[i], top[i]) else path.lineTo(x[i], top[i])
            for (i in count - 1 downTo 0) path.lineTo(x[i], bottom[i])
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
            return
        }
        makeRoom(canvas, 4 * count)
        val clear = color and 0xFFFFFF
        val a = n
        for (i in 0 until count) {
            val soft = minOf(0.5f, (bottom[i] - top[i]) / 2)
            spot(x[i], top[i] - soft, clear)
            spot(x[i], top[i] + soft, color)
            spot(x[i], bottom[i] - soft, color)
            spot(x[i], bottom[i] + soft, clear)
        }
        for (i in 0 until count - 1) for (row in 0..2) fill(a + 4 * i + row, a + 4 * i + row + 1, 4)
    }

    /** Draws what was added, and starts over. */
    fun draw(canvas: Canvas) {
        if (m > 0) {
            paint.color = android.graphics.Color.WHITE
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, 2 * n, spots, 0, null, 0, colors, 0, corners, 0, m, paint)
        }
        n = 0
        m = 0
    }
}
