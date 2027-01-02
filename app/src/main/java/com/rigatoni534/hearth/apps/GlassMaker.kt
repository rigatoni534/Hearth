package com.rigatoni534.hearth.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.UserHandle
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.abs
import kotlin.math.hypot

/*
 * Makes a liquid glass icon out of any other one. What's drawn here is only what lies on the glass: the
 * icon's sign, taken off its background, and the light and shade that make it stand up. The glass itself
 * is drawn live under it, and bends whatever is behind it right now (see ui/GlassIcon.kt).
 */

/** What goes on a piece of glass. */
@Immutable
class GlassParts(
    /** The app's sign. It has its own colours, or only a shape to be coloured when there's no [plate]. */
    val glyph: ImageBitmap,
    /** The light on its edges and the shadow under it. */
    val shine: ImageBitmap,
    /** The colour of the background it was on, for the glass. Null leaves that clear. */
    val plate: androidx.compose.ui.graphics.Color?,
)

/** Takes [icon] apart for glass of [px] across. With [clear] it's only its shape, and the glass has no colour. */
fun glassOf(context: Context, icon: Drawable, px: Int, user: UserHandle, clear: Boolean): GlassParts {
    val (sign, plate) = if (icon is AdaptiveIconDrawable) takeOff(icon, px) else takeOffOld(icon, px)
    val themed = if (clear && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && icon is AdaptiveIconDrawable) {
        icon.monochrome?.let { layer(px, it) }?.takeIf { shareOf(it) in SignShare }
    } else null
    val glyph = when {
        themed != null -> shapeOnly(themed, even = true)
        clear -> shapeOnly(sign, even = false)
        else -> sign
    }
    return GlassParts(
        glyph.asImageBitmap(), badged(context, shineOn(glyph), px, user).asImageBitmap(),
        if (clear) null else androidx.compose.ui.graphics.Color(plate or 0xFF000000.toInt()),
    )
}

/** How much of an icon its sign covers, when it's really only a sign. */
private val SignShare = 0.012f..0.66f

private fun takeOff(icon: AdaptiveIconDrawable, px: Int): Pair<Bitmap, Int> {
    val front = layer(px, icon.foreground)
    val back = layer(px, icon.background)
    // Most apps have their sign in front of a plain background. Some put the whole picture in one layer.
    return if (shareOf(front) in SignShare) front to (averageOf(back) ?: Color.WHITE) else takeOffWhole(layers(icon, px), px)
}

private fun takeOffOld(icon: Drawable, px: Int): Pair<Bitmap, Int> {
    val plain = icon.toBitmap(px, px, Bitmap.Config.ARGB_8888)
    val seen = seenPart(plain) ?: return plain to Color.WHITE
    val square = middleOf(seen)
    return if (fills(plain, square, IconForm.Circle)) takeOffWhole(cut(plain, square, px, IconForm.True), px)
    else inMiddle(plain, seen, px, 0.62f) to (averageOf(plain) ?: Color.WHITE)
}

/** Everything that isn't the colour along the edge. A picture without one plain colour there stays whole, but smaller. */
private fun takeOffWhole(all: Bitmap, px: Int): Pair<Bitmap, Int> {
    val pixels = pixelsOf(all)
    val edge = ArrayList<Int>()
    for (i in 0 until 360 step 4) {
        val a = Math.toRadians(i.toDouble())
        val x = (px / 2 + Math.cos(a) * px * 0.43).toInt().coerceIn(0, px - 1)
        val y = (px / 2 + Math.sin(a) * px * 0.43).toInt().coerceIn(0, px - 1)
        pixels[y * px + x].takeIf { Color.alpha(it) > 200 }?.let(edge::add)
    }
    val under = mean(edge) ?: Color.WHITE
    if (edge.isNotEmpty() && edge.map { apart(it, under) }.average() < 26) {
        val out = IntArray(pixels.size) { i ->
            val p = pixels[i]
            val much = ((apart(p, under) - 26f) / 60f).coerceIn(0f, 1f)
            p and 0xFFFFFF or ((Color.alpha(p) * much).toInt() shl 24)
        }
        // Some have a background that gets lighter towards a corner: that isn't a part of the sign.
        val sign = bitmapOf(out, px)
        if (shareOf(sign) in SignShare) return sign to under
    }
    return inMiddle(cut(all, RectF(0f, 0f, px.toFloat(), px.toFloat()), px, IconForm.Squircle), RectF(0f, 0f, px.toFloat(), px.toFloat()), px, 0.66f) to under
}

/** [sign] in white, where it's darker more see-through, or not when it's only [even]. */
private fun shapeOnly(sign: Bitmap, even: Boolean): Bitmap {
    val pixels = pixelsOf(sign)
    var low = 255
    var high = 0
    for (p in pixels) if (Color.alpha(p) > 128) lightOf(p).let { low = minOf(low, it); high = maxOf(high, it) }
    val range = high - low
    return bitmapOf(IntArray(pixels.size) { i ->
        val p = pixels[i]
        val light = if (even || range < 40) 1f else 0.45f + 0.55f * ((lightOf(p) - low) / range.toFloat()).coerceIn(0f, 1f)
        0xFFFFFF or ((Color.alpha(p) * light).toInt() shl 24)
    }, sign.width)
}

/** Light from the top left on the edges of [sign], shade on the other side, and a soft shadow under it. */
private fun shineOn(sign: Bitmap): Bitmap {
    val px = sign.width
    val cover = FloatArray(px * px).also { a -> pixelsOf(sign).forEachIndexed { i, p -> a[i] = Color.alpha(p) / 255f } }
    val soft = maxOf(1, px / 60)
    val height = blur(blur(cover, px, soft), px, soft)
    val shadow = blur(blur(cover, px, soft * 2), px, soft * 2)
    fun at(a: FloatArray, x: Int, y: Int) = a[y.coerceIn(0, px - 1) * px + x.coerceIn(0, px - 1)]
    return bitmapOf(IntArray(px * px) { i ->
        val x = i % px
        val y = i / px
        val lit = ((at(height, x + 1, y) - at(height, x - 1, y)) * 0.6f + (at(height, x, y + 1) - at(height, x, y - 1)) * 0.8f) * soft * 1.6f
        val on = cover[i]
        val white = (lit.coerceIn(0f, 1f) * on * 0.85f)
        val black = (-lit).coerceIn(0f, 1f) * on * 0.3f + at(shadow, x, y - soft * 2) * (1f - on) * 0.3f
        if (white >= black) ((white * 255).toInt() shl 24) or 0xFFFFFF else (black * 255).toInt().coerceIn(0, 255) shl 24
    }, px)
}

/** The average of everything within [r], sideways and then up and down. */
private fun blur(a: FloatArray, px: Int, r: Int): FloatArray {
    fun pass(from: FloatArray, step: Int, line: Int) = FloatArray(px * px).also { to ->
        for (l in 0 until px) {
            var sum = 0f
            for (i in -r..r) sum += from[l * line + i.coerceIn(0, px - 1) * step]
            for (i in 0 until px) {
                to[l * line + i * step] = sum / (2 * r + 1)
                sum += from[l * line + (i + r + 1).coerceIn(0, px - 1) * step] - from[l * line + (i - r).coerceIn(0, px - 1) * step]
            }
        }
    }
    return pass(pass(a, 1, px), px, 1)
}

/** How much of the circle in the middle of [bitmap] has something in it. */
private fun shareOf(bitmap: Bitmap): Float {
    val px = bitmap.width
    val pixels = pixelsOf(bitmap)
    var all = 0
    var some = 0
    for (y in 0 until px step 2) for (x in 0 until px step 2) {
        if (hypot(x - px / 2f, y - px / 2f) > px / 2f) continue
        all++
        if (Color.alpha(pixels[y * px + x]) > 100) some++
    }
    return some.toFloat() / all
}

private fun averageOf(bitmap: Bitmap) = mean(pixelsOf(bitmap).filterIndexed { i, p -> i % 7 == 0 && Color.alpha(p) > 200 })

private fun mean(of: List<Int>): Int? = if (of.isEmpty()) null
else Color.rgb(of.sumOf { Color.red(it) } / of.size, of.sumOf { Color.green(it) } / of.size, of.sumOf { Color.blue(it) } / of.size)

private fun apart(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))).toFloat()
private fun lightOf(p: Int) = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
private fun pixelsOf(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
private fun bitmapOf(pixels: IntArray, px: Int) = createBitmap(px, px).apply { setPixels(pixels, 0, px, 0, 0, px, px) }
