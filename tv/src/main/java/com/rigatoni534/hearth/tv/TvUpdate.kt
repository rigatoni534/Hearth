@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.update.UpdateProgress
import com.rigatoni534.hearth.update.Updates

/** A new Hearth, what's in it, and a button to get it. */
@Composable
internal fun TvUpdate(updates: Updates, onGone: () -> Unit) {
    val release = updates.release ?: return
    // It stays while it's downloading, also when Home was how the user got back from Android's settings.
    Over({ if (updates.step !is Updates.Step.Loading) onGone() }) {
        val scheme = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        val first = remember { FocusRequester() }
        LaunchedEffect(updates.busy) { if (!updates.busy) first.reach() }
        Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.6f)), Alignment.Center) {
            Column(Modifier.width(560.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(28.dp), Arrangement.spacedBy(16.dp)) {
                Text("Hearth ${release.version} is here", color = scheme.onSurface, style = type.headlineMediumEmphasized)
                if (release.notes.isNotEmpty()) Text(release.notes, color = scheme.onSurfaceVariant, style = type.bodyMedium, maxLines = 12, overflow = TextOverflow.Ellipsis)
                UpdateProgress(updates.step, scheme.onSurface)
                if (!updates.busy) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(if (updates.step is Updates.Step.Failed) "Try again" else "Update", Modifier.focusRequester(first), R.drawable.ic_update, height = 48.dp, onClick = updates::install)
                    Pill("Later", height = 48.dp, onClick = onGone)
                }
            }
        }
    }
}
