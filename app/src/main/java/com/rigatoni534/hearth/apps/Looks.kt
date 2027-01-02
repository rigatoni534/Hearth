package com.rigatoni534.hearth.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import java.io.File
import org.json.JSONObject

/** What an icon is made of. */
enum class IconKind(val label: String) { App("The app's"), Glass("Liquid glass"), Picture("Picture") }

/** Whether liquid glass icons keep the app's colours. */
enum class GlassTint(val label: String) { Color("Color"), Clear("Clear") }

/** What the user changed about an app. Null is what everything else has. */
data class Look(
    val name: String? = null,
    val kind: IconKind? = null,
    val form: IconForm? = null,
    /** The file of the user's own picture. It's kept when they try another kind. */
    val picture: String? = null,
    /** Not in the tray. */
    val hidden: Boolean = false,
)

/** How each app looks that the user customized, by its key. */
class Looks(private val context: Context) {
    private val store = context.getSharedPreferences("looks", Context.MODE_PRIVATE)
    private val pictures = File(context.filesDir, "icons")

    var all by mutableStateOf(store.all.mapNotNull { (key, v) -> read(v as? String)?.let { key to it } }.toMap())
        private set

    fun of(key: String): Look = all[key] ?: Plain

    fun set(key: String, look: Look) {
        val before = of(key)
        if (look == before) return
        all = if (look == Plain) all - key else all + (key to look)
        store.edit { if (look == Plain) remove(key) else putString(key, write(look)) }
        if (before.picture != look.picture) before.picture?.let { File(pictures, it).delete() }
    }

    /** Keeps a small copy of the picture at [from], and gives back its name. Not on the main thread. */
    fun keep(from: Uri): String? = runCatching {
        fun open() = context.contentResolver.openInputStream(from)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, size) }
        val least = minOf(size.outWidth, size.outHeight)
        if (least <= 0) return null
        val whole = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = (least / PictureSize).coerceAtLeast(1) }) } ?: return null
        val side = minOf(whole.width, whole.height)
        val square = Bitmap.createBitmap(whole, (whole.width - side) / 2, (whole.height - side) / 2, side, side)
        pictures.mkdirs()
        val name = "${System.currentTimeMillis()}.png"
        File(pictures, name).outputStream().use { square.scale(PictureSize, PictureSize).compress(Bitmap.CompressFormat.PNG, 100, it) }
        name
    }.getOrNull()

    fun pictureOf(name: String): Drawable? = BitmapFactory.decodeFile(File(pictures, name).path)?.toDrawable(context.resources)

    private fun write(look: Look) = JSONObject().apply {
        look.name?.let { put("name", it) }
        look.kind?.let { put("kind", it.name) }
        look.form?.let { put("form", it.name) }
        look.picture?.let { put("picture", it) }
        if (look.hidden) put("hidden", true)
    }.toString()

    private fun read(text: String?): Look? = runCatching {
        val json = JSONObject(text ?: return null)
        fun of(key: String) = json.optString(key).ifEmpty { null }
        Look(
            of("name"), IconKind.entries.firstOrNull { it.name == of("kind") }, IconForm.entries.firstOrNull { it.name == of("form") },
            of("picture"), json.optBoolean("hidden"),
        )
    }.getOrNull()

    private companion object {
        val Plain = Look()
        const val PictureSize = 256
    }
}
