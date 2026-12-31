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
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.HomeRole
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.update.about
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.TempUnit
import com.rigatoni534.hearth.weather.WeatherPlace

private enum class Part(val label: String, @DrawableRes val icon: Int) {
    Homescreen("Homescreen", R.drawable.ms_home), Weather("Weather", R.drawable.ic_rain), Saver("Screensaver", R.drawable.ic_tv), About("TV and about", R.drawable.ms_info)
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
                    Part.Weather -> WeatherPart()
                    Part.Saver -> SaverPart(looks)
                    Part.About -> AboutPart()
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.HomescreenPart(role: HomeRole, looks: Int) {
    val context = LocalContext.current
    val tv = context.tv
    val prefs = context.hearth.prefs
    var picking by remember { mutableStateOf(false) }
    val button = remember(looks) { HomeButton.isOn(context) }
    val n = if (role.held) 6 else 7
    val more = n - 6
    if (!role.held) Row(0, n, R.drawable.ms_home, "Set as homescreen", "So the TV knows Hearth is one") { role.ask() }
    Row(
        more, n, R.drawable.ms_touch_app, "Home button",
        if (button) "Opens Hearth. Hold it for quick settings." else "Opens Google TV now. Turn on \"Hearth: Home button\" under Services to change that.", button,
    ) { context.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
    Row(more + 1, n, R.drawable.ic_star, "Favorites", if (tv.favorites.isEmpty()) "None yet" else tv.favoriteApps.joinToString { it.name }.ifEmpty { "None yet" }) { picking = true }
    Options(more + 2, n, R.drawable.ms_wallpaper, "Shapes", listOf(0 to "None", 4 to "A few", 7 to "Some", 11 to "Many"), tv.shapes) { tv.shapes = it }
    Options(more + 3, n, R.drawable.ms_auto_awesome, "How they move", listOf(ShapeMotion.Float, ShapeMotion.Bounce, ShapeMotion.Spin).map { it to it.name }, prefs.wallpaper) { prefs.wallpaper = it }
    Row(more + 4, n, R.drawable.ms_palette, "Colors from the song", "While PastaPlayer plays on this TV", prefs.songColors) { prefs.songColors = !prefs.songColors }
    Row(more + 5, n, R.drawable.ms_text_fields, "App names", "Under the banners in Apps", prefs.appNames) { prefs.appNames = !prefs.appNames }
    if (picking) FavoritesPicker { picking = false }
}

@Composable
private fun ColumnScope.WeatherPart() {
    val context = LocalContext.current
    val tv = context.tv
    val prefs = context.hearth.prefs
    var picking by remember { mutableStateOf(false) }
    val n = if (prefs.weatherSounds) 7 else 6
    Row(
        0, n, R.drawable.ic_place, "Place",
        when (val place = prefs.weatherPlace) {
            WeatherPlace.None -> "Pick one to see the weather"
            WeatherPlace.Here -> "Where this TV is"
            is WeatherPlace.At -> place.place.name
        },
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
    Piece(7, SaverPiece.Song, R.drawable.ms_music_note_fill, "Song", "What PastaPlayer's playing, on this TV or another device")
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
private fun <T> Options(i: Int, n: Int, @DrawableRes icon: Int, name: String, all: List<Pair<T, String>>, now: T, about: String? = null, onPick: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainerHigh.copy(alpha = CardTint), groupShape(i, n)).padding(vertical = 12.dp), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), scheme.primary)
            About(name, about)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).focusRestorer().focusGroup().padding(start = 60.dp, end = 20.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
            for ((one, label) in all) Pill(label, on = one == now, role = Role.RadioButton, height = 40.dp) { onPick(one) }
        }
    }
}
