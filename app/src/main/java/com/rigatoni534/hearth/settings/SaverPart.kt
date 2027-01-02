@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.panels.Tuning
import com.rigatoni534.hearth.saver.SaverBack
import com.rigatoni534.hearth.saver.SaverPiece
import com.rigatoni534.hearth.saver.SaverPreview
import com.rigatoni534.hearth.saver.SaverService

/** The phone's screensaver. */
@Composable
internal fun SaverPart(hearth: HearthApp) {
    val context = LocalContext.current
    val prefs = hearth.prefs
    var on by remember { mutableStateOf(SaverService.isOn(context)) }
    LifecycleResumeEffect(Unit) {
        on = SaverService.isOn(context)
        onPauseOrDispose { }
    }
    Setting(0, 2, R.drawable.ic_saver, if (on == true) "Hearth is your screensaver" else "Use as screensaver", if (on == true) "When it comes on is in Android's settings" else "Pick Hearth in Android's settings. It comes on while your phone charges or is docked.") {
        context.open(Intent(Settings.ACTION_DREAM_SETTINGS))
    }
    Setting(1, 2, R.drawable.ic_open, "Try it", "Tap anywhere to end it") { context.startActivity(Intent(context, SaverPreview::class.java)) }

    Title("How it looks")
    Block(0, 4) {
        BlockTitle(R.drawable.ms_wallpaper, "Background")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (one in SaverBack.entries) FilterChip(one == prefs.saverBack, { prefs.saverBack = one }, { Text(one.label) }, shape = CircleShape) }
    }
    Setting(1, 4, R.drawable.ic_shapes, "Move around", "The clock and everything with it goes somewhere else every minute, so it can't burn into an OLED screen", prefs.saverMoves) { prefs.saverMoves = !prefs.saverMoves }
    Setting(2, 4, R.drawable.ic_rain, "Weather effects", "In front of the background", prefs.saverEffects) { prefs.saverEffects = !prefs.saverEffects }
    Block(3, 4) { Tuning("Darker", prefs.saverDim, 0f..0.8f) { prefs.saverDim = it } }

    Title("What it shows")
    val pieces = listOf(SaverPiece.Time to "Time and date", SaverPiece.Weather to "Weather", SaverPiece.Song to "Song")
    pieces.forEachIndexed { i, (piece, name) ->
        Block(i, pieces.size) {
            val size = prefs.saverSize(piece)
            BlockTitle(when (piece) { SaverPiece.Time -> R.drawable.ic_clock; SaverPiece.Weather -> R.drawable.ic_sun; else -> R.drawable.ms_music_note_fill }, name)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (one in listOf(0f, 0.5f, 0.75f, 1f, 1.25f, 1.5f)) FilterChip(one == size, { prefs.setSaverSize(piece, one) }, { Text(if (one == 0f) "Off" else "${(one * 100).toInt()}%") }, shape = CircleShape)
            }
        }
    }
}
