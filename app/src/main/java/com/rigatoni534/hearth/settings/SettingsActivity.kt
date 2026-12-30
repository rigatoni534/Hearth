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
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.rememberFrost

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
        Setting(0, 5, R.drawable.ms_wallpaper, "Wallpaper", prefs.wallpaper.name) {
            context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.Show, MainActivity.ShowWallpapers))
        }
        Setting(1, 5, R.drawable.ms_palette, "Colors from the song", "While PastaPlayer plays, everything takes on the cover's colors", prefs.songColors) { prefs.songColors = !prefs.songColors }
        Setting(2, 5, R.drawable.ms_text_fields, "App names", "Under the icons on the homescreen", prefs.appNames) { prefs.appNames = !prefs.appNames }
        Setting(3, 5, R.drawable.ms_auto_awesome, "Fill the dock", "Empty places get apps you open often", prefs.suggestions) { prefs.suggestions = !prefs.suggestions }
        Setting(4, 5, R.drawable.ms_touch_app, "Better suggestions", if (usage) "On. Hearth counts apps you open anywhere." else "Let Hearth see how often you open apps outside of it. That stays on your phone.") {
            context.open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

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
