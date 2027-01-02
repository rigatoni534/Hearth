@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.wallpaper.NaturePhoto

/** Who took the photos. */
@Composable
internal fun PhotoCredits(onGone: () -> Unit) = Over(onGone) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.reach() }
    val all = NaturePhoto.All
    Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.6f)), Alignment.Center) {
        Column(Modifier.width(620.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Text("Nature photos", color = scheme.onSurface, style = type.headlineMediumEmphasized)
            Text("From commons.wikimedia.org, cropped to fit the screen. The licenses are on creativecommons.org/licenses.", color = scheme.onSurfaceVariant, style = type.bodyMedium)
            Column(Modifier.height(320.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(3.dp)) {
                all.forEachIndexed { i, photo ->
                    Reachable(onGone, (if (i == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth(), grow = 1.01f, shape = groupShape(i, all.size)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                            Text(photo.name, color = scheme.onSurface, style = type.titleMediumEmphasized)
                            Text("${photo.by} · ${photo.license}", color = scheme.onSurfaceVariant, style = type.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
