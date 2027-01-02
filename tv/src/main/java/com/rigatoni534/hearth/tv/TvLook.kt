@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.rigatoni534.hearth.tv

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.ui.TextBar
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.wallpaper.BackView
import com.rigatoni534.hearth.wallpaper.Drawn
import com.rigatoni534.hearth.wallpaper.NaturePhoto
import com.rigatoni534.hearth.wallpaper.rememberPicture
import com.rigatoni534.hearth.weather.Season
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- The name and the picture at the top ----

private fun brandFile(context: Context, name: String) = File(File(context.filesDir, "brand"), name)

@Composable
internal fun rememberBrandPicture(name: String): ImageBitmap? {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, name) {
        value = if (name.isEmpty()) null else withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(brandFile(context, name).path).asImageBitmap() }.getOrNull() }
    }
    return picture
}

/** Keeps [picture] as the one at the top, or none. */
internal suspend fun TvState.keepBrand(context: Context, picture: ByteArray?) {
    val old = brandPicture
    brandPicture = if (picture == null) "" else withContext(Dispatchers.IO) {
        runCatching {
            "${System.currentTimeMillis()}.png".also { name -> brandFile(context, name).apply { parentFile?.mkdirs() }.writeBytes(picture) }
        }.getOrDefault(old)
    }
    if (old.isNotEmpty() && old != brandPicture) withContext(Dispatchers.IO) { brandFile(context, old).delete() }
}

/** The name at the top, typed with the remote. It changes up there as it's typed. */
@Composable
internal fun NameIt(onGone: () -> Unit) = Over(onGone) {
    val tv = LocalContext.current.tv
    val scheme = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { first.reach() }
    Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.6f)), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.padding(top = TopRoom).width(560.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(24.dp), Arrangement.spacedBy(14.dp)) {
            Text("What should it say?", color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized)
            TextBar(
                tv.brandName, "Nothing, just the picture", { tv.brandName = it.take(24) }, onGone,
                Modifier.fillMaxWidth().focusRequester(first).onFocusChanged { typing = it.hasFocus }.then(if (typing) Modifier.outlined(scheme.primary, CircleShape, 3.dp) else Modifier),
            )
            Pill("Done", icon = R.drawable.ms_check, onClick = onGone)
        }
    }
}

// ---- Wallpapers ----

private class Shelf(val name: String, val all: List<Pair<Back, String>>, val own: Boolean = false)

/** Every wallpaper, on shelves. What's picked shows right away when this closes. */
@Composable
internal fun TvWallpapers(onGone: () -> Unit) = Over(onGone) {
    val context = LocalContext.current
    val hearth = context.hearth
    val prefs = hearth.prefs
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var adding by remember { mutableStateOf(false) }
    val shelves = listOf(
        Shelf("Shapes", listOf<Pair<Back, String>>(Back.Moving to "Moving") + Drawn.entries.map { Back.Art(it) to it.label }),
        Shelf("Yours", prefs.ownBacks.mapIndexed { i, file -> Back.Own(file) to "Picture ${i + 1}" }, own = true),
        Shelf("Landscapes", listOf<Pair<Back, String>>(Back.Landscape(null) to "Live weather") + Season.entries.map { Back.Landscape(it) to it.name }),
        Shelf("Photos", NaturePhoto.All.map { Back.Photo(it) to it.name }),
    )
    LaunchedEffect(Unit) { first.reach() }
    Column(Modifier.fillMaxSize().background(scheme.surface).padding(top = TopRoom), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SideRoom), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Wallpapers", color = scheme.onSurface, style = MaterialTheme.typography.headlineMediumEmphasized)
            Text("Hold OK on one of yours to remove it", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
        // A whole shelf at a time, sideways the way lists on TVs always go.
        val sideways = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides Roomy) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = TopRoom)) {
            for (shelf in shelves) {
                Text(shelf.name, Modifier.padding(start = SideRoom + 4.dp, top = 10.dp), scheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized)
                CompositionLocalProvider(LocalBringIntoViewSpec provides sideways) { LazyRow(
                    Modifier.fillMaxWidth().focusRestorer().focusGroup(),
                    contentPadding = PaddingValues(horizontal = SideRoom, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (shelf.own) item(key = "+") {
                        Reachable({ adding = true }, Modifier.width(168.dp).aspectRatio(16f / 9f), color = scheme.surfaceContainerHighest) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(28.dp), scheme.primary)
                                Text("From your phone", color = scheme.onSurface, style = MaterialTheme.typography.labelLargeEmphasized)
                            }
                        }
                    }
                    items(shelf.all, key = { it.first.encode() }) { (back, name) ->
                        val on = prefs.back == back
                        Column(Modifier.width(168.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                            Reachable(
                                { prefs.back = back },
                                (if (back == Back.Moving) Modifier.focusRequester(first) else Modifier).fillMaxWidth().aspectRatio(16f / 9f).semantics { contentDescription = name; selected = on },
                                color = scheme.surfaceContainerHighest, role = Role.RadioButton,
                                onHold = if (shelf.own) ({ hearth.backs.remove((back as Back.Own).file) }) else null,
                            ) {
                                BackView(back, rememberPicture(back, small = true), Modifier.fillMaxSize()) {
                                    BouncingShapes(Modifier.fillMaxSize().background(scheme.surface), motion = ShapeMotion.Float, config = ExpressiveConfig(count = 6), sizeScale = 0.28f)
                                }
                                if (on) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ms_check), null, Modifier.size(18.dp), scheme.onPrimary) }
                            }
                            Text(name, color = if (on) scheme.primary else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                } }
            }
        } }
    }
    if (adding) FromPhone("Your own wallpaper", 1920, clear = false, onGone = { adding = false }) { picture ->
        scope.launch {
            val file = withContext(Dispatchers.IO) { File(context.cacheDir, "sent.jpg").apply { writeBytes(picture) } }
            hearth.backs.add(Uri.fromFile(file))?.let { prefs.back = Back.Own(it) }
            file.delete()
            adding = false
        }
    }
}

// ---- Colors ----

private val Seeds = listOf(
    0xFFB3261E to "Red", 0xFFD0562B to "Ember", 0xFFE0A100 to "Amber", 0xFF7C9A1E to "Lime", 0xFF2E7D32 to "Green", 0xFF00897B to "Teal",
    0xFF0288D1 to "Blue", 0xFF3F51B5 to "Indigo", 0xFF6750A4 to "Violet", 0xFFB0419B to "Orchid", 0xFFD81B60 to "Pink", 0xFF795548 to "Brown",
).map { (color, name) -> color.toInt() to name }

/** Round ones to pick a color from. */
@Composable
internal fun Seeds(now: Int, onPick: (Int) -> Unit) = Row(Modifier.focusRestorer().focusGroup(), Arrangement.spacedBy(10.dp)) {
    for ((color, name) in Seeds) Reachable({ onPick(color) }, Modifier.size(42.dp).semantics { contentDescription = name; selected = color == now }, corner = 21.dp, grow = 1.18f, color = Color(color), shape = if (color == now) RoundedCornerShape(14.dp) else CircleShape, role = Role.RadioButton) {
        if (color == now) Icon(painterResource(R.drawable.ms_check), null, Modifier.size(22.dp), Color.White)
    }
}
