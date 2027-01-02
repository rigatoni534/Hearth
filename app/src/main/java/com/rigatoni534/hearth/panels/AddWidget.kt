@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.apps.Profile
import com.rigatoni534.hearth.apps.ShortcutEntry
import com.rigatoni534.hearth.better.BetterIcon
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.home.holdToLift
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherIcon
import com.rigatoni534.hearth.weather.WeatherWidgets
import com.rigatoni534.hearth.widgets.Adding
import com.rigatoni534.hearth.widgets.WidgetPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything one app has for the homescreen. */
private class Offer(
    val key: String,
    val name: String,
    val app: AppEntry?,
    val widgets: List<AppWidgetProviderInfo>,
    val shortcuts: List<ShortcutInfo>,
    val makers: List<LauncherActivityInfo>,
) {
    val summary: String
        get() {
            val short = shortcuts.size + makers.size
            fun some(n: Int, one: String) = if (n == 0) null else if (n == 1) "1 $one" else "$n ${one}s"
            return listOfNotNull(some(widgets.size, "widget"), some(short, "shortcut")).joinToString(" · ")
        }
}

/** Widgets and shortcuts to add. Tap one and it goes where there's room, or hold it to put it somewhere yourself. */
@Composable
fun AddWidget(frost: Backdrop?, onAdd: (Adding) -> Unit, onHold: (Adding) -> Unit, onGone: () -> Unit) = Sheet(frost, full = true, onGone) { close ->
    val hearth = LocalContext.current.hearth
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val profiles = hearth.apps.profiles
    var picked by remember { mutableStateOf<Profile?>(null) }
    val here = picked ?: profiles.firstOrNull()
    val offers by produceState<List<Offer>?>(null, here, hearth.apps.apps) { value = here?.let { offersOf(hearth, it) } }
    var open by remember(here) { mutableStateOf<String?>(null) }
    var place by remember { mutableStateOf(hearth.weather.home.where) }
    val add = { adding: Adding -> onAdd(adding); close() }
    val lift = { adding: Adding -> onHold(adding); close() }

    Text("Add widget", Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), scheme.onSurface, style = type.headlineSmallEmphasized)
    if (here != null && profiles.size > 1) Choices(profiles, here, { it.name }, { picked = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp))
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // They're drawn by Hearth, so they're with the user's own.
        if (here == profiles.firstOrNull()) {
            val kinds = hearth.betters.apps.flatMap { it.widgets }.filter { hearth.betters.access(it.app) != Betters.Access.Blocked }
            item { Heading("Better Widgets") }
            val byApp = kinds.groupBy { it.app }.values.toList()
            item(key = "better:weather") {
                val now = hearth.weather.of(place).weather?.at(hearth.weather.time)
                val places = hearth.weather.places
                BetterApp("Weather", "Hearth", WeatherWidgets.entries.size, open == "better:weather", { open = if (open == "better:weather") null else "better:weather" }, groupShape(0, byApp.size + 1), { WeatherIcon(now?.sky ?: Sky.FewClouds, now?.day ?: true, Modifier.size(44.dp)) }) {
                    // With more than one place, they're added for the one that's picked here.
                    if (places.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        for (one in places) FilterChip(one == place, { place = one }, { Text(hearth.weather.of(one).name) }, leadingIcon = if (one == hearth.weather.home.where) ({ SmallIcon(R.drawable.ms_home) }) else null)
                    }
                    for (kind in WeatherWidgets.entries) {
                        // The home one's widgets follow along when another place becomes that.
                        val label = if (place == hearth.weather.home.where || kind == WeatherWidgets.Places) "" else place.encode()
                        BetterRow(Adding.Better(kind.key, label), kind.label, kind.about, add, lift) {
                            when (kind) {
                                WeatherWidgets.Now -> WeatherIcon(now?.sky ?: Sky.FewClouds, now?.day ?: true, Modifier.size(40.dp))
                                WeatherWidgets.Hours -> WeatherSign(R.drawable.ic_timer)
                                WeatherWidgets.Days -> WeatherSign(R.drawable.ic_list)
                                WeatherWidgets.Sun -> WeatherSign(R.drawable.ic_sunrise)
                                WeatherWidgets.Places -> WeatherSign(R.drawable.ic_place)
                            }
                        }
                    }
                }
            }
            itemsIndexed(byApp, key = { _, all -> "better:${all[0].app}" }) { i, all ->
                val app = all[0].app
                val id = "better:$app"
                val entry = hearth.apps.apps.firstOrNull { it.component.packageName == app }
                BetterApp(all[0].appLabel, null, all.size, open == id, { open = if (open == id) null else id }, groupShape(i + 1, byApp.size + 1), { if (entry != null) IconImage(entry, size = 40.dp) else BetterIcon(all[0], 40.dp) }) {
                    // Hearth asks first when it's the app's first one, so then it can't be carried straight away.
                    for (kind in all) BetterRow(Adding.Better(kind.key), if (kind.service != null) "What's playing" else kind.label, kind.about, add, if (hearth.betters.allowed(app)) lift else add) { BetterIcon(kind, 40.dp) }
                }
            }
        }
        item { Heading("Widgets and shortcuts") }
        val all = offers.orEmpty()
        if (offers != null && all.isEmpty()) item { Text("Nothing here yet", Modifier.padding(16.dp), scheme.onSurfaceVariant, style = type.bodyLarge) }
        itemsIndexed(all, key = { _, o -> o.key }) { i, offer ->
            OfferRow(offer, open == offer.key, { open = if (open == offer.key) null else offer.key }, groupShape(i, all.size), hearth, add, lift)
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)

@Composable
private fun WeatherSign(icon: Int) = Icon(painterResource(icon), null, Modifier.size(28.dp), MaterialTheme.colorScheme.primary)

/** An app with Better Widgets: its icon and name, and the widgets it has come out from under it. */
@Composable
private fun BetterApp(name: String, from: String?, count: Int, open: Boolean, onOpen: () -> Unit, shape: RoundedCornerShape, icon: @Composable () -> Unit, widgets: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))) {
        OfferHead(name, listOfNotNull(from?.let { "Part of $it" }, if (count == 1) "1 widget" else "$count widgets").joinToString(" · "), open, onOpen, icon)
        AnimatedVisibility(open, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp)) { widgets() }
        }
    }
}

/** One of an app's Better Widgets, with its [picture]. */
@Composable
private fun BetterRow(adding: Adding, name: String, about: String, add: (Adding) -> Unit, lift: (Adding) -> Unit, picture: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Pickable(adding, add, lift, Modifier.fillMaxWidth().background(scheme.secondaryContainer.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { picture() }
            Column(Modifier.weight(1f)) {
                Text(name, style = type.titleSmallEmphasized, color = scheme.onSurface)
                if (about.isNotBlank()) Text(about, style = type.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** An app's row, which opens what it has. */
@Composable
private fun OfferHead(name: String, summary: String, open: Boolean, onOpen: () -> Unit, icon: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val turn by animateFloatAsState(if (open) 90f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "open")
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { icon() }
        Column(Modifier.weight(1f)) {
            Text(name, style = type.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(summary, style = type.bodySmall, color = scheme.onSurfaceVariant)
        }
        SmallIcon(R.drawable.ms_chevron_right, if (open) "Close" else "Open", Modifier.graphicsLayer { rotationZ = turn })
    }
}

@Composable
private fun Pickable(adding: Adding, add: (Adding) -> Unit, lift: (Adding) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(Modifier.holdToLift(adding) { lift(adding) }.clip(RoundedCornerShape(20.dp)).clickable(press, LocalIndication.current, role = Role.Button) { add(adding) }.then(modifier)) { content() }
}

@Composable
private fun OfferRow(offer: Offer, open: Boolean, onOpen: () -> Unit, shape: RoundedCornerShape, hearth: HearthApp, add: (Adding) -> Unit, lift: (Adding) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHighest.copy(alpha = 0.7f))) {
        OfferHead(offer.name, offer.summary, open, onOpen) { if (offer.app != null) IconImage(offer.app, size = 40.dp) else SmallIcon(R.drawable.ms_extension) }
        AnimatedVisibility(open, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                if (offer.widgets.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(offer.widgets, key = { it.provider.flattenToString() }) { info ->
                        val (w, h) = remember(info) { hearth.widgets.cells(info) }
                        val name = remember(info) { info.loadLabel(hearth.packageManager) }
                        Pickable(remember(info) { Adding.Widget(info) }, add, lift, Modifier.padding(8.dp)) {
                            Column(Modifier.width(148.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                                WidgetPreview(info, Modifier.fillMaxWidth().height(112.dp))
                                Text(name, style = type.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$w × $h", style = type.labelMedium, color = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                for (info in offer.shortcuts) {
                    val entry by produceState<ShortcutEntry?>(null, info) { value = hearth.shortcuts.entry(info) }
                    ShortcutRow((info.shortLabel ?: info.longLabel ?: "").toString(), remember(info) { Adding.Shortcut(info) }, add, lift) { entry?.let { IconImage(it, size = 36.dp) } }
                }
                for (info in offer.makers) ShortcutRow(info.label.toString(), remember(info) { Adding.Maker(info) }, add, lift) { offer.app?.let { IconImage(it, size = 36.dp) } }
            }
        }
    }
}

@Composable
private fun ShortcutRow(name: String, adding: Adding, add: (Adding) -> Unit, lift: (Adding) -> Unit, icon: @Composable () -> Unit) {
    Pickable(adding, add, lift, Modifier.fillMaxWidth().background(Color.Transparent).padding(horizontal = 18.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp)) { icon() }
            Text(name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private suspend fun offersOf(hearth: HearthApp, profile: Profile): List<Offer> {
    val apps = hearth.apps.apps.filter { it.userSerial == profile.serial }
    return withContext(Dispatchers.IO) {
        val launcher = hearth.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val widgets = runCatching { hearth.widgets.manager.getInstalledProvidersForProfile(profile.user) }.getOrDefault(emptyList())
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }.groupBy { it.provider.packageName }
        val makers = runCatching { launcher.getShortcutConfigActivityList(null, profile.user) }.getOrDefault(emptyList()).groupBy { it.componentName.packageName }
        val shortcuts = if (!launcher.hasShortcutHostPermission()) emptyMap() else runCatching {
            launcher.getShortcuts(
                LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC),
                profile.user,
            ).orEmpty().filter { it.isEnabled }
        }.getOrDefault(emptyList()).sortedBy { it.rank }.groupBy { it.`package` }
        val order = apps.withIndex().associate { it.value.component.packageName to it.index }
        (widgets.keys + makers.keys + shortcuts.keys).filter { it != hearth.packageName }.map { name ->
            val app = apps.firstOrNull { it.component.packageName == name }
            val label = app?.label ?: runCatching { launcher.getApplicationInfo(name, 0, profile.user).loadLabel(hearth.packageManager).toString() }.getOrDefault(name)
            Offer("$name#${profile.serial}", label, app, widgets[name].orEmpty(), shortcuts[name].orEmpty(), makers[name].orEmpty())
        }.sortedWith(compareBy({ it.app?.let { a -> order[a.component.packageName] } ?: Int.MAX_VALUE }, { it.name }))
    }
}
