package com.rigatoni534.hearth.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import kotlin.math.min

/** [icon] in the shape of [form] and [px] across, with the badge of [user]'s profile. */
fun iconIn(context: Context, icon: Drawable, px: Int, user: UserHandle, form: IconForm): Bitmap {
    val shaped = when {
        form == IconForm.True -> if (icon is AdaptiveIconDrawable) layers(icon, px) else icon.toBitmap(px, px, Bitmap.Config.ARGB_8888)
        icon is AdaptiveIconDrawable -> cut(layers(icon, px), whole(px), px, form)
        else -> cutOld(icon, px, form)
    }
    return badged(context, shaped, px, user)
}

internal fun badged(context: Context, icon: Bitmap, px: Int, user: UserHandle): Bitmap =
    if (user == Process.myUserHandle()) icon else context.packageManager.getUserBadgedIcon(icon.toDrawable(context.resources), user).toBitmap(px, px)

private fun whole(px: Int) = RectF(0f, 0f, px.toFloat(), px.toFloat())

/** An adaptive icon before it gets its shape. */
internal fun layers(icon: AdaptiveIconDrawable, px: Int): Bitmap = layer(px, icon.background, icon.foreground)

/** These layers of an adaptive icon. They're half as big again as what's seen of them. */
internal fun layer(px: Int, vararg of: Drawable?): Bitmap {
    val bitmap = createBitmap(px, px)
    val canvas = Canvas(bitmap)
    val more = (px * AdaptiveIconDrawable.getExtraInsetFraction()).toInt()
    for (one in of) {
        one?.setBounds(-more, -more, px + more, px + more)
        one?.draw(canvas)
    }
    return bitmap
}

/** An icon from before those. If it fills the shape it's cut to it, and otherwise it goes on one. */
private fun cutOld(icon: Drawable, px: Int, form: IconForm): Bitmap {
    val plain = icon.toBitmap(px, px, Bitmap.Config.ARGB_8888)
    val seen = seenPart(plain) ?: return plain
    val square = middleOf(seen)
    if (fills(plain, square, form)) return cut(plain, square, px, form)
    val bitmap = createBitmap(px, px)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // White, unless that's what the icon is.
    paint.color = if (lookAt(plain).rainbow in 500f..520f) 0xFF2B2E36.toInt() else Color.WHITE
    form.path(px.toFloat())?.let { canvas.drawPath(it, paint) }
    canvas.drawBitmap(inMiddle(plain, seen, px, 0.62f), 0f, 0f, null)
    return bitmap
}

/** [seen] of [icon], with its longest side [share] of [px], in the middle. */
internal fun inMiddle(icon: Bitmap, seen: RectF, px: Int, share: Float): Bitmap {
    val bitmap = createBitmap(px, px)
    val scale = px * share / maxOf(seen.width(), seen.height())
    Canvas(bitmap).drawBitmap(icon, Matrix().apply {
        setTranslate(-seen.centerX(), -seen.centerY())
        postScale(scale, scale)
        postTranslate(px / 2f, px / 2f)
    }, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return bitmap
}

/** The biggest square in the middle of [seen]. */
internal fun middleOf(seen: RectF): RectF {
    val half = min(seen.width(), seen.height()) / 2f
    return RectF(seen.centerX() - half, seen.centerY() - half, seen.centerX() + half, seen.centerY() + half)
}

/** Whether there's something all along the edge of [form] in [square], so cutting leaves no holes. */
internal fun fills(icon: Bitmap, square: RectF, form: IconForm): Boolean {
    val edge = PathMeasure(form.path(square.width()) ?: return true, true)
    val at = FloatArray(2)
    val steps = 48
    val filled = (0 until steps).count { i ->
        edge.getPosTan(edge.length * i / steps, at, null)
        // A bit inside of it.
        val x = (square.centerX() + (at[0] - square.width() / 2) * 0.92f).toInt().coerceIn(0, icon.width - 1)
        val y = (square.centerY() + (at[1] - square.width() / 2) * 0.92f).toInt().coerceIn(0, icon.height - 1)
        Color.alpha(icon.getPixel(x, y)) > 200
    }
    return filled >= 45
}

/** What's inside of [part] in the shape of [form], [px] across. */
internal fun cut(from: Bitmap, part: RectF, px: Int, form: IconForm): Bitmap {
    val bitmap = createBitmap(px, px)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.shader = BitmapShader(from, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply { setRectToRect(part, whole(px), Matrix.ScaleToFit.FILL) })
    }
    val path = form.path(px.toFloat())
    if (path == null) Canvas(bitmap).drawPaint(paint) else Canvas(bitmap).drawPath(path, paint)
    return bitmap
}

/** Where the icon is, without the empty room and the shadow around it. */
internal fun seenPart(bitmap: Bitmap): RectF? {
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
