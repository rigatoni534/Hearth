package com.rigatoni534.hearth.wallpaper

import android.Manifest
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The whole phone's Material You colours. Apps can't set those. But Android makes them out of the phone's wallpaper,
 * and that's something apps can set, and behind Hearth's own nobody sees it. So it gets one in the colour that's wanted.
 */
class PhoneColors(private val context: Context) {
    private val phone get() = WallpaperManager.getInstance(context)
    private val store = context.getSharedPreferences("phone_colors", Context.MODE_PRIVATE)
    private val before = File(context.filesDir, "wallpaper-before.png")

    /** Before Android 12 there were no such colours. */
    val can get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && phone.isWallpaperSupported && phone.isSetWallpaperAllowed

    /** With this permission, which only a computer can give (adb), the colours can be set without touching the wallpaper. */
    val direct get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** The phone's wallpaper is the one that Hearth made. */
    var ours by mutableStateOf(false)
        private set
    val canPutBack get() = ours && before.exists()

    fun look() {
        ours = store.getInt("id", -1).let { it >= 0 && it == runCatching { phone.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-2) }
    }

    /** Whether the wallpaper that's there now can be kept, to put it back. */
    suspend fun canKeep(): Boolean = withContext(Dispatchers.IO) { ours || phone.wallpaperInfo == null && runCatching { phone.drawable != null }.getOrDefault(false) }

    /** Gives the phone colours made of [seed]. */
    suspend fun set(seed: Int): Boolean = withContext(Dispatchers.Default) {
        runCatching {
            if (direct) return@runCatching setDirectly(seed)
            look()
            if (!ours) {
                before.delete()
                if (phone.wallpaperInfo == null) runCatching { phone.drawable?.toBitmap()?.let { old -> before.outputStream().use { old.compress(Bitmap.CompressFormat.PNG, 100, it) } } }.onFailure { before.delete() }
            }
            val id = phone.setBitmap(picture(seed), null, true, WallpaperManager.FLAG_SYSTEM)
            store.edit().putInt("id", id).apply()
            ours = id > 0
            ours
        }.onFailure { Log.w("Hearth", "The phone's colours can't be changed", it) }.getOrDefault(false)
    }

    /** The wallpaper from before, which brings its colours back too. */
    suspend fun putBack(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            before.inputStream().use { phone.setStream(it, null, true, WallpaperManager.FLAG_SYSTEM) }
            store.edit().clear().apply()
            before.delete()
            ours = false
            true
        }.getOrDefault(false)
    }

    /** All in one hue, so whichever colour Android picks from it, it's that one. */
    private fun picture(seed: Int): Bitmap {
        val screen = context.resources.displayMetrics
        val w = minOf(screen.widthPixels, screen.heightPixels)
        val h = maxOf(screen.widthPixels, screen.heightPixels)
        val bitmap = createBitmap(w, h)
        val color = Color(seed)
        val scheme = dynamicColorScheme(seedColor = color, isDark = true, style = PaletteStyle.Monochrome).copy(
            surfaceContainerLow = color, primaryContainer = shade(color, 0.72f), secondaryContainer = shade(color, 0.86f), tertiaryContainer = shade(color, 1.16f), primary = shade(color, 1.3f),
        )
        CanvasDrawScope().draw(Density(screen.density), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat())) { Drawn.Bloom.draw(this, scheme) }
        return bitmap
    }

    private fun shade(c: Color, by: Float) = Color((c.red * by).coerceIn(0f, 1f), (c.green * by).coerceIn(0f, 1f), (c.blue * by).coerceIn(0f, 1f))

    /** The way the phone's own wallpaper settings do it. */
    private fun setDirectly(seed: Int): Boolean {
        val key = "theme_customization_overlay_packages"
        val hex = String.format(java.util.Locale.ROOT, "%06X", seed and 0xFFFFFF)
        // The rest in there is the user's font and icon shape.
        val now = runCatching { JSONObject(Settings.Secure.getString(context.contentResolver, key) ?: "{}") }.getOrElse { JSONObject() }
        now.put("android.theme.customization.system_palette", hex).put("android.theme.customization.accent_color", hex)
            .put("android.theme.customization.color_source", "preset").put("_applied_timestamp", System.currentTimeMillis())
        return Settings.Secure.putString(context.contentResolver, key, now.toString())
    }
}
