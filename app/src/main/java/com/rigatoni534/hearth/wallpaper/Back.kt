package com.rigatoni534.hearth.wallpaper

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import android.os.Environment
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.weather.Season
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What's behind everything. */
sealed interface Back {
    /** Expressive shapes that move, tuned in the settings (see ShapeMotion). */
    data object Moving : Back

    /** Material shapes that stand still, in the theme's colours. */
    data class Art(val art: Drawn) : Back

    /** The weather's landscape. Without a [season], it's the real one, with the real weather. */
    data class Landscape(val season: Season?) : Back
    data class Photo(val photo: NaturePhoto) : Back

    /** One of the user's own pictures, by its name in [Backs]. */
    data class Own(val file: String) : Back

    /** The phone's own wallpaper. */
    data object Phone : Back

    fun encode() = when (this) {
        Moving -> "moving"
        is Art -> "art:${art.name}"
        is Landscape -> "land:${season?.name.orEmpty()}"
        is Photo -> "photo:${photo.file}"
        is Own -> "own:$file"
        Phone -> "phone"
    }

    /** Whether there's a picture to take colours out of. */
    val pictured get() = this is Photo || this is Own || this == Phone

    companion object {
        fun decode(text: String): Back? {
            val what = text.substringAfter(':', "")
            return when (text.substringBefore(':')) {
                "moving" -> Moving
                "art" -> Drawn.entries.firstOrNull { it.name == what }?.let(::Art)
                "land" -> Landscape(Season.entries.firstOrNull { it.name == what })
                "photo" -> NaturePhoto.All.firstOrNull { it.file == what }?.let(::Photo)
                "own" -> Own(what)
                "phone" -> Phone
                else -> null
            }
        }
    }
}

/** A photo from Wikimedia Commons, in assets/nature. Where each one's from is in CREDITS.md there. */
data class NaturePhoto(val file: String, val name: String, val by: String, val license: String = "CC BY-SA 4.0") {
    companion object {
        val Mountains = listOf(
            NaturePhoto("mountains_1", "Three Sisters from Police Creek", "Jakub Fryš"),
            NaturePhoto("mountains_2", "Sunrise in Langtang National Park", "Q-lieb-in"),
            NaturePhoto("mountains_3", "Cuernos del Paine", "Pedro Szekely", "CC BY-SA 2.0"),
            NaturePhoto("mountains_4", "Lake Sylvester, New Zealand", "Michal Klajban"),
            NaturePhoto("mountains_5", "Pink morning in the Gorgany", "Vitalii Bashkatov"),
        )
        val Forests = listOf(
            NaturePhoto("forests_1", "Uetliberg in the November fog", "Kuhnmi"),
            NaturePhoto("forests_2", "Forest path in Dülmen", "Dietmar Rabich"),
            NaturePhoto("forests_3", "Laurel forest in Fanal, Madeira", "Dietmar Rabich"),
            NaturePhoto("forests_4", "Morning fog on Kakerdaja bog", "Abrget47j", "CC BY-SA 3.0"),
            NaturePhoto("forests_5", "Skäralid, Söderåsen National Park", "Auquamitzi"),
        )
        val Water = listOf(
            NaturePhoto("water_1", "Skógafoss, Iceland", "Martin Falbisoner"),
            NaturePhoto("water_2", "Seljalandsfoss, Iceland", "Diego Delso"),
            NaturePhoto("water_3", "Twelve Apostles, Australia", "Dietmar Rabich"),
            NaturePhoto("water_4", "Second Beach, Olympic National Park", "King of Hearts"),
            NaturePhoto("water_5", "Waves at La Corniche", "Christian Ferrer", "CC BY 4.0"),
        )
        val Night = listOf(
            NaturePhoto("night_1", "Aurora over Eielson Air Force Base, Alaska", "U.S. Air Force, Joshua Strang", "Public domain"),
            NaturePhoto("night_2", "Lofoten, Norway", "Johannes Groll", "CC0"),
            NaturePhoto("night_3", "Auroras in Estonia", "Tarvo Kuus"),
            NaturePhoto("night_4", "Milky Way over the Bolivian Altiplano", "Thomas Fuhrmann"),
            NaturePhoto("night_5", "Northern lights in Estonia", "Kristian Pikner"),
        )

        /** Mixed, so they don't look sorted. */
        val All = (0 until 5).flatMap { i -> listOf(Mountains[i], Forests[i], Water[i], Night[i]) }

        /** Where the photo's from and its license, out of the credits that come with them. */
        fun linkOf(context: Context, photo: NaturePhoto): String? = runCatching {
            context.assets.open("nature/CREDITS.md").bufferedReader().useLines { lines -> lines.firstOrNull { it.startsWith("| ${photo.file}.jpg") } }?.let { Regex("\\((https://commons[^ ]+)\\) \\|").find(it)?.groupValues?.get(1) }
        }.getOrNull()
    }
}

/** A wallpaper that's been read. [light]: dark text is the one that can be read on it. [seed] is its main colour. */
class Picture(val image: ImageBitmap?, val light: Boolean, val seed: Int, val colors: List<Int> = listOf(seed))

/** Reads the pictures that can be behind everything, and keeps the user's own. */
class Backs(private val context: Context, private val prefs: Prefs) {
    private val folder = File(context.filesDir, "wallpapers")
    private val phone get() = WallpaperManager.getInstance(context)

    /** One more every time the phone's own wallpaper turned out to be another one. */
    var turns by mutableIntStateOf(0)
        private set
    private var known = ""

    /** Hearth's in front again. */
    fun back() {
        if (prefs.back != Back.Phone) return
        val now = "${runCatching { phone.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrNull()} ${Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()}"
        if (known.isNotEmpty() && known != now) turns++
        known = now
    }

    /** [back], about big enough to fill [w] by [h]. Null when it can't be read. */
    suspend fun read(back: Back, w: Int, h: Int): Picture? = withContext(Dispatchers.IO) {
        runCatching {
            when (back) {
                is Back.Photo -> decode(w, h) { context.assets.open("nature/${back.photo.file}.jpg") }?.let(::look)
                is Back.Own -> decode(w, h) { File(folder, back.file).inputStream() }?.let(::look)
                Back.Phone -> phones(w, h)
                else -> null
            }
        }.onFailure { Log.w("Hearth", "A wallpaper can't be read: $it") }.getOrNull()
    }

    private fun decode(w: Int, h: Int, open: () -> java.io.InputStream): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        if (size.outWidth <= 0) return null
        var less = 1
        while (size.outWidth / (less * 2) >= w && size.outHeight / (less * 2) >= h) less *= 2
        return open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = less }) }?.also { it.prepareToDraw() }
    }

    private fun look(bitmap: Bitmap): Picture {
        val p = Palette.from(bitmap).maximumColorCount(24).generate()
        val seed = (p.vibrantSwatch ?: p.dominantSwatch ?: p.mutedSwatch)?.rgb ?: 0xFF808080.toInt()
        // Where most names are is what counts, but the whole of it is close enough.
        val tiny = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
        var sum = 0f
        for (x in 0 until 8) for (y in 0 until 8) sum += androidx.core.graphics.ColorUtils.calculateLuminance(tiny.getPixel(x, y)).toFloat()
        return Picture(bitmap.asImageBitmap(), sum / 64 > 0.55f, seed)
    }

    /** The phone's own: the real picture if Hearth is allowed to see files, and otherwise only its colours, which everyone may know. */
    private fun phones(w: Int, h: Int): Picture? {
        val real = if (phone.wallpaperInfo != null) null else runCatching {
            phone.drawable?.let { d ->
                val most = max(1f, max(d.intrinsicWidth / (w * 2f), d.intrinsicHeight / (h * 1.5f)))
                d.toBitmap((d.intrinsicWidth / most).roundToInt().coerceAtLeast(1), (d.intrinsicHeight / most).roundToInt().coerceAtLeast(1))
            }
        }.getOrNull()
        phone.forgetLoadedWallpaper()
        val colors = if (Build.VERSION.SDK_INT >= 27) phone.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) else null
        val look = real?.let(::look)
        if (Build.VERSION.SDK_INT < 27 || colors == null) return look
        val light = if (Build.VERSION.SDK_INT >= 31) colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0 else look?.light ?: (colors.primaryColor.luminance() > 0.6f)
        return Picture(look?.image, light, colors.primaryColor.toArgb(), listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor).map { it.toArgb() })
    }

    /** Keeps a copy of the picture at [uri], no bigger than the screen needs, and answers what it's called. */
    suspend fun add(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val screen = context.resources.displayMetrics
            // Some room, to move along with the pages.
            val w = max(screen.widthPixels, screen.heightPixels)
            val bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val less = minOf(info.size.width / w.toFloat(), info.size.height / w.toFloat())
                if (less > 1) d.setTargetSize((info.size.width / less).roundToInt(), (info.size.height / less).roundToInt())
            } else decode(w, w) { context.contentResolver.openInputStream(uri)!! }!!
            folder.mkdirs()
            val name = "${System.currentTimeMillis()}.jpg"
            File(folder, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            name
        }.onFailure { Log.w("Hearth", "That picture can't be read", it) }.getOrNull()
    }?.also { prefs.ownBacks += it }

    fun remove(file: String) {
        prefs.ownBacks -= file
        if (prefs.back == Back.Own(file)) prefs.back = Back.Moving
        File(folder, file).delete()
    }
}
