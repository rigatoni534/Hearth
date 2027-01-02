package com.rigatoni534.hearth.better

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject

/** What an app answered: what's in its widget, with the pictures and places to go that belong to it. */
internal class BetterReply(val content: BetterContent, val images: Map<String, ImageBitmap>, val intents: Map<String, PendingIntent>)

internal data class BetterContent(
    val body: Element?,
    /** The color that the widget's other ones are made from. Null is the user's own. */
    val seed: Int? = null,
    val background: Ink? = null,
    val padding: Float = 16f,
    val tap: Does? = Does.Open(null),
    /** How long it stays right, in ms. */
    val refresh: Long? = null,
)

/** A color by its name in the theme, or an exact one. */
internal sealed interface Ink {
    data class Role(val name: String) : Ink
    data class Exact(val argb: Int) : Ink
}

/** What a touch does. */
internal sealed interface Does {
    /** Opens one of the app's own places, or the app itself. */
    data class Open(val intent: String?) : Does

    /** Asks the app to do something. */
    data class Call(val id: String, val value: Any?) : Does
}

/** What every element can have. */
internal data class Frame(
    val weight: Float? = null,
    val width: Float? = null,
    val height: Float? = null,
    val fill: Boolean = false,
    val padding: Float = 0f,
    val background: Ink? = null,
    val shape: String? = null,
    val corner: Float? = null,
    val tap: Does? = null,
    /** What a screen reader says. */
    val about: String? = null,
)

internal sealed interface Element {
    val frame: Frame

    enum class Way { Column, Row, Box }
    data class Group(override val frame: Frame, val way: Way, val gap: Float, val align: String?, val arrange: String?, val scroll: Boolean, val children: List<Element>) : Element
    data class Words(override val frame: Frame, val text: String, val style: String, val bold: Boolean, val ink: Ink?, val lines: Int, val align: String?, val slide: Boolean) : Element

    /** A time that goes on by itself: since or until [at], or now if that's null. */
    data class Time(override val frame: Frame, val at: Long?, val down: Boolean, val style: String, val bold: Boolean, val ink: Ink?) : Element
    data class Picture(override val frame: Frame, val image: String, val fit: Boolean) : Element
    data class Sign(override val frame: Frame, val image: String, val ink: Ink?, val size: Float) : Element
    data class Press(override val frame: Frame, val text: String?, val image: String?, val look: String, val enabled: Boolean) : Element
    data class Toggle(override val frame: Frame, val text: String?, val on: Boolean) : Element
    data class Slide(override val frame: Frame, val value: Float, val from: Float, val to: Float, val steps: Int) : Element

    /** [since] and [until] make it go on by itself. */
    data class Progress(override val frame: Frame, val value: Float, val since: Long?, val until: Long?, val wavy: Boolean, val round: Boolean, val ink: Ink?) : Element
    data class Bars(override val frame: Frame, val values: List<Float>, val labels: List<String>, val marked: Int?, val ink: Ink?) : Element
    data class Choices(override val frame: Frame, val all: List<Choice>, val picked: String?) : Element
    data class Gap(override val frame: Frame, val size: Float) : Element
}

internal data class Choice(val id: String, val text: String?, val colors: List<Int>, val image: String?)

/** The elements this version knows. Apps get told, so they can leave out what an older homescreen doesn't have. */
internal val Elements = arrayOf("column", "row", "box", "text", "time", "image", "icon", "button", "switch", "slider", "progress", "bars", "choices", "spacer")

/** What one widget can have at most, so a mistake in an app doesn't slow the homescreen down. */
private const val MostElements = 200
private const val MostDepth = 12
private const val MostImages = 24
private const val BiggestImage = 1024

@Suppress("DEPRECATION")
internal fun readReply(answer: Bundle, kind: BetterKind, context: Context): BetterReply? {
    answer.classLoader = Icon::class.java.classLoader
    val text = answer.getString("content") ?: run {
        answer.getString("error")?.let { Log.i(Betters.Tag, "${kind.key} says: $it") }
        return null
    }
    val images = HashMap<String, ImageBitmap>()
    answer.getBundle("images")?.let { all ->
        all.classLoader = Icon::class.java.classLoader
        for (name in all.keySet().take(MostImages)) runCatching {
            val bitmap = when (val it = all.get(name)) {
                is Bitmap -> it
                // A link could point to anything, also to files that are only Hearth's.
                is Icon -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && it.type in LinkedIcons) null else it.loadDrawable(context)?.let { d ->
                    val w = d.intrinsicWidth.takeIf { n -> n > 0 } ?: 96
                    val h = d.intrinsicHeight.takeIf { n -> n > 0 } ?: 96
                    val s = (BiggestImage.toFloat() / maxOf(w, h)).coerceAtMost(1f)
                    d.toBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))
                }
                else -> null
            }
            bitmap?.let { images[name] = it.asImageBitmap() }
        }.onFailure { Log.i(Betters.Tag, "${kind.key}'s picture $name can't be read: $it") }
    }
    val intents = HashMap<String, PendingIntent>()
    answer.getBundle("intents")?.let { all ->
        all.classLoader = PendingIntent::class.java.classLoader
        for (name in all.keySet()) (all.get(name) as? PendingIntent)?.let { intents[name] = it }
    }
    return BetterReply(readContent(text), images, intents)
}

/** Icon.TYPE_URI and Icon.TYPE_URI_ADAPTIVE_BITMAP. */
private val LinkedIcons = setOf(4, 6)

/** Reads the description. Throws when it isn't JSON. What it doesn't know it leaves out. */
internal fun readContent(text: String): BetterContent {
    val json = JSONObject(text)
    return BetterContent(
        Reader().element(json.optJSONObject("body"), 0),
        (ink(json.opt("seed")) as? Ink.Exact)?.argb, ink(json.opt("background")),
        json.optDouble("padding", 16.0).toFloat().coerceIn(0f, 64f),
        if (json.has("tap")) does(json.opt("tap")) else Does.Open(null),
        json.optLong("refresh_ms").takeIf { it > 0 }?.coerceAtLeast(1_000),
    )
}

private class Reader {
    private var left = MostElements

    fun element(o: JSONObject?, depth: Int): Element? {
        if (o == null || depth > MostDepth || left-- <= 0) return null
        val frame = frame(o)
        val style = o.optString("style")
        return when (val type = o.optString("type")) {
            "column", "row", "box" -> Element.Group(
                frame, when (type) { "column" -> Element.Way.Column; "row" -> Element.Way.Row; else -> Element.Way.Box },
                o.size("gap") ?: 0f, o.text("align"), o.text("arrange"), o.optBoolean("scroll"),
                o.optJSONArray("children").objects().mapNotNull { element(it, depth + 1) },
            )
            "text" -> Element.Words(frame, o.optString("text").take(1000), style, o.optBoolean("bold"), ink(o.opt("color")), o.optInt("max_lines", 1).coerceIn(1, 20), o.text("align"), o.optBoolean("marquee"))
            "time" -> Element.Time(frame, o.moment("until") ?: o.moment("since"), o.moment("until") != null, style, o.optBoolean("bold"), ink(o.opt("color")))
            "image" -> Element.Picture(frame, o.optString("image"), o.optString("fit") == "contain")
            "icon" -> Element.Sign(frame, o.optString("image"), ink(o.opt("color")), (o.size("size") ?: 24f).coerceIn(8f, 200f))
            "button" -> Element.Press(frame, o.text("text")?.take(60), o.text("image"), style.ifEmpty { "filled" }, o.optBoolean("enabled", true))
            "switch" -> Element.Toggle(frame, o.text("text")?.take(100), o.optBoolean("on"))
            "slider" -> {
                val from = o.number("min") ?: 0f
                val to = (o.number("max") ?: 1f).coerceAtLeast(from + 0.0001f)
                Element.Slide(frame, (o.number("value") ?: from).coerceIn(from, to), from, to, o.optInt("steps").coerceIn(0, 100))
            }
            "progress" -> Element.Progress(frame, (o.number("value") ?: 0f).coerceIn(0f, 1f), o.moment("since"), o.moment("until"), o.optBoolean("wavy", true), style == "circle", ink(o.opt("color")))
            "bars" -> Element.Bars(
                frame, o.optJSONArray("values").let { a -> List(minOf(a?.length() ?: 0, 60)) { a!!.optDouble(it, 0.0).toFloat().takeIf(Float::isFinite)?.coerceAtLeast(0f) ?: 0f } },
                o.optJSONArray("labels").let { a -> List(minOf(a?.length() ?: 0, 60)) { a!!.optString(it).take(8) } }, o.optInt("marked", -1).takeIf { it >= 0 }, ink(o.opt("color")),
            )
            "choices" -> Element.Choices(
                frame, o.optJSONArray("choices").objects().take(60).mapNotNull { c ->
                    val colors = c.optJSONArray("colors").let { a -> List(minOf(a?.length() ?: 0, 4)) { (ink(a!!.opt(it)) as? Ink.Exact)?.argb } }.filterNotNull()
                    c.text("id")?.let { Choice(it, c.text("text")?.take(40), colors, c.text("image")) }
                }, o.text("picked"),
            )
            "spacer" -> Element.Gap(frame, o.size("size") ?: 8f)
            else -> null
        }
    }

    private fun frame(o: JSONObject) = Frame(
        o.number("weight")?.takeIf { it > 0 }?.coerceAtMost(100f), o.size("width"), o.size("height"), o.optBoolean("fill"), (o.size("padding") ?: 0f).coerceAtMost(64f),
        ink(o.opt("background")), o.text("shape"), o.size("corner"), does(o.opt("tap")), o.text("description")?.take(200),
    )
}

private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> List(a.length()) { a.optJSONObject(it) }.filterNotNull() }.orEmpty()
private fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }
private fun JSONObject.number(name: String): Float? = optDouble(name).toFloat().takeIf { it.isFinite() }
private fun JSONObject.size(name: String): Float? = number(name)?.coerceIn(0f, 2000f)
private fun JSONObject.moment(name: String): Long? = optLong(name).takeIf { it > 0 }

private fun ink(from: Any?): Ink? = when {
    from is Number -> Ink.Exact(from.toLong().toInt() or 0xFF000000.toInt())
    from !is String || from.isBlank() -> null
    from[0] == '#' -> from.drop(1).toLongOrNull(16)?.let { n -> if (from.length == 7) Ink.Exact((n or 0xFF000000L).toInt()) else if (from.length == 9) Ink.Exact(n.toInt()) else null }
    else -> Ink.Role(from)
}

private fun does(from: Any?): Does? = when (from) {
    is JSONObject -> from.text("action")?.let { Does.Call(it, from.opt("value").takeIf { v -> v is String || v is Number || v is Boolean }) }
        ?: from.text("open")?.let { Does.Open(it.takeIf { name -> name != "app" }) }
    else -> null
}
