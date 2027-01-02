@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import com.rigatoni534.hearth.wallpaper.BackPreview
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.weather.WeatherActivity
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.MainActivity
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.GlassTint
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.better.BetterIcon
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.Arrive
import com.rigatoni534.hearth.home.GridSize
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.home.IconAndName
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.home.TraySort
import com.rigatoni534.hearth.home.openHomeSettings
import com.rigatoni534.hearth.panels.FormPicker
import com.rigatoni534.hearth.panels.Tuning
import com.rigatoni534.hearth.panels.aboutForm
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.seasons.Costume
import com.rigatoni534.hearth.seasons.Holiday
import com.rigatoni534.hearth.seasons.Look
import com.rigatoni534.hearth.seasons.Pick
import com.rigatoni534.hearth.search.WebEngine
import com.rigatoni534.hearth.seasons.costumes
import com.rigatoni534.hearth.seasons.or
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.LocalUnderIcons
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.isTablet
import com.rigatoni534.hearth.update.UpdateCard
import com.rigatoni534.hearth.update.about
import com.rigatoni534.hearth.ui.rememberFrost
import com.rigatoni534.hearth.weather.Season
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherSounds
import java.time.LocalDate
import kotlinx.coroutines.delay

/** What's in each of the settings' menus. */
@Composable
internal fun PartContent(part: Part) {
    val hearth = LocalContext.current.hearth
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        when (part) {
            Part.Home -> HomePart(hearth)
            Part.Icons -> IconsPart(hearth)
            Part.Dock -> DockPart(hearth)
            Part.Search -> SearchPart(hearth)
            Part.News -> NewsPart(hearth)
            Part.Saver -> SaverPart(hearth)
            Part.Look -> LookPart(hearth)
            Part.Glass -> GlassPart(hearth.prefs)
            Part.Weather -> WeatherPart(hearth.prefs)
            Part.Better -> BetterPart(hearth)
            Part.Hearth -> HearthPart(hearth)
        }
    }
}

@Composable
private fun HomePart(hearth: HearthApp) {
    val prefs = hearth.prefs
    val context = LocalContext.current
    val rows = if (prefs.appNames) 6 else 5
    GridSettings(hearth.layout, groupShape(0, rows))
    Setting(1, rows, R.drawable.ms_text_fields, "App names", "Under the icons on the homescreen", prefs.appNames) { prefs.appNames = !prefs.appNames }
    if (prefs.appNames) Block(2, rows) { Stepper("Name size", prefs.homeText, Prefs.TextSizes) { prefs.homeText = it } }
    Setting(rows - 3, rows, R.drawable.ic_pages, "Pages", "Add, reorder and remove them, and pick your home page") {
        context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.Show, MainActivity.ShowPages))
    }
    Block(rows - 2, rows) {
        BlockTitle(R.drawable.ms_auto_awesome, "When it opens")
        Choices(Arrive.entries, prefs.arrival, { it.label }, { prefs.arrival = it })
    }
    Setting(rows - 1, rows, R.drawable.ic_up, "Make way for recent apps", "Everything steps back when you swipe up and hold", prefs.recents) { prefs.recents = !prefs.recents }
    Text(
        "Swipe sideways for more pages. Hold something at the side of the screen to move it to the next page, or to a new one.",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
}

/** How every icon looks, over the wallpaper. */
@Composable
private fun IconsPart(hearth: HearthApp) {
    val prefs = hearth.prefs
    val rows = if (prefs.glassIcons) 4 else 3
    val under = rememberFrost()
    Box(Modifier.fillMaxWidth().height(148.dp).clip(groupShape(0, rows)), contentAlignment = Alignment.Center) {
        BackPreview(Modifier.fillMaxSize().then(if (under != null) Modifier.layerBackdrop(under) else Modifier).background(MaterialTheme.colorScheme.surfaceContainerLowest))
        val home = hearth.layout.items.map { it.key }.toSet()
        val some = remember(hearth.apps.apps) { hearth.apps.apps.sortedBy { it.key !in home }.take(4) }
        CompositionLocalProvider(LocalUnderIcons provides under) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clearAndSetSemantics { }) {
                for (app in some) IconAndName(app.label.takeIf { prefs.appNames }, Modifier.weight(1f), prefs.homeText) { IconImage(app) }
            }
        }
    }
    FormPicker(prefs.iconForm, IconForm.entries, aboutForm(prefs.iconForm), 1, rows) { prefs.iconForm = it ?: IconForm.Circle }
    Setting(
        2, rows, R.drawable.ms_water_drop, "Liquid glass icons",
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Hearth makes them out of your apps' own. They bend what's behind them." else "Hearth makes them out of your apps' own. Bending needs Android 13.",
        prefs.glassIcons,
    ) { prefs.glassIcons = !prefs.glassIcons }
    if (prefs.glassIcons) Block(3, rows) {
        BlockTitle(R.drawable.ms_palette, "Glass")
        Choices(GlassTint.entries, prefs.glassTint, { it.label }, { prefs.glassTint = it })
    }
    Text(
        "To change only one app, hold it and pick Customize. That's also where you can rename it, or give it a picture of your own.",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun DockPart(hearth: HearthApp) {
    val context = LocalContext.current
    val prefs = hearth.prefs
    val scheme = MaterialTheme.colorScheme
    var usage by remember { mutableStateOf(hearth.usage.allowed) }
    LifecycleResumeEffect(Unit) {
        usage = hearth.usage.allowed
        onPauseOrDispose { }
    }
    Setting(0, 4, R.drawable.ms_auto_awesome, "Fill the dock", "Empty places get apps you open often", prefs.suggestions) { prefs.suggestions = !prefs.suggestions }
    Setting(1, 4, R.drawable.ms_touch_app, "Better suggestions", if (usage) "On. Hearth counts apps you open anywhere." else "Let Hearth see how often you open apps outside of it. That stays on your ${if (isTablet()) "tablet" else "phone"}.") {
        context.open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
    Block(2, 4) {
        BlockTitle(R.drawable.ms_filter_list, "Sort the tray by")
        Choices(TraySort.entries, hearth.layout.sort, { it.label }, hearth.layout::sortBy)
    }
    Block(3, 4) { Stepper("Name size in the tray", prefs.trayText, Prefs.TextSizes) { prefs.trayText = it } }
    val hidden = hearth.apps.apps.filter { hearth.looks.of(it.key).hidden }
    if (hidden.isNotEmpty()) {
        Text("Hidden from the tray", Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp), scheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)
        hidden.forEachIndexed { i, app ->
            Row(
                Modifier.fillMaxWidth().clip(groupShape(i, hidden.size)).background(scheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 10.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                IconImage(app, size = 40.dp)
                Text(app.label, Modifier.weight(1f), scheme.onSurface, style = MaterialTheme.typography.titleMedium)
                TextButton({ hearth.looks.set(app.key, hearth.looks.of(app.key).copy(hidden = false)) }) { Text("Show") }
            }
        }
    }
}

@Composable
private fun LookPart(hearth: HearthApp) {
    val context = LocalContext.current
    val prefs = hearth.prefs
    val players = hearth.betters.players.isNotEmpty()
    val rows = if (players) 5 else 4
    Setting(0, rows, R.drawable.ms_wallpaper, "Wallpaper", prefs.back.nameFor(prefs)) {
        context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.Show, MainActivity.ShowWallpapers))
    }
    Setting(1, rows, R.drawable.ic_vibration, "Bounce haptics", "A tap when shapes bump, stronger the more they squish", prefs.bounceHaptics) { prefs.bounceHaptics = !prefs.bounceHaptics }
    if (players) Setting(2, rows, R.drawable.ms_palette, "Colors from the song", "While music plays, everything takes on the cover's colors", prefs.songColors) { prefs.songColors = !prefs.songColors }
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
        listOf(Pick.Auto, Pick.Off) + Season.entries.map { Pick.Always(it) }, prefs.season, { it.name { it.name } }, groupShape(rows - 2, rows), { prefs.season = it },
    ) { one, ink -> CostumeIcon(one.or { null }?.let { costumes(it, null) }, null, one, ink) }
    Picker(
        "Holidays", R.drawable.ic_party,
        when (val it = prefs.holiday) {
            Pick.Auto -> if (holiday == null) "Decorations on special days" else "It's ${holiday.label}!"
            Pick.Off -> "No decorations"
            is Pick.Always -> "Always ${it.it.label}"
        },
        listOf(Pick.Auto, Pick.Off) + Holiday.entries.map { Pick.Always(it) }, prefs.holiday, { it.name { it.label } }, groupShape(rows - 1, rows), { prefs.holiday = it },
    ) { one, ink -> CostumeIcon(one.or { null }?.let { costumes(null, it) }, one.or { null }, one, ink) }
    ColorsGroup(hearth)
}

private fun Back.nameFor(prefs: Prefs) = when (this) {
    Back.Moving -> prefs.wallpaper.name
    is Back.Art -> art.label
    is Back.Landscape -> season?.name ?: "The weather, live"
    is Back.Photo -> photo.name
    is Back.Own -> "Your picture"
    Back.Phone -> "The phone's"
}

@Composable
private fun GlassPart(prefs: Prefs) {
    val frost = if (prefs.frostedGlass) 2 else 0
    val rows = 3 + frost + if (prefs.liquidGlass) 2 else 0
    GlassPreview(prefs, groupShape(0, rows))
    Setting(
        1, rows, R.drawable.ms_ac_unit, "Frosted glass",
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Blurs what's behind it" else "Needs Android 12", prefs.frostedGlass,
    ) { prefs.frostedGlass = !prefs.frostedGlass }
    if (prefs.frostedGlass) {
        Block(2, rows) {
            Tuning("Tint", prefs.frostTint, 0.08f..0.85f) { prefs.frostTint = it }
            Tuning("Blur", prefs.frostBlur, 0.25f..2.5f) { prefs.frostBlur = it }
            Tuning("Sheen", prefs.frostMatte, 0f..1f) { prefs.frostMatte = it }
            Tuning("Grain", prefs.frostGrain, 0f..1f) { prefs.frostGrain = it }
            Tuning("Edge", prefs.frostEdge, 0f..1f) { prefs.frostEdge = it }
            if (!prefs.frostIsUsual) TextButton(prefs::resetFrost, ButtonDefaults.shapes()) { Text("Reset") }
        }
        Setting(3, rows, R.drawable.ms_auto_awesome, "High quality blur", "Smoother, but takes more battery and can stutter", prefs.frostSmooth) { prefs.frostSmooth = !prefs.frostSmooth }
    }
    Setting(
        2 + frost, rows, R.drawable.ms_water_drop, "Liquid glass",
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> if (prefs.frostedGlass) "Bends what's behind it at the edges" else "Clear, and bends what's behind it at the edges"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "Clear. Bending needs Android 13."
            else -> "Needs Android 12"
        },
        prefs.liquidGlass,
    ) { prefs.liquidGlass = !prefs.liquidGlass }
    if (prefs.liquidGlass) {
        Column(Modifier.fillMaxWidth().clip(groupShape(3 + frost, rows)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 8.dp)) {
            // Frosted glass is never clear.
            if (!prefs.frostedGlass) Tuning("Clarity", prefs.glassClarity, 0f..1f) { prefs.glassClarity = it }
            Tuning("Bend", prefs.glassBend, 0f..2f) { prefs.glassBend = it }
        }
        Setting(4 + frost, rows, R.drawable.ic_rainbow, "Rainbow edges", "Splits the light where it bends", prefs.glassRainbow) { prefs.glassRainbow = !prefs.glassRainbow }
    }
}

@Composable
private fun WeatherPart(prefs: Prefs) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // With weather everywhere there's one more, and with sounds another.
    val more = if (prefs.weatherEverywhere) 1 else 0
    val count = 7 + more + if (prefs.weatherSounds) 1 else 0
    val store = context.hearth.weather
    Setting(
        0, count, R.drawable.ic_place, if (store.places.size > 1) "Places" else "Place",
        if (store.places.isEmpty()) "Pick one to see the weather" else store.places.joinToString { store.of(it).name },
    ) { context.startActivity(WeatherActivity.intent(context, list = true)) }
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
    WeatherTells(prefs)
}

/** The weather's notifications. */
@Composable
private fun WeatherTells(prefs: Prefs) {
    val hearth = LocalContext.current.hearth
    val news = hearth.weatherNews
    val store = hearth.weather
    // What was being turned on when Android asked whether Hearth may send any.
    var turning by remember { mutableStateOf<(() -> Unit)?>(null) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) turning?.invoke()
        refused = !it
        turning = null
        news.plan()
    }
    fun turn(on: Boolean, set: (Boolean) -> Unit) {
        if (!on && !news.canTell && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            turning = { set(true) }
            ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            set(!on)
            news.plan()
        }
    }
    val any = news.wanted.isNotEmpty()
    val more = if (any && store.places.size > 1) 1 else 0
    val n = 4 + more + if (prefs.tellMorning) 1 else 0
    val at = if (prefs.tellMorning) 1 else 0
    Text("Notifications", Modifier.padding(start = 8.dp, top = 16.dp, bottom = 3.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)
    if (refused) Text("Android doesn't let Hearth send notifications. You can change that in Hearth's app info.", Modifier.padding(start = 8.dp, bottom = 6.dp), MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    Setting(0, n, R.drawable.ic_sun, "Morning forecast", "What the day brings, once a day", prefs.tellMorning) { turn(prefs.tellMorning) { prefs.tellMorning = it } }
    if (prefs.tellMorning) Block(1, n) {
        val clock24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Around", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                fun later(by: Int) {
                    prefs.tellAt = (prefs.tellAt + by).mod(24 * 60)
                    news.plan()
                }
                FilledTonalIconButton({ later(-30) }, IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ms_remove), "Earlier") }
                Text(java.time.LocalTime.of(prefs.tellAt / 60, prefs.tellAt % 60).format(java.time.format.DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm a")), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface)
                FilledTonalIconButton({ later(30) }, IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ms_add), "Later") }
            }
        }
    }
    Setting(1 + at, n, R.drawable.ic_rain, "Rain and snow", "Within the hour before it starts, by day", prefs.tellRain) { turn(prefs.tellRain) { prefs.tellRain = it } }
    Setting(2 + at, n, R.drawable.ic_thermometer, "Big changes", "Freezing nights, and much colder or warmer days", prefs.tellChanges) { turn(prefs.tellChanges) { prefs.tellChanges = it } }
    Setting(3 + at, n, R.drawable.ic_warning, "Warnings", "Official ones, from the US National Weather Service. Hearth looks every half hour, so don't rely on it in an emergency.", prefs.tellAlerts) { turn(prefs.tellAlerts) { prefs.tellAlerts = it } }
    if (more == 1) Block(n - 1, n) {
        BlockTitle(R.drawable.ic_place, "For")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (place in store.places) {
                val name = place.encode()
                val told = prefs.weatherTold.ifEmpty { setOf(store.home.where.encode()) }
                FilterChip(name in told, { if (name !in told) prefs.weatherTold = told + name else if (told.size > 1) prefs.weatherTold = told - name }, { Text(store.of(place).name) })
            }
        }
    }
}

@Composable
private fun HearthPart(hearth: HearthApp) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    val updates = hearth.updates
    LifecycleResumeEffect(updates) {
        updates.back()
        onPauseOrDispose { }
    }
    if (updates.release != null) UpdateCard(updates, null, Modifier.padding(bottom = 12.dp), notes = true)
    Setting(0, 5, R.drawable.ms_home, "Homescreen app", "Choose which one your ${if (isTablet()) "tablet" else "phone"} uses") { openHomeSettings(context) }
    Setting(1, 5, R.drawable.ic_update, "Look for updates", updates.about()) { updates.look() }
    Setting(2, 5, R.drawable.ms_auto_awesome, "Look by itself", "Every few hours, on GitHub. You decide when to install.", hearth.prefs.updatesAlone) { hearth.prefs.updatesAlone = !hearth.prefs.updatesAlone }
    Setting(3, 5, R.drawable.ms_restart_alt, "Start over", "Clear the homescreen, the dock and the tray's order") { asking = true }
    Setting(4, 5, R.drawable.ms_info, "Hearth ${BuildConfig.VERSION_NAME}", "App info") {
        context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Start over?") },
        text = { Text("This clears every page, the dock and the tray's order, and puts the grid back to its usual size. It can't be undone. Your apps stay.") },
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

/** What the tray's search looks through. What needs Android's permission asks for it here, and never while searching. */
@Composable
private fun SearchPart(hearth: HearthApp) {
    val prefs = hearth.prefs
    val context = LocalContext.current
    // Android's own page for files doesn't tell when it's done.
    var files by remember { mutableStateOf(hearth.search.canRead) }
    LifecycleResumeEffect(Unit) {
        files = hearth.search.canRead
        onPauseOrDispose { }
    }
    val people = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { prefs.searchPeople = it }
    val oldFiles = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { files = it }
    Block(0, 3) {
        BlockTitle(R.drawable.ic_globe, "Suggestions from the web")
        Choices(WebEngine.entries, prefs.searchWeb, { it.label }, { prefs.searchWeb = it })
        Text(
            if (prefs.searchWeb == WebEngine.Off) "What you type stays on your phone until you search for it." else "What you type goes to ${prefs.searchWeb.label}, letter by letter. They open in your browser.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
    }
    val reads = prefs.searchFiles && files
    Setting(1, 3, R.drawable.ic_file, "Files", if (prefs.searchFiles && !files) "Android still has to allow it. Tap to do that." else "By name. Nothing leaves your phone.", reads) {
        prefs.searchFiles = !reads
        if (prefs.searchFiles && !files) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.open(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null)))
            else oldFiles.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    val sees = prefs.searchPeople && hearth.search.canCall
    Setting(2, 3, R.drawable.ic_person, "People", "From your contacts, with a button to call them", sees) {
        if (sees) prefs.searchPeople = false else if (hearth.search.canCall) prefs.searchPeople = true else people.launch(android.Manifest.permission.READ_CONTACTS)
    }
    Text(
        "Apps, their shortcuts and settings are always searched. It also does sums (15% of 80), units (5 mi to km), the time in other places, timers, alarms and the flashlight.",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
}

/** The apps that registered Better Widgets, and whether they're allowed. */
@Composable
private fun BetterPart(hearth: HearthApp) {
    val betters = hearth.betters
    val context = LocalContext.current
    val apps = betters.apps
    val rows = apps.size + 2
    Setting(0, rows, R.drawable.ms_add, "Add a widget", "Hearth's own, and those of your apps") {
        context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.Show, MainActivity.ShowWidgets))
    }
    for ((i, app) in apps.withIndex()) {
        val on = betters.allowed(app.name)
        val names = app.widgets.joinToString { if (it.service != null) "What's playing" else it.label }
        Setting(i + 1, rows, { BetterIcon(app.widgets[0], 32.dp) }, app.label, if (on) names else "Off · $names", on) {
            betters.set(app.name, if (on) Betters.Access.Blocked else Betters.Access.Allowed)
        }
    }
    Setting(rows - 1, rows, R.drawable.ms_info, "Make your own", "Any app can have Better Widgets. Here's how.") {
        context.open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rigatoni534/Hearth/tree/betterwidgets")))
    }
    Text(
        "Apps with Better Widgets show up here by themselves. They can't show anything until you allow them.",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
}

/** How many places there are, with the first page as it'll be. */
@Composable
private fun GridSettings(layout: HomeLayout, shape: RoundedCornerShape) {
    val tablet = isTablet()
    val size = layout.size
    val usual = GridSize.usual(tablet)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        GridPreview(layout, tablet, Modifier.padding(bottom = 8.dp))
        Stepper("Columns", size.columns, GridSize.columns(tablet)) { layout.resizeGrid(size.copy(columns = it)) }
        Stepper("Rows", size.rows, GridSize.rows) { layout.resizeGrid(size.copy(rows = it)) }
        Stepper("Dock", size.dock, GridSize.dock(tablet)) { layout.resizeGrid(size.copy(dock = it)) }
        TextButton({ layout.resizeGrid(usual) }, Modifier.align(Alignment.End), enabled = size != usual) { Text("Reset") }
    }
}

/** The home page, small: a dot for each empty place, and what's on it in the theme's colors. */
@Composable
private fun GridPreview(layout: HomeLayout, tablet: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val size = layout.size
    val columns by animateFloatAsState(size.columns.toFloat(), spring, label = "columns")
    val rows by animateFloatAsState(size.rows.toFloat(), spring, label = "rows")
    val places by animateFloatAsState(size.dock.toFloat(), spring, label = "dock")
    val screen = LocalConfiguration.current
    val shape = RoundedCornerShape(20.dp)
    Canvas(
        modifier.then(if (tablet && screen.screenWidthDp > screen.screenHeightDp) Modifier.fillMaxWidth(0.8f) else Modifier.height(260.dp))
            .aspectRatio(screen.screenWidthDp.toFloat() / screen.screenHeightDp).clip(shape).background(scheme.surface),
    ) {
        val pad = 8.dp.toPx()
        val bar = 20.dp.toPx()
        val wide = this.size.width - pad * 2
        val low = this.size.height - pad
        val dockWide = if (tablet) wide * 0.56f else wide
        val dockTop = low - bar - if (tablet) 0f else bar * 0.75f + pad / 2
        val dockLeft = pad + wide - dockWide
        fun pill(color: Color, x: Float, y: Float, w: Float, h: Float) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(minOf(w, h, 16.dp.toPx()) / 2))
        // The search bar, then the dock.
        if (tablet) pill(scheme.surfaceContainerHighest, pad, low - bar * 0.875f, wide - dockWide - pad / 2, bar * 0.75f)
        else pill(scheme.surfaceContainerHighest, pad, low - bar * 0.75f, wide, bar * 0.75f)
        pill(scheme.surfaceContainerHighest, dockLeft, dockTop, dockWide, bar)
        val dock = layout.items.filter { it.place == HomeItem.Place.Dock }.map { it.x }
        for (i in 0 until size.dock) {
            val w = dockWide / places
            drawCircle(if (i in dock) scheme.primary else scheme.outlineVariant, if (i in dock) minOf(w, bar) * 0.34f else 2.dp.toPx(), Offset(dockLeft + (i + 0.5f) * w, dockTop + bar / 2))
        }
        val cell = Size(wide / columns, (dockTop - pad * 1.5f) / rows)
        val here = layout.items.filter { it.place == HomeItem.Place.Grid && it.page == layout.start }
        for (y in 0 until size.rows) for (x in 0 until size.columns) {
            if (here.none { x in it.x until it.x + it.w && y in it.y until it.y + it.h }) {
                drawCircle(scheme.outlineVariant, 2.dp.toPx(), Offset(pad + (x + 0.5f) * cell.width, pad + (y + 0.5f) * cell.height))
            }
        }
        for (item in here) {
            val at = Offset(pad + item.x * cell.width, pad + item.y * cell.height)
            if (item.isIcon) drawCircle(scheme.primary, minOf(cell.width, cell.height) * 0.34f, at + Offset(cell.width / 2, cell.height / 2))
            else pill(scheme.primaryContainer, at.x + 2.dp.toPx(), at.y + 2.dp.toPx(), item.w * cell.width - 4.dp.toPx(), item.h * cell.height - 4.dp.toPx())
        }
    }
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

/** The glass as it is now, over the wallpaper. */
@Composable
private fun GlassPreview(prefs: Prefs, shape: RoundedCornerShape) {
    val under = rememberFrost()
    Box(Modifier.fillMaxWidth().height(168.dp).clip(shape), contentAlignment = Alignment.Center) {
        BackPreview(Modifier.fillMaxSize().then(if (under != null) Modifier.layerBackdrop(under) else Modifier).background(MaterialTheme.colorScheme.surfaceContainerLowest))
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
