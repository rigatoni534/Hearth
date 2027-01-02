@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.HomeRole
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.saver.SaverBack
import com.rigatoni534.hearth.saver.SaverPiece
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.theme.ColorStyle
import com.rigatoni534.hearth.theme.ColorsFrom
import com.rigatoni534.hearth.update.about
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.WeatherPlace
import kotlinx.coroutines.launch

private enum class Part(val label: String, @DrawableRes val icon: Int) {
    Homescreen("Homescreen", R.drawable.ms_home), Look("Look", R.drawable.ms_palette), Widgets("Widgets", R.drawable.ms_extension),
    Weather("Weather", R.drawable.ic_rain), Saver("Screensaver", R.drawable.ic_tv), About("TV and about", R.drawable.ms_info)
}

/** Settings and everything else: the parts on the left, what's in one on the right. */
@Composable
internal fun MoreTab(role: HomeRole) {
    var part by rememberSaveable { mutableStateOf(Part.Homescreen) }
    val parts = remember { Part.entries.associateWith { FocusRequester() } }
    // Things that are changed in Android's settings.
    var looks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        looks++
        onPauseOrDispose { }
    }
    Row(Modifier.fillMaxSize().padding(start = SideRoom, end = SideRoom, top = 18.dp), Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(220.dp).focusProperties { onEnter = { parts.getValue(part).requestFocus() } }.focusGroup(), Arrangement.spacedBy(8.dp)) {
            for (one in Part.entries) Pill(
                one.label, Modifier.fillMaxWidth().focusRequester(parts.getValue(one)).onFocusChanged { if (it.isFocused) part = one }, one.icon, on = one == part, role = Role.Tab, height = 52.dp,
            ) { part = one }
        }
        key(part) {
            Column(
                // Room for what grows when it's reached.
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).focusRestorer().focusGroup().padding(horizontal = 12.dp).padding(top = 6.dp, bottom = 40.dp),
                Arrangement.spacedBy(3.dp),
            ) {
                when (part) {
                    Part.Homescreen -> HomescreenPart(role, looks)
                    Part.Look -> LookPart()
                    Part.Widgets -> WidgetsPart()
                    Part.Weather -> WeatherPart()
                    Part.Saver -> SaverPart(looks)
                    Part.About -> AboutPart()
                }
            }
        }
    }
}

/** Rows that come and go: each gets to know where it is, for its corners. */
private class Rows {
    val all = ArrayList<@Composable (Int, Int) -> Unit>()
    fun add(row: @Composable (Int, Int) -> Unit) = all.add(row)
}

@Composable
private fun Group(rows: Rows.() -> Unit) {
    val all = Rows().apply(rows).all
    all.forEachIndexed { i, row -> row(i, all.size) }
}

@Composable
private fun Space(name: String) = Text(name, Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMediumEmphasized)

@Composable
private fun ColumnScope.HomescreenPart(role: HomeRole, looks: Int) {
    val context = LocalContext.current
    val tv = context.tv
    val prefs = context.hearth.prefs
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<String?>(null) }
    val button = remember(looks) { HomeButton.isOn(context) }
    Group {
        if (!role.held) add { i, n -> Row(i, n, R.drawable.ms_home, "Set as homescreen", "So the TV knows Hearth is one") { role.ask() } }
        add { i, n ->
            Row(
                i, n, R.drawable.ms_touch_app, "Home button",
                if (button) "Opens Hearth. Hold it for quick settings." else "Opens Google TV now. Turn on \"Hearth: Home button\" under Services to change that.", button,
            ) { context.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        }
        add { i, n -> Row(i, n, R.drawable.ic_star, "Favorites", if (tv.favorites.isEmpty()) "None yet" else tv.favoriteApps.joinToString { it.name }.ifEmpty { "None yet" }) { open = "favorites" } }
    }
    Space("At the top")
    Group {
        add { i, n -> Options(i, n, R.drawable.ms_text_fields, "Name and logo", Brand.entries.map { it to it.label }, tv.brand) { tv.brand = it } }
        if (tv.brand == Brand.Own) {
            add { i, n -> Row(i, n, R.drawable.ic_edit, "What it says", tv.brandName.ifEmpty { "Nothing yet" }) { open = "name" } }
            add { i, n -> Row(i, n, R.drawable.ic_picture, "Picture", if (tv.brandPicture.isEmpty()) "Send one from your phone" else "Yours. OK sends another one.") { open = "picture" } }
            if (tv.brandPicture.isNotEmpty()) add { i, n -> Row(i, n, R.drawable.ic_delete, "Remove the picture", "Just the name") { scope.launch { tv.keepBrand(context, null) } } }
        }
    }
    Space("Apps")
    Group {
        add { i, n -> Options(i, n, R.drawable.ic_apps, "App pictures", listOf(false to "Banners", true to "Icons"), tv.square, if (tv.square) "Square, like on a phone" else "Wide, made for TVs") { tv.square = it } }
        if (tv.square) add { i, n -> Options(i, n, R.drawable.ic_shapes, "Icon shape", IconForm.entries.map { it to it.label }, tv.form) { tv.form = it } }
        add { i, n -> Row(i, n, R.drawable.ms_text_fields, "App names", if (tv.square) "Under the icons in Apps" else "Under the banners in Apps", prefs.appNames) { prefs.appNames = !prefs.appNames } }
    }
    Space("Sounds")
    Group {
        add { i, n -> Options(i, n, R.drawable.ic_sound, "Menu sounds", MenuSound.entries.map { it to it.label }, tv.sounds, "When you go through the menus with the remote") { tv.sounds = it } }
        if (tv.sounds != MenuSound.Off) add { i, n -> Options(i, n, R.drawable.ic_sound, "Volume", listOf(0.3f, 0.45f, 0.6f, 0.8f, 1f).map { it to "${Math.round(it * 100)}%" }, tv.soundVolume) { tv.soundVolume = it } }
    }
    when (open) {
        "favorites" -> FavoritesPicker { open = null }
        "name" -> NameIt { open = null }
        "picture" -> FromPhone("Your own logo", 512, clear = true, onGone = { open = null }) { picture -> scope.launch { tv.keepBrand(context, picture); open = null } }
    }
}

@Composable
private fun ColumnScope.LookPart() {
    val context = LocalContext.current
    val tv = context.tv
    val prefs = context.hearth.prefs
    val back = prefs.back
    var picking by remember { mutableStateOf(false) }
    Group {
        add { i, n ->
            Row(
                i, n, R.drawable.ms_wallpaper, "Wallpaper",
                when (back) {
                    is Back.Art -> back.art.label
                    is Back.Landscape -> back.season?.let { "${it.name} landscape" } ?: "Live weather landscape"
                    is Back.Photo -> back.photo.name
                    is Back.Own -> "Your own picture"
                    else -> "Moving shapes"
                },
            ) { picking = true }
        }
        if (back == Back.Moving) {
            add { i, n -> Options(i, n, R.drawable.ic_shapes, "Shapes", listOf(0 to "None", 4 to "A few", 7 to "Some", 11 to "Many"), tv.shapes) { tv.shapes = it } }
            add { i, n -> Options(i, n, R.drawable.ms_auto_awesome, "How they move", listOf(ShapeMotion.Float, ShapeMotion.Bounce, ShapeMotion.Spin).map { it to it.name }, prefs.wallpaper) { prefs.wallpaper = it } }
        } else if (back !is Back.Art) add { i, n -> Options(i, n, R.drawable.ic_eye, "Darker", listOf(0f, 0.15f, 0.3f, 0.5f).map { it to if (it == 0f) "No" else "${Math.round(it * 100)}%" }, prefs.backDim) { prefs.backDim = it } }
    }
    Space("Colors")
    Group {
        add { i, n ->
            Options(
                i, n, R.drawable.ms_palette, "Colors from", ColorsFrom.entries.map { it to if (it == ColorsFrom.Phone) "This TV" else it.label }, prefs.colors,
                when (prefs.colors) {
                    ColorsFrom.Phone -> "Whatever Android uses here"
                    ColorsFrom.Back -> if (back.pictured) "The main color of your wallpaper" else "Needs a photo as your wallpaper"
                    ColorsFrom.Own -> "One color, and Material makes the rest"
                },
            ) { prefs.colors = it }
        }
        if (prefs.colors == ColorsFrom.Own) add { i, n -> Options(i, n, R.drawable.ms_palette, "Color") { Seeds(prefs.ownColor) { prefs.ownColor = it } } }
        if (prefs.colors != ColorsFrom.Phone) add { i, n -> Options(i, n, R.drawable.ms_auto_awesome, "Style", ColorStyle.entries.map { it to it.label }, prefs.colorStyle) { prefs.colorStyle = it } }
        add { i, n -> Row(i, n, R.drawable.ms_music_note_fill, "Colors from the song", "While music plays on this TV", prefs.songColors) { prefs.songColors = !prefs.songColors } }
    }
    if (picking) TvWallpapers { picking = false }
}

/** What's on the homescreen above the favorites, and which apps may be there. */
@Composable
private fun ColumnScope.WidgetsPart() {
    val context = LocalContext.current
    val tv = context.tv
    val betters = context.hearth.betters
    LaunchedEffect(Unit) { betters.look() }
    val music = betters.apps.filter { it.plays }
    val others = betters.apps.flatMap { it.widgets }.filter { it.service == null && betters.access(it.app) != Betters.Access.Blocked }
    Group {
        add { i, n -> Row(i, n, R.drawable.ms_extension, "Show widgets", if (tv.showWidgets) "Above your favorites. Three fit next to each other." else "Hidden. There's more to see of the wallpaper.", tv.showWidgets) { tv.showWidgets = !tv.showWidgets } }
        if (tv.showWidgets) {
            if (music.isNotEmpty()) add { i, n -> (TvState.Playing in tv.widgets).let { on -> Row(i, n, R.drawable.ms_music_note_fill, "What's playing", "The song, its lyrics and the buttons", on) { tv.show(TvState.Playing, !on) } } }
            add { i, n -> (TvState.Weather in tv.widgets).let { on -> Row(i, n, R.drawable.ic_rain, "Weather", "OK on it opens the whole forecast", on) { tv.show(TvState.Weather, !on) } } }
            for (kind in others) add { i, n ->
                val on = kind.key in tv.widgets && betters.allowed(kind.app)
                Row(i, n, R.drawable.ms_extension, kind.label, if (kind.label == kind.appLabel) kind.about else "From ${kind.appLabel}", on) {
                    if (on) { tv.show(kind.key, false); betters.removed(itemOf(kind.key)) }
                    else if (betters.allowed(kind.app)) { tv.show(kind.key, true); betters.added(itemOf(kind.key)) }
                    else betters.ask(kind)
                }
            }
        }
    }
    Space("Apps that may show something")
    if (betters.apps.isEmpty()) Text("Apps with Better Widgets show up here by themselves.", Modifier.padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    Group {
        for (app in betters.apps) add { i, n ->
            val on = betters.allowed(app.name)
            Row(i, n, if (app.plays) R.drawable.ms_music_note_fill else R.drawable.ms_extension, app.label, if (on) app.widgets.joinToString { if (it.service != null) "What's playing" else it.label } else "Off. Hearth doesn't talk to it.", on) {
                betters.set(app.name, if (on) Betters.Access.Blocked else Betters.Access.Allowed)
            }
        }
    }
}

@Composable
private fun ColumnScope.WeatherPart() {
    val context = LocalContext.current
    val tv = context.tv
    val prefs = context.hearth.prefs
    var picking by remember { mutableStateOf(false) }
    val n = if (prefs.weatherSounds) 7 else 6
    Row(
        0, n, R.drawable.ic_place, "Places",
        if (prefs.weatherPlace == WeatherPlace.None) "Pick one to see the weather" else context.hearth.weather.run { (listOf(home) + places.map(::of).filter { it !== home }).joinToString { it.name } },
    ) { picking = true }
    Row(1, n, R.drawable.ic_rain, "Weather everywhere", "Rain, snow, fog and lightning over the whole homescreen", tv.everywhere) { tv.everywhere = !tv.everywhere }
    Options(2, n, R.drawable.ms_auto_awesome, "Effect", listOf<Pair<Sky?, String>>(null to "Real weather") + Sky.entries.map { it to it.label }, prefs.weatherEffect) { prefs.weatherEffect = it }
    Row(3, n, R.drawable.ic_sound, "Sounds", "Rain and thunder. Quiet while something else plays.", prefs.weatherSounds) { prefs.weatherSounds = !prefs.weatherSounds }
    if (prefs.weatherSounds) Options(4, n, R.drawable.ic_sound, "Volume", listOf(0.25f, 0.5f, 0.7f, 1f).map { it to "${Math.round(it * 100)}%" }, prefs.weatherVolume) { prefs.weatherVolume = it }
    Row(n - 2, n, R.drawable.ms_wallpaper, "Picture", "The season and the weather, behind the widget", prefs.weatherPictures) { prefs.weatherPictures = !prefs.weatherPictures }
    Options(n - 1, n, R.drawable.ic_sun, "Degrees", TempUnit.entries.map { it to it.label }, prefs.weatherUnit) { prefs.weatherUnit = it }
    if (picking) TvPlaces { picking = false }
}

@Composable
private fun ColumnScope.SaverPart(looks: Int) {
    val context = LocalContext.current
    val tv = context.tv
    var showing by remember { mutableStateOf(false) }
    var on by remember(looks) { mutableStateOf(ScreensaverService.isOn(context)) }
    var allowed by remember(looks) { mutableStateOf(mayKnowWifi(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = mayKnowWifi(context)
        rememberWifi(context)
    }
    val can = ScreensaverService.canSet(context)
    val n = 10
    Row(0, n, R.drawable.ms_play_arrow_fill, "Show it now", "Any button brings you back") { showing = true }
    Row(
        1, n, R.drawable.ic_tv, "Use as the TV's screensaver",
        when {
            on == true -> if (can) "On, instead of Google TV's" else "On, instead of Google TV's. Only a computer can change it back."
            can -> "Instead of Google TV's"
            else -> "Google TV has no page for this. From a computer: adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
        },
        on == true,
    ) {
        if (can) {
            ScreensaverService.set(context, on != true)
            on = ScreensaverService.isOn(context)
        } else Toast.makeText(context, "This needs a computer once. The command's in the description.", Toast.LENGTH_LONG).show()
    }
    Options(2, n, R.drawable.ms_wallpaper, "Background", SaverBack.entries.map { it to it.label }, tv.saverBack) { tv.saverBack = it }
    Row(3, n, R.drawable.ic_rain, "Weather effects", "In front of the background", tv.saverEffects) { tv.saverEffects = !tv.saverEffects }
    val sizes = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f).map { it to "${Math.round(it * 100)}%" }
    val shown = SaverPiece.entries.filter { tv.saverSize(it) > 0f }
    Options(4, n, R.drawable.ms_text_fields, "Size of everything", sizes, shown.map(tv::saverSize).distinct().singleOrNull()) { size -> if (size != null) shown.forEach { tv.setSaverSize(it, size) } }
    @Composable
    fun Piece(i: Int, piece: SaverPiece, @DrawableRes icon: Int, name: String, about: String, may: Boolean = true, onPick: () -> Unit = {}) =
        Options(i, n, icon, name, listOf(0f to "Off") + sizes, if (may) tv.saverSize(piece) else 0f, about) {
            tv.setSaverSize(piece, it)
            if (it > 0f) onPick()
        }
    Piece(5, SaverPiece.Time, R.drawable.ic_clock, "Time", "And the date")
    Piece(6, SaverPiece.Weather, R.drawable.ic_sun, "Weather", "How warm it is, and what's about to change")
    Piece(7, SaverPiece.Song, R.drawable.ms_music_note_fill, "Song", "What's playing, on this TV or another device")
    Piece(8, SaverPiece.Wifi, R.drawable.ic_wifi, "Wi-Fi name", if (allowed) tv.wifiSeen.ifEmpty { "Shows when the TV is on Wi-Fi" } else "Android only tells it to apps that may see your location. Pick a size to allow that.", allowed) {
        if (!allowed) ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    Piece(9, SaverPiece.Cast, R.drawable.ic_cast, "Cast name", castName(context).ifEmpty { "This TV has no name" })
    if (showing) Over({ showing = false }) {
        val here = remember { FocusRequester() }
        LaunchedEffect(Unit) { here.reach() }
        val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        // Any button, the arrows too.
        Box(Modifier.fillMaxSize().focusRequester(here).remote(source, onKey = { showing = false; true }) { showing = false }) { Screensaver() }
    }
}

@Composable
private fun ColumnScope.AboutPart() {
    val context = LocalContext.current
    val google = remember { HomeButton.google(context) }
    var photos by remember { mutableStateOf(false) }
    val updates = context.hearth.updates
    val prefs = context.hearth.prefs
    var updating by remember { mutableStateOf(false) }
    val n = if (google == null) 6 else 7
    Row(0, n, R.drawable.ms_settings, "TV settings", "Network, sound, display, accounts") { context.openSettings(Settings.ACTION_SETTINGS) }
    Row(1, n, R.drawable.ic_wifi, "Wi-Fi", rememberWifi(context).ifEmpty { "Networks" }) { context.openSettings(Settings.ACTION_WIFI_SETTINGS) }
    if (google != null) Row(2, n, R.drawable.ic_apps, "Google TV", "Its own homescreen, with what to watch. Home brings you back.") {
        HomeButton.toGoogle = true
        runCatching { context.startActivity(google) }
    }
    Row(n - 4, n, R.drawable.ic_update, "Look for updates", updates.about()) { if (updates.release == null) updates.look() else updating = true }
    Row(n - 3, n, R.drawable.ms_auto_awesome, "Look by itself", "Every few hours, on GitHub. You decide when to install.", prefs.updatesAlone) { prefs.updatesAlone = !prefs.updatesAlone }
    Row(n - 2, n, R.drawable.ms_wallpaper, "Nature photos", "Who took the screensaver's photos") { photos = true }
    Row(n - 1, n, R.drawable.ms_info, "Hearth ${BuildConfig.VERSION_NAME}", "Weather from Open-Meteo. App info") {
        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
    }
    if (photos) PhotoCredits { photos = false }
    if (updating && updates.release != null) TvUpdate(updates) { updating = false }
}

private fun Context.openSettings(action: String) {
    runCatching { startActivity(Intent(action)) }.recoverCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
}

/** Row [i] of a group of [n]. With [on] it has a switch. */
@Composable
private fun Row(i: Int, n: Int, @DrawableRes icon: Int, name: String, about: String, on: Boolean? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Reachable(onClick, Modifier.fillMaxWidth(), grow = 1.015f, color = scheme.surfaceContainerHigh.copy(alpha = CardTint), shape = groupShape(i, n), role = if (on == null) Role.Button else Role.Switch) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), scheme.primary)
            About(name, about, Modifier.weight(1f))
            if (on != null) Switch(on, null)
        }
    }
}

@Composable
private fun About(name: String, about: String?, modifier: Modifier = Modifier) = Column(modifier) {
    Text(name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized)
    if (about != null) Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/** Row [i] of a group of [n], with [all] to pick one from. */
@Composable
private fun <T> Options(i: Int, n: Int, @DrawableRes icon: Int, name: String, all: List<Pair<T, String>>, now: T, about: String? = null, onPick: (T) -> Unit) = Options(i, n, icon, name, about) {
    Row(Modifier.focusRestorer().focusGroup(), Arrangement.spacedBy(8.dp)) { for ((one, label) in all) Pill(label, on = one == now, role = Role.RadioButton, height = 40.dp) { onPick(one) } }
}

/** Row [i] of a group of [n], with [picks] below its name. */
@Composable
private fun Options(i: Int, n: Int, @DrawableRes icon: Int, name: String, about: String? = null, picks: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainerHigh.copy(alpha = CardTint), groupShape(i, n)).padding(vertical = 12.dp), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), scheme.primary)
            About(name, about)
        }
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 60.dp, end = 20.dp, top = 4.dp, bottom = 4.dp)) { picks() }
    }
}
