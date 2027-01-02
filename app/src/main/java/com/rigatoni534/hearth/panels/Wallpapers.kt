@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import kotlinx.coroutines.launch
import com.rigatoni534.hearth.weather.Season
import com.rigatoni534.hearth.wallpaper.rememberPicture
import com.rigatoni534.hearth.wallpaper.NaturePhoto
import com.rigatoni534.hearth.wallpaper.Drawn
import com.rigatoni534.hearth.wallpaper.BackView
import com.rigatoni534.hearth.wallpaper.Back
import com.rigatoni534.hearth.wallpaper.ArtView
import com.rigatoni534.hearth.ui.Choices
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.Image
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Environment
import android.os.Build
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.shapes.BouncingShapes
import com.rigatoni534.hearth.shapes.ExpressiveConfig
import com.rigatoni534.hearth.shapes.ShapeMotion
import com.rigatoni534.hearth.ui.outlined
import com.rigatoni534.hearth.ui.pressSquish
import kotlin.math.roundToInt

private val ShapeMotion.about get() = when (this) {
    ShapeMotion.Float -> "Shapes that drift around and bump into each other"
    ShapeMotion.Bounce -> "Shapes that fall and bounce up off the floor"
    ShapeMotion.Spin -> "Shapes that each spin at their own pace"
    ShapeMotion.React -> "Shapes that wake up wherever you touch"
}

private enum class Kind(val label: String) { Moving("Moving"), Art("Material"), Nature("Nature"), Yours("Yours") }

private val Back.kind get() = when (this) {
    Back.Moving -> Kind.Moving
    is Back.Art -> Kind.Art
    is Back.Landscape, is Back.Photo -> Kind.Nature
    is Back.Own, Back.Phone -> Kind.Yours
}

/** All the wallpapers. Picking one puts it behind the homescreen right away. */
@Composable
fun Wallpapers(prefs: Prefs, frost: Backdrop?, onGone: () -> Unit) = Sheet(frost, full = false, onGone) {
    val hearth = LocalContext.current.hearth
    val scope = rememberCoroutineScope()
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    val back = prefs.back
    var kind by remember { mutableStateOf(back.kind) }
    val add = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { hearth.backs.add(uri)?.let { prefs.back = Back.Own(it) } }
    }
    Column(Modifier.padding(bottom = 16.dp).navigationBarsPadding(), Arrangement.spacedBy(12.dp)) {
        Text("Wallpapers", Modifier.padding(horizontal = 20.dp), style = type.headlineSmallEmphasized, color = scheme.onSurface)
        Choices(Kind.entries, kind, { it.label }, { kind = it }, Modifier.padding(horizontal = 16.dp))
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (kind) {
                Kind.Moving -> items(ShapeMotion.entries, key = { it.id }) { one ->
                    Thumb(one.name, one.about, back == Back.Moving && prefs.wallpaper == one, { prefs.wallpaper = one; prefs.back = Back.Moving }) {
                        BouncingShapes(Modifier.fillMaxSize().background(scheme.surface), motion = one, config = prefs.tuning(one).copy(count = 6), sizeScale = 0.28f)
                    }
                }
                Kind.Art -> items(Drawn.entries, key = { it.name }) { art ->
                    Thumb(art.label, art.label, back == Back.Art(art), { prefs.back = Back.Art(art) }) { ArtView(art, Modifier.fillMaxSize()) }
                }
                Kind.Nature -> {
                    item(key = "live") { Land(null, prefs) }
                    items(Season.entries, key = { it.name }) { Land(it, prefs) }
                    items(NaturePhoto.All, key = { it.file }) { photo ->
                        val one = Back.Photo(photo)
                        Thumb(photo.name, photo.name, back == one, { prefs.back = one }) { PictureOf(one) }
                    }
                }
                Kind.Yours -> {
                    item(key = "add") {
                        Thumb("Add", "Add a picture", false, { add.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Box(Modifier.fillMaxSize().background(scheme.primaryContainer), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ms_add), null, Modifier.size(32.dp), scheme.onPrimaryContainer) }
                        }
                    }
                    item(key = "phone") { Thumb("Phone's", "The phone's own wallpaper", back == Back.Phone, { prefs.back = Back.Phone }) { BackView(Back.Phone, rememberPicture(Back.Phone, small = true), Modifier.fillMaxSize()) { } } }
                    items(prefs.ownBacks.reversed(), key = { it }) { file ->
                        val one = Back.Own(file)
                        Thumb("", "Your picture", back == one, { prefs.back = one }) { PictureOf(one) }
                    }
                }
            }
        }
        // What can be changed about the one that's on, when it's in this list.
        if (back.kind == kind) Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (back == Back.Moving) MovingTuning(prefs)
            if (back is Back.Photo) Credit(back.photo)
            if (back == Back.Landscape(null)) Note(if (hearth.weather.weather == null) "Goes along with the day, and once you pick a place in Weather, with the real weather too." else "Goes along with the real weather, the day and the season.")
            if (back == Back.Phone && Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) Note("Live ones work too. Glass shows its colors instead of the picture, unless you turn on Files in Hearth's search settings: Android needs that permission for it.")
            if (back != Back.Moving && back !is Back.Art) {
                Column {
                    Tuning("Darker", prefs.backDim, 0f..0.7f) { prefs.backDim = it }
                    if (back.pictured && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && back != Back.Phone) Tuning("Blur", prefs.backBlur, 0f..1f) { prefs.backBlur = it }
                }
            }
            if (back is Back.Own) TextButton({ hearth.backs.remove(back.file) }, ButtonDefaults.shapes(), Modifier.align(Alignment.End)) { Text("Remove picture") }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(horizontal = 4.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

/** Who took it, as the licenses ask. Tap it for where it's from. */
@Composable
private fun Credit(photo: NaturePhoto) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    Text(
        "${photo.name}. Photo by ${photo.by}, ${photo.license}, cut to fit.",
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { NaturePhoto.linkOf(context, photo)?.let { runCatching { links.openUri(it) } } }.padding(4.dp),
        MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Land(season: Season?, prefs: Prefs) {
    val one = Back.Landscape(season)
    Thumb(season?.name ?: "Live", season?.name ?: "Goes along with the real weather", prefs.back == one, { prefs.back = one }) { BackView(one, null, Modifier.fillMaxSize()) { } }
}

@Composable
private fun PictureOf(back: Back) {
    val image = rememberPicture(back, small = true)?.image
    if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

@Composable
private fun Thumb(name: String, about: String, on: Boolean, onPick: () -> Unit, picture: @Composable () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        Modifier.width(88.dp).pressSquish(press).clickable(press, null, role = Role.RadioButton, onClick = onPick).semantics(mergeDescendants = true) { selected = on; contentDescription = about },
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(148.dp).clip(shape).background(scheme.surfaceContainerHighest).then(if (on) Modifier.outlined(scheme.primary, shape, 3.dp) else Modifier)) { picture() }
        if (name.isNotEmpty()) Text(name, style = if (on) type.labelLargeEmphasized else type.labelLarge, color = if (on) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How the shapes move. */
@Composable
private fun MovingTuning(prefs: Prefs) {
    val now = prefs.wallpaper
    val tuning = prefs.tuning(now)
    fun tune(to: ExpressiveConfig) = prefs.tune(now, to)
    Column {
        Tuning("Speed", tuning.speed, ExpressiveConfig.SpeedRange) { tune(tuning.copy(speed = it)) }
        Tuning("Size", tuning.size, ExpressiveConfig.SizeRange) { tune(tuning.copy(size = it)) }
        Tuning("Shapes", tuning.count.toFloat(), ExpressiveConfig.MinCount.toFloat()..ExpressiveConfig.MaxCount.toFloat()) { tune(tuning.copy(count = it.roundToInt())) }
        Tuning("Jelly", tuning.jelly, ExpressiveConfig.JellyRange) { tune(tuning.copy(jelly = it)) }
        val name = ExpressiveConfig.extraLabel(now)
        val range = ExpressiveConfig.extraRange(now)
        if (name != null && range != null) Tuning(name, tuning.extra, range) { tune(tuning.copy(extra = it)) }
        TextButton({ tune(ExpressiveConfig.Home) }, Modifier.align(Alignment.End), enabled = tuning != ExpressiveConfig.Home) { Text("Reset ${now.name}") }
    }
}

/** A named slider. */
@Composable
fun Tuning(name: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    var held by remember { mutableStateOf<Float?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(96.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        Slider(
            (held ?: value).coerceIn(range), { held = it; onChange(it) }, Modifier.weight(1f).semantics { contentDescription = name },
            onValueChangeFinished = { held = null }, valueRange = range,
        )
    }
}
