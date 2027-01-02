@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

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
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.apps.Profile
import com.rigatoni534.hearth.apps.ShortcutEntry
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.home.holdToLift
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.weather.Sky
import com.rigatoni534.hearth.weather.WeatherIcon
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
    val add = { adding: Adding -> onAdd(adding); close() }
    val lift = { adding: Adding -> onHold(adding); close() }

    Text("Add widget", Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), scheme.onSurface, style = type.headlineSmallEmphasized)
    if (here != null && profiles.size > 1) Choices(profiles, here, { it.name }, { picked = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp))
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // They belong to Hearth, so they're with the user's own.
        val betters = if (hearth.prefs.pastaPlayer) 2 else 1
        if (here == profiles.firstOrNull()) {
            item { Heading("Better Widgets") }
            if (hearth.prefs.pastaPlayer) item {
                val pasta = hearth.apps.ofPackage(BuildConfig.PASTAPLAYER)
                Pickable(remember { Adding.Better(HomeLayout.BetterPasta) }, add, lift, Modifier.fillMaxWidth().clip(groupShape(0, 2)).background(scheme.primaryContainer).padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (pasta != null) IconImage(pasta, size = 52.dp) else SmallIcon(R.drawable.ms_music_note_fill)
                        Column(Modifier.weight(1f)) {
                            Text("PastaPlayer", style = type.titleMediumEmphasized, color = scheme.onPrimaryContainer)
                            Text(
                                if (pasta != null) "The song, its lyrics and the buttons. Shows more the bigger you make it." else "PastaPlayer isn't installed",
                                style = type.bodyMedium, color = scheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
        if (here == profiles.firstOrNull()) item {
            Pickable(remember { Adding.Better(HomeLayout.BetterWeather) }, add, lift, Modifier.fillMaxWidth().clip(groupShape(betters - 1, betters)).background(scheme.primaryContainer).padding(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    val now = hearth.weather.weather?.at(hearth.weather.time)
                    WeatherIcon(now?.sky ?: Sky.FewClouds, now?.day ?: true, Modifier.size(52.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Weather", style = type.titleMediumEmphasized, color = scheme.onPrimaryContainer)
                        Text("How it is outside and what's coming, in a picture that changes with the season.", style = type.bodyMedium, color = scheme.onPrimaryContainer)
                    }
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
private fun Pickable(adding: Adding, add: (Adding) -> Unit, lift: (Adding) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(Modifier.holdToLift(adding) { lift(adding) }.clip(RoundedCornerShape(20.dp)).clickable(press, LocalIndication.current, role = Role.Button) { add(adding) }.then(modifier)) { content() }
}

@Composable
private fun OfferRow(offer: Offer, open: Boolean, onOpen: () -> Unit, shape: RoundedCornerShape, hearth: HearthApp, add: (Adding) -> Unit, lift: (Adding) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    val turn by animateFloatAsState(if (open) 90f else 0f, motion.fastSpatialSpec(), label = "open")
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHighest.copy(alpha = 0.7f))) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            if (offer.app != null) IconImage(offer.app, size = 40.dp) else Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { SmallIcon(R.drawable.ms_extension) }
            Column(Modifier.weight(1f)) {
                Text(offer.name, style = type.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(offer.summary, style = type.bodySmall, color = scheme.onSurfaceVariant)
            }
            SmallIcon(R.drawable.ms_chevron_right, if (open) "Close" else "Open", Modifier.graphicsLayer { rotationZ = turn })
        }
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
