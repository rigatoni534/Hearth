package com.rigatoni534.hearth.saver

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.hearth.wallpaper.NaturePhoto
import com.rigatoni534.hearth.weather.Effects
import com.rigatoni534.hearth.weather.weatherEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun open(context: Context, photo: NaturePhoto): ImageBitmap? =
    runCatching { context.assets.open("nature/${photo.file}.jpg").use(BitmapFactory::decodeStream) }.getOrNull()?.also { it.prepareToDraw() }?.asImageBitmap()

/** The photos of [back], each for a minute and always slowly on the move, with the weather in front of them. [shades] are so white text can be read on snow and fog too. */
@Composable
fun NatureBackdrop(back: SaverBack, outside: Effects?, shades: List<Brush>, seconds: () -> Float) {
    val context = LocalContext.current
    val photos = remember(back) { back.photos.shuffled() }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photos) {
        var i = 0
        while (photos.isNotEmpty()) {
            withContext(Dispatchers.IO) { open(context, photos[i++ % photos.size]) }?.let { shown = it }
            delay(60_000)
        }
    }
    val front = Modifier.drawWithContent {
        drawContent()
        shades.forEach { drawRect(it) }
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
