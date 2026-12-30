package com.rigatoni534.hearth.widgets

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.ui.frosted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Another app's widget. [size] is the size of its cells, in pixels. */
@Composable
fun WidgetView(item: HomeItem, size: Size, frost: Backdrop?, modifier: Modifier = Modifier) {
    val widgets = LocalContext.current.hearth.widgets
    val info = remember(item.widget) { widgets.manager.getAppWidgetInfo(item.widget) }
    if (info == null) {
        Box(modifier.fillMaxSize().frosted(frost, RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp), contentAlignment = Alignment.Center) {
            Text("${item.label} isn't available", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        return
    }
    val density = LocalDensity.current.density
    LaunchedEffect(item.widget, size) { widgets.size(item.widget, size.width / density - 8, size.height / density - 8) }
    AndroidView(
        factory = { context -> widgets.host.createView(context, item.widget, info).apply { setPadding(0, 0, 0, 0) } },
        modifier = modifier.fillMaxSize(),
    )
}

/** What a widget looks like, from the picture its app made of it. */
@Composable
fun WidgetPreview(info: AppWidgetProviderInfo?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, info) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = info?.loadPreviewImage(context, 0) ?: info?.loadIcon(context, 0) ?: return@runCatching null
                // Some are drawn for a much bigger screen.
                val shrink = minOf(1f, 720f / maxOf(drawable.intrinsicWidth, drawable.intrinsicHeight, 1))
                drawable.toBitmap((drawable.intrinsicWidth * shrink).toInt().coerceAtLeast(1), (drawable.intrinsicHeight * shrink).toInt().coerceAtLeast(1)).asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
    }
}
