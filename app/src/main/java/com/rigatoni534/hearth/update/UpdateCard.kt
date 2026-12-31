@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.update

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.ui.frosted

/** A new Hearth, with a button to get it. [notes] also shows what's new, and [onLater] adds a button to put it away. */
@Composable
fun UpdateCard(updates: Updates, frost: Backdrop?, modifier: Modifier = Modifier, notes: Boolean = false, onLater: (() -> Unit)? = null) {
    val release = updates.release ?: return
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    // Glass is mostly what's behind it, so there it's the same as the rest of the homescreen.
    val ink = if (frost == null) scheme.onPrimaryContainer else scheme.onSurface
    Column(
        modifier.fillMaxWidth().frosted(frost, RoundedCornerShape(32.dp), if (frost == null) scheme.primaryContainer else scheme.surfaceContainerHigh).padding(20.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        Arrangement.spacedBy(12.dp),
    ) {
        Text("Hearth ${release.version} is here", style = type.titleLargeEmphasized, color = ink)
        if (notes && release.notes.isNotEmpty()) Text(release.notes, style = type.bodyMedium, color = ink)
        UpdateProgress(updates.step, ink)
        if (!updates.busy) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Button(updates::install, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text(if (updates.step is Updates.Step.Failed) "Try again" else "Update") }
            if (onLater != null) TextButton(onLater, shapes = ButtonDefaults.shapes()) { Text("Later", color = ink) }
        }
    }
}

/** How far it is, or what went wrong. */
@Composable
fun UpdateProgress(step: Updates.Step, ink: Color) {
    val text = when (step) {
        is Updates.Step.Loading -> "Downloading, ${(step.done * 100).toInt()}%"
        Updates.Step.Installing -> "Installing. Hearth starts again by itself."
        is Updates.Step.Failed -> step.why
        else -> return
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = ink)
    if (step is Updates.Step.Loading) LinearWavyProgressIndicator({ step.done }, Modifier.fillMaxWidth(), color = ink, trackColor = ink.copy(alpha = 0.25f))
    else if (step == Updates.Step.Installing) LinearWavyProgressIndicator(Modifier.fillMaxWidth(), color = ink, trackColor = ink.copy(alpha = 0.25f))
}

/** One line about how it stands. */
fun Updates.about(): String = when (val now = step) {
    Updates.Step.Looking -> "Looking…"
    is Updates.Step.Failed -> now.why
    else -> release?.let { "Hearth ${it.version} is here" } ?: if (looked) "You have the newest Hearth" else "See if there's a newer Hearth"
}
