package com.rigatoni534.hearth

import com.rigatoni534.hearth.theme.ColorStyle
import com.rigatoni534.hearth.theme.ColorsFrom
import com.rigatoni534.hearth.wallpaper.Back
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.rigatoni534.hearth.apps.GlassTint
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.home.Arrive
import com.rigatoni534.hearth.news.Beside
import com.rigatoni534.hearth.news.Feed
import com.rigatoni534.hearth.saver.SaverBack
import com.rigatoni534.hearth.saver.SaverPiece
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.seasons.Holiday
import com.rigatoni534.hearth.search.WebEngine
import com.rigatoni534.hearth.seasons.Pick
import com.rigatoni534.hearth.weather.Season
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.WeatherPlace
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Everything in Hearth's settings. Changing one shows right away, on the homescreen too. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("hearth", Context.MODE_PRIVATE)

    var wallpaper by saved("wallpaper", ShapeMotion.Float, { it.id }) { id -> ShapeMotion.entries.firstOrNull { it.id == id } }

    /** What's behind everything. [wallpaper] is which shapes, for the ones that move. */
    var back by saved<Back>("back", Back.Moving, Back::encode, Back::decode)

    /** The user's own pictures, by their files. */
    var ownBacks by saved("own_backs", emptyList<String>(), { it.joinToString("|") }) { text -> text.split('|').filter { it.isNotEmpty() } }

    /** How much darker and blurrier a picture is than it is. */
    var backDim by part("back_dim", 0f, 0f..0.7f)
    var backBlur by part("back_blur", 0f)

    /** The main colour of the picture behind everything, or 0. */
    var backSeed by saved("back_seed", 0, { it.toString() }) { it.toIntOrNull() }

    /** What Hearth's colours are made of. */
    var colors by saved("colors", ColorsFrom.Phone, { it.name }) { name -> ColorsFrom.entries.firstOrNull { it.name == name } }
    var ownColor by saved("own_color", 0xFF6750A4.toInt(), { it.toString() }) { it.toIntOrNull() }
    var colorStyle by saved("color_style", ColorStyle.Tonal, { it.name }) { name -> ColorStyle.entries.firstOrNull { it.name == name } }

    var appNames by flag("app_names", true)

    /** How big apps' names are, in sp: on the homescreen and in the tray. */
    var homeText by saved("home_text", TextUsual, { it.toString() }) { it.toIntOrNull()?.coerceIn(TextSizes) }
    var trayText by saved("tray_text", TextUsual, { it.toString() }) { it.toIntOrNull()?.coerceIn(TextSizes) }

    /** What every icon has that the user didn't customize on its own (see Looks). */
    var iconForm by saved("icon_form", IconForm.Circle, { it.name }) { name -> IconForm.entries.firstOrNull { it.name == name } }
    var glassIcons by flag("icon_glass", false)
    var glassTint by saved("icon_glass_tint", GlassTint.Color, { it.name }) { name -> GlassTint.entries.firstOrNull { it.name == name } }

    /** What the tray's search looks through, besides apps, shortcuts and settings. */
    var searchWeb by saved("search_web", WebEngine.Google, { it.name }) { name -> WebEngine.entries.firstOrNull { it.name == name } }
    var searchPeople by flag("search_people", false)
    var searchFiles by flag("search_files", false)

    /** What's left of the first page, and for Hearth's own news the feeds that are on, and the ones the user added. */
    var beside by saved<Beside>("beside", Beside.Nothing, Beside::encode, Beside::decode)
    var feeds by feeds("feeds")
    var ownFeeds by feeds("own_feeds")

    /** How the homescreen comes in, and whether it backs off for the recent apps. */
    var arrival by saved("arrival", Arrive.Bloom, { it.name }) { name -> Arrive.entries.firstOrNull { it.name == name } }
    var recents by flag("recents_animation", true)

    /** The phone's screensaver. [saverMoves]: everything on it goes somewhere else every minute, so it can't burn in. */
    var saverBack by saved("saver_back", SaverBack.Shapes, { it.name }) { name -> SaverBack.entries.firstOrNull { it.name == name } }
    var saverEffects by flag("saver_effects", true)
    var saverMoves by flag("saver_moves", true)
    var saverDim by part("saver_dim", 0f, 0f..0.8f)
    private var saverSizes by saved("saver_sizes", emptyMap<SaverPiece, Float>(), { all -> all.entries.joinToString(",") { "${it.key.name}=${it.value}" } }) { text ->
        text.split(',').mapNotNull { one ->
            val piece = SaverPiece.entries.firstOrNull { it.name == one.substringBefore('=') } ?: return@mapNotNull null
            one.substringAfter('=').toFloatOrNull()?.let { piece to it.coerceIn(0f, 1.5f) }
        }.toMap()
    }

    /** How big [piece] of the screensaver is, or 0 when it's off. */
    fun saverSize(piece: SaverPiece) = saverSizes[piece] ?: 1f

    fun setSaverSize(piece: SaverPiece, size: Float) {
        saverSizes = saverSizes + (piece to size)
    }

    var suggestions by flag("dock_suggestions", true)
    var songColors by flag("song_colors", true)

    /** What floats over the homescreen: frosted, liquid, both (frosted, and it bends), or neither (solid). */
    var frostedGlass by flag("glass_frosted", true)
    var liquidGlass by flag("glass_liquid", false)

    /** How frosted glass looks, the same as in PastaPlayer: how much of its own colour it keeps, how blurry it is, its sheen, its grain and its edge. */
    var frostTint by part("frost_tint", FrostUsual[0], 0.08f..0.85f)
    var frostBlur by part("frost_blur", FrostUsual[1], 0.25f..2.5f)
    var frostMatte by part("frost_matte", FrostUsual[2])
    var frostGrain by part("frost_grain", FrostUsual[3])
    var frostEdge by part("frost_edge", FrostUsual[4])

    /** More blur than phones do easily. */
    var frostSmooth by flag("frost_smooth", false)
    val frostIsUsual get() = listOf(frostTint, frostBlur, frostMatte, frostGrain, frostEdge) == FrostUsual

    fun resetFrost() {
        frostTint = FrostUsual[0]
        frostBlur = FrostUsual[1]
        frostMatte = FrostUsual[2]
        frostGrain = FrostUsual[3]
        frostEdge = FrostUsual[4]
    }

    /** 0 = tinted, 1 = nearly clear. Only for liquid glass that isn't frosted. */
    var glassClarity by saved("glass_clarity", 0.5f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 1f) }

    /** How much the edges bend. 1 is the usual. */
    var glassBend by saved("glass_bend", 1f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 2f) }
    var glassRainbow by flag("glass_rainbow", false)

    var weatherPlace by saved<WeatherPlace>("weather_place", WeatherPlace.None, WeatherPlace::encode, WeatherPlace::decode)

    /** All of them, in the user's order. The one above is the home one. */
    var weatherPlaces by saved<List<WeatherPlace>>("weather_places", emptyList(), { all -> all.joinToString("\n") { it.encode() } }) { text -> text.split('\n').filter { it.isNotEmpty() }.mapNotNull(WeatherPlace::decode) }

    /** What the weather's notifications are about. All off until they're asked for. */
    var tellMorning by flag("tell_morning", false)
    var tellRain by flag("tell_rain", false)
    var tellAlerts by flag("tell_alerts", false)
    var tellChanges by flag("tell_changes", false)

    /** When the morning one comes, in minutes after midnight. */
    var tellAt by saved("tell_at", 7 * 60, { it.toString() }) { it.toIntOrNull()?.coerceIn(0, 24 * 60 - 1) }

    /** The places they're about. None is just the home one. */
    var weatherTold by saved("weather_told", emptySet<String>(), { it.joinToString("\n") }) { text -> text.split('\n').filter { it.isNotEmpty() }.toSet() }
    var weatherUnit by saved("weather_unit", TempUnit.Auto, { it.name }) { name -> TempUnit.entries.firstOrNull { it.name == name } }

    /** The picture behind the weather widget. Without it, it's the same glass as the PastaPlayer one. */
    var weatherPictures by flag("weather_pictures", true)

    /** What moves on the widget and the homescreen, whatever it's really doing outside. Null follows the weather. */
    var weatherEffect by saved<Sky?>("weather_effect", null, { it?.name ?: "" }) { name -> Sky.entries.firstOrNull { it.name == name } }

    /** Rain, snow and the rest on the whole homescreen, not just on the widget. */
    var weatherEverywhere by flag("weather_everywhere", false)

    /** With weather everywhere, it does things to the wallpaper's shapes too. */
    var weatherShapes by flag("weather_shapes", true)

    /** Which shapes to mix in. [Pick.Auto] goes by the date. */
    var season by picked<Season>("season")
    var holiday by picked<Holiday>("holiday")

    /** Taps for raindrops and a rumble for thunder. */
    var weatherHaptics by flag("weather_haptics", true)

    /** Off until it's asked for: a homescreen shouldn't start making noise by itself. */
    var weatherSounds by flag("weather_sounds", false)

    /** How loud those are, next to the phone's own media volume. */
    var weatherVolume by saved("weather_volume", 0.7f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 1f) }

    /** A tap when shapes bump, as strong as they squish. */
    var bounceHaptics by flag("bounce_haptics", true)

    /** Look for a new Hearth every now and then. */
    var updatesAlone by flag("updates_alone", true)

    /** The version the user didn't want yet. It's still in the settings. */
    var updateLater by saved("update_later", "", { it }) { it }

    /** Each wallpaper is tuned on its own. */
    private var tuned by saved("wallpaper_tuning", emptyMap<String, String>(), { m -> m.entries.joinToString(";") { "${it.key}=${it.value}" } }) { text ->
        text.split(';').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    }

    fun tuning(of: ShapeMotion): ExpressiveConfig = tuned[of.id]?.let(ExpressiveConfig::decode) ?: ExpressiveConfig.Home

    fun tune(of: ShapeMotion, to: ExpressiveConfig) {
        tuned = if (to == ExpressiveConfig.Home) tuned - of.id else tuned + (of.id to to.encode())
    }

    private inline fun <reified T : Enum<T>> picked(key: String) = saved<Pick<T>>(key, Pick.Auto, {
        when (it) {
            Pick.Auto -> ""
            Pick.Off -> "-"
            is Pick.Always -> it.it.name
        }
    }) { name -> if (name == "-") Pick.Off else enumValues<T>().firstOrNull { it.name == name }?.let { Pick.Always(it) } }

    private fun feeds(key: String) = saved(key, emptyList<Feed>(), { all -> all.joinToString("\n") { it.encode() } }) { text -> text.split('\n').mapNotNull(Feed::decode) }

    private fun part(key: String, default: Float, range: ClosedFloatingPointRange<Float> = 0f..1f) = saved(key, default, { it.toString() }) { it.toFloatOrNull()?.coerceIn(range) }

    private fun flag(key: String, default: Boolean) = saved(key, default, { it.toString() }) { it.toBooleanStrictOrNull() }

    private fun <T> saved(key: String, default: T, write: (T) -> String, read: (String) -> T?) = object : ReadWriteProperty<Prefs, T> {
        private var now by mutableStateOf(store.getString(key, null)?.let(read) ?: default)
        override fun getValue(thisRef: Prefs, property: KProperty<*>): T = now
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: T) {
            now = value
            store.edit { putString(key, write(value)) }
        }
    }

    companion object {
        const val TextUsual = 12
        private val FrostUsual = listOf(0.22f, 1.2f, 0.23f, 0.29f, 0.40f)
        val TextSizes = 8..20
    }
}
