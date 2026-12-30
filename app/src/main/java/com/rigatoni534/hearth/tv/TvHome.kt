@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rigatoni534.hearth.home.rememberHomeRole
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.ui.outlined
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class TvApp(val name: String, val open: Intent, val banner: ImageBitmap?, val icon: ImageBitmap?)

/** Hearth on a TV: a grid with the apps, for the remote. */
@Composable
fun TvHome() {
    val context = LocalContext.current
    val role = rememberHomeRole()
    var looks by remember { mutableIntStateOf(0) }
    // Something can have been installed since.
    LifecycleResumeEffect(Unit) {
        looks++
        onPauseOrDispose { }
    }
    val apps by produceState<List<TvApp>>(emptyList(), looks) { value = withContext(Dispatchers.IO) { tvApps(context) } }
    val first = remember { FocusRequester() }
    LaunchedEffect(apps.isEmpty()) { if (apps.isNotEmpty()) runCatching { first.requestFocus() } }
    BackHandler(enabled = role.held) { }

    Box(Modifier.fillMaxSize()) {
        BouncingShapes(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        LazyVerticalGrid(
            GridCells.Fixed(5), Modifier.fillMaxSize(),
            // TVs can cut off the edges.
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (!role.held) item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth()) { Button(role.ask, shapes = ButtonDefaults.shapes()) { Text("Set as homescreen") } }
            }
            itemsIndexed(apps, key = { _, a -> a.open.component!!.flattenToString() }) { i, app ->
                Card(app, if (i == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
}

@Composable
private fun Card(app: TvApp, modifier: Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "focus")
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.zIndex(if (focused) 1f else 0f).graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Box(
            modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(scheme.surfaceContainerHighest)
                .then(if (focused) Modifier.outlined(scheme.primary, shape, 3.dp) else Modifier)
                .clickable(source, null, role = Role.Button) {
                    runCatching { context.startActivity(app.open) }.onFailure { Toast.makeText(context, "${app.name} can't be opened right now", Toast.LENGTH_SHORT).show() }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (app.banner != null) Image(app.banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else app.icon?.let { Image(it, null, Modifier.size(56.dp)) }
        }
        Text(app.name, style = MaterialTheme.typography.labelLarge, color = if (focused) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Every app made for TVs, and the ones for phones that someone put on here themselves. */
private fun tvApps(context: Context): List<TvApp> {
    val pm = context.packageManager
    fun all(category: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), PackageManager.MATCH_ALL).map { it.activityInfo }
    val forTv = all(Intent.CATEGORY_LEANBACK_LAUNCHER).distinctBy { it.packageName }
    val known = forTv.map { it.packageName }.toSet()
    val others = all(Intent.CATEGORY_LAUNCHER).filter { it.packageName !in known && it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 }.distinctBy { it.packageName }
    val names = Collator.getInstance()
    return (forTv.map { it to true } + others.map { it to false }).filter { it.first.packageName != context.packageName }.map { (info, tv) ->
        val banner = if (tv) runCatching { (info.loadBanner(pm) ?: info.applicationInfo.loadBanner(pm))?.toBitmap(480, 270)?.asImageBitmap() }.getOrNull() else null
        TvApp(
            info.loadLabel(pm).toString(),
            Intent(Intent.ACTION_MAIN).addCategory(if (tv) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER).setClassName(info.packageName, info.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            banner, if (banner == null) runCatching { info.loadIcon(pm).toBitmap(168, 168).asImageBitmap() }.getOrNull() else null,
        )
    }.sortedWith { a, b -> names.compare(a.name, b.name) }
}
