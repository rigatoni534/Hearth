package com.rigatoni534.hearth.apps

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.UserHandle
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import kotlin.math.floor
import android.graphics.Color as Argb

/** Something with an icon and a name: an app or a shortcut. */
@Stable
abstract class IconEntry(
    /** What it's called in the saved layout. */
    val key: String,
    /** What it calls itself. */
    val ownLabel: String,
) {
    /** What it's called here: the user can change that. */
    var label by mutableStateOf(ownLabel)

    /** How it was drawn, to know when that has to happen again. */
    var drawnAs: IconRecipe? = null
        private set

    /** The shape it has, or gets. */
    var form by mutableStateOf(IconForm.Circle)

    /** What lies on the glass, when it's a liquid glass icon. [icon] is still there, for its colours and for lists. */
    var glass by mutableStateOf<GlassParts?>(null)
        private set

    /** Null until it's been drawn. */
    var icon by mutableStateOf<ImageBitmap?>(null)
        private set

    /** The colour most of the icon's colourful part has, or null when it's all greys. */
    var color by mutableStateOf<Color?>(null)
        private set

    /** Where [color] goes in a rainbow, with the grey ones after it, from white to black. */
    var rainbow by mutableFloatStateOf(Float.MAX_VALUE)
        private set

    fun show(bitmap: Bitmap, look: IconLook, glass: GlassParts? = null, recipe: IconRecipe? = null) {
        drawnAs = recipe
        this.glass = glass
        rainbow = look.rainbow
        color = look.color
        icon = bitmap.asImageBitmap()
    }
}

/** One icon in the tray: an app's activity, in one of the user's profiles. */
class AppEntry(
    val component: ComponentName,
    val user: UserHandle,
    val userSerial: Long,
    label: String,
    /** When the app was last updated: its icon may have changed since. */
    val updatedAt: Long,
) : IconEntry(keyOf(component, userSerial), label) {
    companion object {
        fun keyOf(component: ComponentName, userSerial: Long) = "${component.flattenToString()}#$userSerial"
    }
}

/** Everything that decides how an icon is drawn. */
data class IconRecipe(val form: IconForm, val kind: IconKind, val picture: String?, val tint: GlassTint)

class IconLook(val color: Color?, val rainbow: Float)

/** Finds the main colour of an icon. */
fun lookAt(icon: Bitmap): IconLook {
    val side = 24
    val small = icon.scale(side, side)
    val pixels = IntArray(side * side)
    small.getPixels(pixels, 0, side, 0, 0, side, side)
    // For each of 12 hues: how much of it there is, and its red, green, blue and hue added up.
    val sums = Array(12) { FloatArray(5) }
    val hsv = FloatArray(3)
    var seen = 0
    var light = 0f
    for (p in pixels) {
        if (Argb.alpha(p) < 128) continue
        Argb.colorToHSV(p, hsv)
        seen++
        light += hsv[2] * (1f - hsv[1] / 2f)
        val strength = hsv[1] * hsv[2]
        if (strength < 0.15f) continue
        // Reds are on both ends of the circle: half a step on, they're together.
        val hue = (hsv[0] + 15f) % 360f
        val sum = sums[(hue / 30f).toInt().coerceIn(0, 11)]
        sum[0] += strength
        sum[1] += strength * Argb.red(p)
        sum[2] += strength * Argb.green(p)
        sum[3] += strength * Argb.blue(p)
        sum[4] += strength * hue
    }
    if (seen == 0) return IconLook(null, 1_000f)
    val best = sums.maxBy { it[0] }
    val lightness = light / seen
    if (best[0] < seen * 0.06f) return IconLook(null, 500f + (1f - lightness) * 100f)
    val color = Color(best[1] / best[0] / 255f, best[2] / best[0] / 255f, best[3] / best[0] / 255f)
    // Steps of colour, and light to dark within one, look tidier than the exact hue.
    return IconLook(color, floor(best[4] / best[0] / 20f) * 20f + (1f - lightness) * 19f)
}
