@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.MainActivity
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.TraySort
import com.rigatoni534.hearth.home.openHomeSettings
import com.rigatoni534.hearth.panels.Tuning
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.seasons.Costume
import com.rigatoni534.hearth.seasons.Holiday
import com.rigatoni534.hearth.seasons.Look
import com.rigatoni534.hearth.seasons.Pick
import com.rigatoni534.hearth.seasons.costumes
import com.rigatoni534.hearth.seasons.or
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner
import com.rigatoni534.hearth.ui.rememberFrost
import com.rigatoni534.hearth.weather.Season
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherPlace
import com.rigatoni534.hearth.weather.WeatherSounds
import java.time.LocalDate
import kotlinx.coroutines.delay

/** Where Hearth is customized and managed. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { HearthTheme { SettingsScreen(::finish) } }
    }
}

@Composable
private fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val hearth = context.hearth
    val prefs = hearth.prefs
    val scheme = MaterialTheme.colorScheme
    var usage by remember { mutableStateOf(hearth.usage.allowed) }
    var asking by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        usage = hearth.usage.allowed
        onPauseOrDispose { }
    }
    Column(
        Modifier.fillMaxSize().background(scheme.surface).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        FilledTonalIconButton(onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.padding(top = 12.dp)) { Icon(painterResource(R.drawable.ms_arrow_back), "Back") }
        Text("Hearth settings", Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp), scheme.onSurface, style = MaterialTheme.typography.displaySmallEmphasized)

        Heading("Homescreen")
        Setting(0, 6, R.drawable.ms_wallpaper, "Wallpaper", prefs.wallpaper.name) {
            context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.Show, MainActivity.ShowWallpapers))
        }
        Setting(1, 6, R.drawable.ic_vibration, "Bounce haptics", "A tap when shapes bump, stronger the more they squish", prefs.bounceHaptics) { prefs.bounceHaptics = !prefs.bounceHaptics }
        Setting(2, 6, R.drawable.ms_palette, "Colors from the song", "While PastaPlayer plays, everything takes on the cover's colors", prefs.songColors) { prefs.songColors = !prefs.songColors }
        Setting(3, 6, R.drawable.ms_text_fields, "App names", "Under the icons on the homescreen", prefs.appNames) { prefs.appNames = !prefs.appNames }
        Setting(4, 6, R.drawable.ms_auto_awesome, "Fill the dock", "Empty places get apps you open often", prefs.suggestions) { prefs.suggestions = !prefs.suggestions }
        Setting(5, 6, R.drawable.ms_touch_app, "Better suggestions", if (usage) "On. Hearth counts apps you open anywhere." else "Let Hearth see how often you open apps outside of it. That stays on your phone.") {
            context.open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        Heading("Weather")
        // With weather everywhere there's one more, and with sounds another.
        val more = if (prefs.weatherEverywhere) 1 else 0
        val count = 7 + more + if (prefs.weatherSounds) 1 else 0
        Setting(
            0, count, R.drawable.ic_place, "Place",
            when (val place = prefs.weatherPlace) {
                WeatherPlace.None -> "Pick one to see the weather"
                WeatherPlace.Here -> "Where you are"
                is WeatherPlace.At -> place.place.name
            },
        ) { context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.Show, MainActivity.ShowWeatherPlace)) }
        Setting(1, count, R.drawable.ms_wallpaper, "Pictures", if (prefs.weatherPictures) "The season and the weather, behind the widget" else "Off. The widget is glass, like PastaPlayer's.", prefs.weatherPictures) { prefs.weatherPictures = !prefs.weatherPictures }
        Setting(2, count, R.drawable.ic_rain, "Weather everywhere", "Rain, snow and the rest on the whole homescreen, not just the widget", prefs.weatherEverywhere) { prefs.weatherEverywhere = !prefs.weatherEverywhere }
        if (prefs.weatherEverywhere) {
            Setting(3, count, R.drawable.ms_water_drop, "Affects the wallpaper", "Rain fills their grooves and pools below. Snow, wind and thunder get to them too.", prefs.weatherShapes) { prefs.weatherShapes = !prefs.weatherShapes }
        }
        Picker(
            "Effect", R.drawable.ms_auto_awesome,
            prefs.weatherEffect.let { if (it == null) "Follows the real weather" else "Always ${it.label.lowercase()}. The temperature stays real." },
            listOf<Sky?>(null) + Sky.entries, prefs.weatherEffect, { it?.label ?: "Auto" }, groupShape(3 + more, count), { prefs.weatherEffect = it },
        ) { one, ink -> if (one == null) PickerIcon(R.drawable.ms_auto_awesome, ink) else WeatherIcon(one, true, Modifier.size(40.dp).clearAndSetSemantics { }) }
        Setting(4 + more, count, R.drawable.ic_vibration, "Haptics", "Light taps for raindrops, a rumble for thunder", prefs.weatherHaptics) { prefs.weatherHaptics = !prefs.weatherHaptics }
        Setting(5 + more, count, R.drawable.ic_sound, "Sounds", "Rain and thunder on the homescreen. Quiet while music plays, and on silent.", prefs.weatherSounds) { prefs.weatherSounds = !prefs.weatherSounds }
        if (prefs.weatherSounds) VolumeBar(prefs, groupShape(6 + more, count))
        Column(Modifier.fillMaxWidth().clip(groupShape(count - 1, count)).background(scheme.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SmallIcon(R.drawable.ic_sun)
                Text("Degrees", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            }
            Choices(TempUnit.entries, prefs.weatherUnit, { it.label }, { prefs.weatherUnit = it })
        }

        Heading("Seasons")
        val today = remember { LocalDate.now() }
        val season = Season.at(today, hearth.weather.weather?.place?.latitude ?: 45.0)
        val country = LocalConfiguration.current.locales[0].country
        val holiday = Holiday.on(today, country)
        Picker(
            "Shapes", R.drawable.ic_sun,
            when (val it = prefs.season) {
                Pick.Auto -> "They go with the season. It's ${season.name.lowercase()}."
                Pick.Off -> "Always the same, all year"
                is Pick.Always -> "Always ${it.it.name.lowercase()}, in the weather picture too"
            },
            listOf(Pick.Auto, Pick.Off) + Season.entries.map { Pick.Always(it) }, prefs.season, { it.name { it.name } }, groupShape(0, 2), { prefs.season = it },
        ) { one, ink -> CostumeIcon(one.or { null }?.let { costumes(it, null) }, null, one, ink) }
        Picker(
            "Holidays", R.drawable.ic_party,
            when (val it = prefs.holiday) {
                Pick.Auto -> if (holiday == null) "Decorations on special days" else "It's ${holiday.label}!"
                Pick.Off -> "No decorations"
                is Pick.Always -> "Always ${it.it.label}"
            },
            listOf(Pick.Auto, Pick.Off) + Holiday.entries.map { Pick.Always(it) }, prefs.holiday, { it.name { it.label } }, groupShape(1, 2), { prefs.holiday = it },
        ) { one, ink -> CostumeIcon(one.or { null }?.let { costumes(null, it) }, one.or { null }, one, ink) }

        Heading("Glass")
        val rows = if (prefs.liquidGlass) 5 else 3
        GlassPreview(prefs, groupShape(0, rows))
        Setting(
            1, rows, R.drawable.ms_ac_unit, "Frosted glass",
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Blurs what's behind it" else "Needs Android 12", prefs.frostedGlass,
        ) { prefs.frostedGlass = !prefs.frostedGlass }
        Setting(
            2, rows, R.drawable.ms_water_drop, "Liquid glass",
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> if (prefs.frostedGlass) "Bends what's behind it at the edges" else "Clear, and bends what's behind it at the edges"
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "Clear. Bending needs Android 13."
                else -> "Needs Android 12"
            },
            prefs.liquidGlass,
        ) { prefs.liquidGlass = !prefs.liquidGlass }
        if (prefs.liquidGlass) {
            Column(Modifier.fillMaxWidth().clip(groupShape(3, rows)).background(scheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 8.dp)) {
                // Frosted glass is never clear.
                if (!prefs.frostedGlass) Tuning("Clarity", prefs.glassClarity, 0f..1f) { prefs.glassClarity = it }
                Tuning("Bend", prefs.glassBend, 0f..2f) { prefs.glassBend = it }
            }
            Setting(4, rows, R.drawable.ic_rainbow, "Rainbow edges", "Splits the light where it bends", prefs.glassRainbow) { prefs.glassRainbow = !prefs.glassRainbow }
        }

        Heading("App tray")
        Column(Modifier.fillMaxWidth().clip(groupShape(0, 1)).background(scheme.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SmallIcon(R.drawable.ms_filter_list)
                Text("Sort by", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            }
            Choices(TraySort.entries, hearth.layout.sort, { it.label }, hearth.layout::sortBy)
        }

        Heading("Hearth")
        Setting(0, 3, R.drawable.ms_home, "Homescreen app", "Choose which one your phone uses") { openHomeSettings(context) }
        Setting(1, 3, R.drawable.ms_restart_alt, "Start over", "Clear the homescreen, the dock and the tray's order") { asking = true }
        Setting(2, 3, R.drawable.ms_info, "Hearth ${BuildConfig.VERSION_NAME}", "App info") {
            context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Start over?") },
        text = { Text("This clears your homescreen, dock and tray order. It can't be undone. Your apps stay.") },
        confirmButton = {
            TextButton({
                hearth.layout.items.forEach(hearth.widgets::remove)
                hearth.layout.startOver(hearth.apps)
                asking = false
            }) { Text("Start over") }
        },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
    )
}

/** How loud the rain is. It's heard while it's being changed, and a moment after. */
@Composable
private fun VolumeBar(prefs: Prefs, shape: RoundedCornerShape) {
    var changes by remember { mutableIntStateOf(0) }
    var heard by remember { mutableStateOf(false) }
    LaunchedEffect(changes) {
        if (changes == 0) return@LaunchedEffect
        heard = true
        delay(2_000)
        heard = false
    }
    val still = remember { mutableFloatStateOf(0f) }
    WeatherSounds(prefs.weatherEffect?.takeIf { it.rainy } ?: Sky.Rain, still, heard, prefs.weatherVolume)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Tuning("Volume", prefs.weatherVolume, 0f..1f) {
            prefs.weatherVolume = it
            changes++
        }
    }
}

private fun <T> Pick<T>.name(of: (T) -> String) = when (this) {
    Pick.Auto -> "Auto"
    Pick.Off -> "Off"
    is Pick.Always -> of(it)
}

/** The first of [costumes] as a picture, or a sign for automatic and off. */
@Composable
private fun CostumeIcon(costumes: List<Costume>?, holiday: Holiday?, pick: Pick<*>, ink: Color) {
    val costume = costumes?.firstOrNull() ?: return PickerIcon(if (pick == Pick.Off) R.drawable.ms_close else R.drawable.ms_auto_awesome, ink)
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    Canvas(Modifier.size(40.dp).padding(2.dp)) {
        scale(size.width, size.height, Offset.Zero) { with(costume) { paint(Look(0, 1f, light, holiday, 0f)) } }
    }
}

@Composable
private fun PickerIcon(@DrawableRes icon: Int, ink: Color) =
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(28.dp), ink) }

/** A row of [all] to pick one of, each with a picture. */
@Composable
private fun <T> Picker(
    name: String, @DrawableRes icon: Int, about: String, all: List<T>, now: T, label: (T) -> String, shape: RoundedCornerShape, onPick: (T) -> Unit,
    picture: @Composable (T, Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHigh).padding(vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            SmallIcon(icon)
            Column {
                Text(name, style = type.titleMedium, color = scheme.onSurface)
                Text(about, style = type.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
            for (one in all) {
                val on = one == now
                val press = remember { MutableInteractionSource() }
                Column(
                    Modifier.pressSquish(press).clip(RoundedCornerShape(pressedCorner(press, if (on) 28.dp else 16.dp)))
                        .background(if (on) scheme.primary else scheme.surfaceContainerHighest)
                        .selectable(on, press, LocalIndication.current, role = Role.RadioButton) { onPick(one) }
                        .widthIn(min = 76.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
                ) {
                    val ink = if (on) scheme.onPrimary else scheme.onSurface
                    picture(one, ink)
                    Text(label(one), style = type.labelLarge, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** The glass as it is now, over the wallpaper. */
@Composable
private fun GlassPreview(prefs: Prefs, shape: RoundedCornerShape) {
    val under = rememberFrost()
    Box(Modifier.fillMaxWidth().height(168.dp).clip(shape), contentAlignment = Alignment.Center) {
        BouncingShapes(
            Modifier.fillMaxSize().then(if (under != null) Modifier.layerBackdrop(under) else Modifier).background(MaterialTheme.colorScheme.surfaceContainerLowest),
            motion = prefs.wallpaper, config = prefs.tuning(prefs.wallpaper), sizeScale = 0.5f,
        )
        Box(
            Modifier.fillMaxWidth(0.7f).height(88.dp).frosted(under, RoundedCornerShape(32.dp), MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    under == null -> "Solid"
                    prefs.liquidGlass && prefs.frostedGlass -> "Frosted liquid"
                    prefs.liquidGlass -> "Liquid"
                    else -> "Frosted"
                },
                style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 6.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)

/** Row [i] of a group of [n]. With [on] it's a switch. */
@Composable
private fun Setting(i: Int, n: Int, @DrawableRes icon: Int, name: String, about: String, on: Boolean? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressSquish(press, 0.98f).clip(groupShape(i, n)).background(scheme.surfaceContainerHigh)
            .clickable(press, LocalIndication.current, role = if (on == null) Role.Button else Role.Switch, onClick = onClick)
            .padding(16.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        SmallIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        if (on != null) Switch(on, null)
    }
}
