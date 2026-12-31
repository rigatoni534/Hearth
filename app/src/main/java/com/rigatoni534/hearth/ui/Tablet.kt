package com.rigatoni534.hearth.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** Whether the screen's as big as a tablet's, whichever way it's held. An unfolded phone counts. */
val Configuration.isTablet get() = smallestScreenWidthDp >= 600
val Context.isTablet get() = resources.configuration.isTablet

@Composable
fun isTablet() = LocalConfiguration.current.isTablet
