@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.weatherEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A photo from Wikimedia Commons, in assets/nature. Where each one's from is in CREDITS.md there. */
internal class Photo(val file: String, val name: String, val by: String, val license: String = "CC BY-SA 4.0")

/** What's behind the screensaver. */
enum class SaverBack(val label: String, private vararg val own: Photo) {
    Shapes("Shapes"),
    Nature("All nature"),
    Mountains(
        "Mountains",
        Photo("mountains_1", "Three Sisters from Police Creek", "Jakub Fryš"),
        Photo("mountains_2", "Sunrise in Langtang National Park", "Q-lieb-in"),
        Photo("mountains_3", "Cuernos del Paine", "Pedro Szekely", "CC BY-SA 2.0"),
        Photo("mountains_4", "Lake Sylvester, New Zealand", "Michal Klajban"),
        Photo("mountains_5", "Pink morning in the Gorgany", "Vitalii Bashkatov"),
    ),
    Forests(
        "Forests",
        Photo("forests_1", "Uetliberg in the November fog", "Kuhnmi"),
        Photo("forests_2", "Forest path in Dülmen", "Dietmar Rabich"),
        Photo("forests_3", "Laurel forest in Fanal, Madeira", "Dietmar Rabich"),
        Photo("forests_4", "Morning fog on Kakerdaja bog", "Abrget47j", "CC BY-SA 3.0"),
        Photo("forests_5", "Skäralid, Söderåsen National Park", "Auquamitzi"),
    ),
    Water(
        "Water",
        Photo("water_1", "Skógafoss, Iceland", "Martin Falbisoner"),
        Photo("water_2", "Seljalandsfoss, Iceland", "Diego Delso"),
        Photo("water_3", "Twelve Apostles, Australia", "Dietmar Rabich"),
        Photo("water_4", "Second Beach, Olympic National Park", "King of Hearts"),
        Photo("water_5", "Waves at La Corniche", "Christian Ferrer", "CC BY 4.0"),
    ),
    Night(
        "Night sky",
        Photo("night_1", "Aurora over Eielson Air Force Base, Alaska", "U.S. Air Force, Joshua Strang", "Public domain"),
        Photo("night_2", "Lofoten, Norway", "Johannes Groll", "CC0"),
        Photo("night_3", "Auroras in Estonia", "Tarvo Kuus"),
        Photo("night_4", "Milky Way over the Bolivian Altiplano", "Thomas Fuhrmann"),
        Photo("night_5", "Northern lights in Estonia", "Kristian Pikner"),
    );

    internal val photos: List<Photo> get() = if (this == Nature) entries.flatMap { it.own.asList() } else own.asList()
}

private fun open(context: Context, photo: Photo): ImageBitmap? =
    runCatching { context.assets.open("nature/${photo.file}.jpg").use(BitmapFactory::decodeStream) }.getOrNull()?.also { it.prepareToDraw() }?.asImageBitmap()

/** The photos of [back], each for a minute and always slowly on the move, with the weather in front of them. */
@Composable
internal fun NatureBackdrop(back: SaverBack, outside: Effects?, seconds: () -> Float) {
    val context = LocalContext.current
    val photos = remember(back) { back.photos.shuffled() }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photos) {
        var i = 0
        while (true) {
            withContext(Dispatchers.IO) { open(context, photos[i++ % photos.size]) }?.let { shown = it }
            delay(60_000)
        }
    }
    val front = Modifier.drawWithContent {
        drawContent()
        // So white text can be read on snow and fog too.
        drawRect(Shade)
        drawRect(SideShade)
        if (outside != null) weatherEffects(outside, seconds(), density)
    }
    // The new one comes in on top of the old one, so it never gets dark in between.
    AnimatedContent(shown, Modifier.fillMaxSize().then(front).background(Color.Black), { fadeIn(tween(2_500)) togetherWith ExitTransition.KeepUntilTransitionsFinished }, label = "photo") { photo ->
        val along = remember { Animatable(0f) }
        LaunchedEffect(Unit) { along.animateTo(1f, tween(66_000, easing = LinearEasing)) }
        if (photo != null) Image(
            photo, null,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.05f + 0.07f * along.value
                scaleY = scaleX
                translationX = (along.value - 0.5f) * 0.04f * size.width
            },
            contentScale = ContentScale.Crop,
        )
    }
}

private val Shade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.38f to Color.Black.copy(alpha = 0.12f), 0.5f to Color.Black.copy(alpha = 0.16f), 1f to Color.Black.copy(alpha = 0.68f))

private val SideShade = Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.42f), 0.55f to Color.Transparent)

/** Who took the photos. */
@Composable
internal fun PhotoCredits(onGone: () -> Unit) = Over(onGone) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.reach() }
    val all = SaverBack.Nature.photos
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
