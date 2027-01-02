package com.rigatoni534.hearth.apps

import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** The shapes an app icon can have. */
enum class IconForm(val label: String) {
    Circle("Circle"),
    Rounded("Rounded square"),
    Sharp("Sharp square"),
    Squircle("Squircle"),

    /** The one this phone gives its own icons. */
    System("System"),

    /** No shape: the picture the app came with, edges and all. */
    True("True");

    /** The same for lines, glass and placeholders. [True] has none of its own there, so it's the phone's. */
    val shape: CornerBasedShape
        get() = when (this) {
            Circle -> CircleShape
            Rounded -> RoundedShape
            Sharp -> SharpShape
            Squircle -> SquircleShape
            System, True -> SystemShape
        }

    /** It as a path of [px] across, or null for [True]. */
    fun path(px: Float): Path? = when (this) {
        Circle -> Path().apply { addOval(RectF(0f, 0f, px, px), Path.Direction.CW) }
        Rounded -> Path().apply { addRoundRect(RectF(0f, 0f, px, px), px * RoundedCorner / 100, px * RoundedCorner / 100, Path.Direction.CW) }
        Sharp -> Path().apply { addRect(RectF(0f, 0f, px, px), Path.Direction.CW) }
        Squircle -> squircle(px, px)
        System -> systemMask(px, px)
        True -> null
    }
}

private const val RoundedCorner = 26
private val RoundedShape = RoundedCornerShape(RoundedCorner)
private val SharpShape = RoundedCornerShape(0)
private val SquircleShape = PathShape(40, ::squircle)
private val SystemShape = PathShape(38, ::systemMask)

/** A shape from a path. Liquid glass can only bend along round corners, and [corner] (in percent) is how round these about are. */
private class PathShape(corner: Int, private val path: (Float, Float) -> Path) : CornerBasedShape(CornerSize(corner), CornerSize(corner), CornerSize(corner), CornerSize(corner)) {
    override fun createOutline(size: Size, topStart: Float, topEnd: Float, bottomEnd: Float, bottomStart: Float, layoutDirection: LayoutDirection): Outline =
        Outline.Generic(path(size.width, size.height).asComposePath())

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize): CornerBasedShape =
        RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)
}

/** A superellipse: a square whose sides never quite stop curving. */
private fun squircle(w: Float, h: Float) = Path().apply {
    fun along(v: Float) = sign(v) * abs(v).pow(0.5f)
    val steps = 120
    for (i in 0 until steps) {
        val a = (i * 2 * Math.PI / steps).toFloat()
        val x = w / 2 * (1 + along(cos(a)))
        val y = h / 2 * (1 + along(sin(a)))
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** What Android cuts icons with on this phone. It comes in a square of 100. */
private val mask: Path by lazy { Path(AdaptiveIconDrawable(ColorDrawable(Color.BLACK), ColorDrawable(Color.BLACK)).iconMask) }

private fun systemMask(w: Float, h: Float) = Path().also { mask.transform(Matrix().apply { setScale(w / 100f, h / 100f) }, it) }
