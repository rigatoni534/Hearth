package com.rigatoni534.hearth.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** [icon] as a circle of [px] across, whatever shape this phone gives its icons, with the badge of [user]'s profile. */
fun roundIcon(context: Context, icon: Drawable, px: Int, user: UserHandle): Bitmap {
    val round = if (icon is AdaptiveIconDrawable) cut(layers(icon, px), RectF(0f, 0f, px.toFloat(), px.toFloat()), px) else roundOff(icon, px)
    if (user == Process.myUserHandle()) return round
    return context.packageManager.getUserBadgedIcon(round.toDrawable(context.resources), user).toBitmap(px, px)
}

/** An adaptive icon before it gets its shape. Its layers are half as big again as what's seen of them. */
private fun layers(icon: AdaptiveIconDrawable, px: Int): Bitmap {
    val bitmap = createBitmap(px, px)
    val canvas = Canvas(bitmap)
    val more = (px * AdaptiveIconDrawable.getExtraInsetFraction()).toInt()
    for (layer in listOfNotNull(icon.background, icon.foreground)) {
        layer.setBounds(-more, -more, px + more, px + more)
        layer.draw(canvas)
    }
    return bitmap
}

/** An icon from before those. If it fills a circle it's cut to one, and otherwise it goes on one. */
private fun roundOff(icon: Drawable, px: Int): Bitmap {
    val plain = icon.toBitmap(px, px, Bitmap.Config.ARGB_8888)
    val seen = seenPart(plain) ?: return plain
    val middle = min(seen.width(), seen.height()) / 2f
    val square = RectF(seen.centerX() - middle, seen.centerY() - middle, seen.centerX() + middle, seen.centerY() + middle)
    val filled = (0 until 48).count { i ->
        val a = i / 48.0 * 2 * Math.PI
        val x = (square.centerX() + cos(a) * middle * 0.92).toInt().coerceIn(0, px - 1)
        val y = (square.centerY() + sin(a) * middle * 0.92).toInt().coerceIn(0, px - 1)
        Color.alpha(plain.getPixel(x, y)) > 200
    }
    if (filled >= 45) return cut(plain, square, px)
    val bitmap = createBitmap(px, px)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // White, unless that's what the icon is.
    paint.color = if (lookAt(plain).rainbow in 500f..520f) 0xFF2B2E36.toInt() else Color.WHITE
    canvas.drawCircle(px / 2f, px / 2f, px / 2f, paint)
    paint.color = Color.BLACK
    // Its corners just stay inside.
    val scale = px * 0.62f / maxOf(seen.width(), seen.height())
    canvas.drawBitmap(plain, Matrix().apply {
        setTranslate(-seen.centerX(), -seen.centerY())
        postScale(scale, scale)
        postTranslate(px / 2f, px / 2f)
    }, paint)
    return bitmap
}

/** What's inside of [part] as a circle of [px] across. */
private fun cut(from: Bitmap, part: RectF, px: Int): Bitmap {
    val bitmap = createBitmap(px, px)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.shader = BitmapShader(from, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply { setRectToRect(part, RectF(0f, 0f, px.toFloat(), px.toFloat()), Matrix.ScaleToFit.FILL) })
    }
    Canvas(bitmap).drawCircle(px / 2f, px / 2f, px / 2f, paint)
    return bitmap
}

/** Where the icon is, without the empty room and the shadow around it. */
private fun seenPart(bitmap: Bitmap): RectF? {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    var left = w
    var top = h
    var right = -1
    var bottom = -1
    for (y in 0 until h) for (x in 0 until w) if (Color.alpha(pixels[y * w + x]) > 128) {
        if (x < left) left = x
        if (x > right) right = x
        if (y < top) top = y
        if (y > bottom) bottom = y
    }
    return if (right < left) null else RectF(left.toFloat(), top.toFloat(), right + 1f, bottom + 1f)
}
