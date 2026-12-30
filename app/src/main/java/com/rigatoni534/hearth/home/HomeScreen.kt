@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.together.BetterWidget
import com.rigatoni534.hearth.together.PastaLink
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.rememberFrost

@Composable
fun HomeScreen(pasta: PastaLink) {
    val role = rememberHomeRole()
    val motion = MaterialTheme.motionScheme
    val haptics = LocalHapticFeedback.current
    // The shapes rest while something else is in front.
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    // There's nothing behind a homescreen to go back to.
    BackHandler(enabled = role.held) { }

    val frost = rememberFrost()
    Box(Modifier.fillMaxSize()) {
        BouncingShapes(
            Modifier.fillMaxSize().then(if (frost != null) Modifier.layerBackdrop(frost) else Modifier).background(MaterialTheme.colorScheme.surface),
            interactive = true,
            onPoke = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) },
            config = ExpressiveConfig.Home,
            running = state.isAtLeast(Lifecycle.State.RESUMED),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp).widthIn(max = 480.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedVisibility(
                visible = !role.held,
                enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.9f) + fadeIn(motion.defaultEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.9f) + fadeOut(motion.fastEffectsSpec()),
            ) { SetAsHome(frost, role.ask) }
            BetterWidget(pasta, frost)
        }
    }
}

/** Shown until Hearth is the homescreen. */
@Composable
private fun SetAsHome(frost: Backdrop?, onAsk: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().frosted(frost, RoundedCornerShape(32.dp), MaterialTheme.colorScheme.primaryContainer).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Make Hearth your homescreen", style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Button(onClick = onAsk, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text("Set as homescreen") }
    }
}
