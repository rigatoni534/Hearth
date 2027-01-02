@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.seasons.Look
import com.rigatoni534.hearth.seasons.or
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.expressiveSwap
import com.rigatoni534.hearth.ui.pressSquish

/** Where Hearth is customized and managed. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { HearthTheme { SettingsScreen(first(), ::finish) } }
    }

    private fun first() = if (intent.component?.className?.endsWith(".SaverSettings") == true) Part.Saver else Part.entries.firstOrNull { it.name == intent.getStringExtra(Open) }

    companion object {
        const val News = "News"

        /** The menu that's open right away. Going back leaves the settings then. */
        const val Open = "open"
    }
}

/** The settings' menus. */
internal enum class Part(val title: String, val about: String, @DrawableRes val icon: Int) {
    Home("Homescreen", "Grid, names, pages, animations", R.drawable.ic_grid),
    Icons("Icons", "Shape and liquid glass", R.drawable.ic_shapes),
    Dock("Dock and app tray", "Suggestions, sorting, hidden apps", R.drawable.ms_touch_app),
    Search("Search", "The web, files, people", R.drawable.ms_search),
    News("News", "Left of your first page", R.drawable.ic_news),
    Look("Wallpaper and colors", "Wallpapers, seasons, Material You", R.drawable.ms_palette),
    Glass("Glass", "Frosted, liquid, both or neither", R.drawable.ms_water_drop),
    Weather("Weather", "Place, effects, sounds and degrees", R.drawable.ic_sun),
    Saver("Screensaver", "For when your phone charges", R.drawable.ic_saver),
    Better("Better Widgets", "Which apps can have them", R.drawable.ms_extension),
    Hearth("Hearth", "Updates, start over", R.drawable.ms_home),
}

/** A list of menus that each open on their own. On a tablet the list stays next to the one that's open. */
@Composable
private fun SettingsScreen(first: Part?, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    var open by rememberSaveable { mutableStateOf(first) }
    val list = rememberScrollState()
    if (LocalConfiguration.current.screenWidthDp >= 840) {
        val shown = open ?: Part.Home
        Row(Modifier.fillMaxSize().background(scheme.surface)) {
            Page("Hearth settings", onBack, Modifier.width(400.dp), list) { PartList(shown) { open = it } }
            AnimatedContent(shown, Modifier.weight(1f), { expressiveSwap(motion, 0.95f) }, label = "part") { part ->
                Page(part.title, null, Modifier.fillMaxSize()) { PartContent(part) }
            }
        }
        return
    }
    BackHandler(open != null && open != first) { open = null }
    AnimatedContent(
        open, Modifier.fillMaxSize().background(scheme.surface),
        {
            // Into a menu from the right, and back out the same way.
            val way = if (targetState != null) 1 else -1
            (slideInHorizontally(motion.defaultSpatialSpec()) { it / 4 * way } + fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(slideOutHorizontally(motion.defaultSpatialSpec()) { -it / 4 * way } + fadeOut(motion.fastEffectsSpec()))
        },
        label = "part",
    ) { part ->
        if (part == null) Page("Hearth settings", onBack, scroll = list) { PartList(null) { open = it } }
        else Page(part.title, { if (part == first) onBack() else open = null }) { PartContent(part) }
    }
}

/** A title with something under it that scrolls. */
@Composable
private fun Page(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, scroll: ScrollState = rememberScrollState(), content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxHeight().verticalScroll(scroll).safeDrawingPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
            // The same room without the button, so titles next to each other line up.
            Box(Modifier.padding(top = 12.dp).height(48.dp)) {
                if (onBack != null) FilledTonalIconButton(onBack, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ms_arrow_back), "Back") }
            }
            Text(title, Modifier.padding(start = 4.dp, top = 20.dp, bottom = 20.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.displaySmallEmphasized)
            content()
        }
    }
}

@Composable
private fun PartList(now: Part?, onOpen: (Part) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (part in Part.entries) {
            val on = part == now
            val press = remember { MutableInteractionSource() }
            val (under, ink) = when (part.ordinal % 3) {
                0 -> scheme.primaryContainer to scheme.onPrimaryContainer
                1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
                else -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            }
            Row(
                Modifier.fillMaxWidth().pressSquish(press, 0.98f).clip(groupShape(part.ordinal, Part.entries.size))
                    .background(if (on) scheme.secondaryContainer else scheme.surfaceContainerHigh)
                    .clickable(press, LocalIndication.current, role = Role.Button) { onOpen(part) }
                    .semantics { if (now != null) selected = on }
                    .padding(16.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).background(if (on) scheme.surface else under, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(part.icon), null, Modifier.size(24.dp), if (on) scheme.onSurface else ink)
                }
                Column(Modifier.weight(1f)) {
                    Text(part.title, style = type.titleMediumEmphasized, color = if (on) scheme.onSecondaryContainer else scheme.onSurface)
                    val new = LocalContext.current.hearth.updates.release?.takeIf { part == Part.Hearth }
                    Text(if (new != null) "Hearth ${new.version} is here" else part.about, style = type.bodyMedium, color = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
                }
                if (now == null) SmallIcon(R.drawable.ms_chevron_right)
            }
        }
    }
}
