package com.rigatoni534.hearth

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Everything in Hearth's settings. Changing one shows right away, on the homescreen too. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("hearth", Context.MODE_PRIVATE)

    var wallpaper by saved("wallpaper", ShapeMotion.Float, { it.id }) { id -> ShapeMotion.entries.firstOrNull { it.id == id } }
    var appNames by flag("app_names", true)
    var suggestions by flag("dock_suggestions", true)
    var songColors by flag("song_colors", true)

    /** What floats over the homescreen: frosted, liquid, both (frosted, and it bends), or neither (solid). */
    var frostedGlass by flag("glass_frosted", true)
    var liquidGlass by flag("glass_liquid", false)

    /** 0 = tinted, 1 = nearly clear. Only for liquid glass that isn't frosted. */
    var glassClarity by saved("glass_clarity", 0.5f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 1f) }

    /** How much the edges bend. 1 is the usual. */
    var glassBend by saved("glass_bend", 1f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 2f) }
    var glassRainbow by flag("glass_rainbow", false)

    /** Each wallpaper is tuned on its own. */
    private var tuned by saved("wallpaper_tuning", emptyMap<String, String>(), { m -> m.entries.joinToString(";") { "${it.key}=${it.value}" } }) { text ->
        text.split(';').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    }

    fun tuning(of: ShapeMotion): ExpressiveConfig = tuned[of.id]?.let(ExpressiveConfig::decode) ?: ExpressiveConfig.Home

    fun tune(of: ShapeMotion, to: ExpressiveConfig) {
        tuned = if (to == ExpressiveConfig.Home) tuned - of.id else tuned + (of.id to to.encode())
    }

    private fun flag(key: String, default: Boolean) = saved(key, default, { it.toString() }) { it.toBooleanStrictOrNull() }

    private fun <T> saved(key: String, default: T, write: (T) -> String, read: (String) -> T?) = object : ReadWriteProperty<Prefs, T> {
        private var now by mutableStateOf(store.getString(key, null)?.let(read) ?: default)
        override fun getValue(thisRef: Prefs, property: KProperty<*>): T = now
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: T) {
            now = value
            store.edit { putString(key, write(value)) }
        }
    }
}
