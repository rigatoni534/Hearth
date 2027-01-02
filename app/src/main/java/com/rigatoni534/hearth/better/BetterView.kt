@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.better

import android.app.ActivityOptions
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kyant.backdrop.Backdrop
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.ui.MarqueeText
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.ui.pressedCorner
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.rigatoni534.hearth.better.Element as El

/** What the elements need to know of the widget they're in. */
private class Inside(val images: Map<String, ImageBitmap>, val act: (Does, Any?) -> Unit)

/** An app's Better Widget, in the user's own look. It's asked again whenever the app says something changed. */
@Composable
fun BetterView(item: HomeItem, kind: BetterKind?, frost: Backdrop?, modifier: Modifier = Modifier) {
    val hearth = LocalContext.current.hearth
    val context = LocalContext.current
    val betters = hearth.betters
    val dark = isSystemInDarkTheme()
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(pressedCorner(press, 28.dp, 40.dp))
    val reply = betters.shown[item.id]
    val content = reply?.content
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf<BetterSize?>(null) }
    /** It was asked, and there was no answer. */
    var silent by remember { mutableStateOf(false) }
    val allowed = kind != null && betters.allowed(kind.app)
    var again by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(kind, size, allowed, again) {
        val now = size ?: return@LaunchedEffect
        if (kind == null || !allowed) return@LaunchedEffect
        // Only while someone can see it.
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            suspend fun ask() {
                val new = betters.content(item, kind, now)
                silent = new == null
                if (new != null) betters.shown[item.id] = new
            }
            launch { betters.changes(kind).collect { ask(); delay(FastestMs) } }
            while (true) {
                ask()
                delay(betters.shown[item.id]?.content?.refresh ?: break)
            }
        }
    }
    val act: (Does, Any?) -> Unit = { does, value ->
        when (does) {
            is Does.Open -> {
                val intent = does.intent?.let { betters.shown[item.id]?.intents?.get(it) }
                if (intent == null) betters.open(kind?.app ?: item.key.substringBefore('/')) else runCatching {
                    val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        @Suppress("DEPRECATION")
                        ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
                    } else null
                    intent.send(context, 0, null, null, null, null, options)
                }
            }
            is Does.Call -> size?.let { now ->
                if (kind != null) scope.launch { betters.act(item, kind, now, does, value)?.let { betters.shown[item.id] = it } }
            }
        }
    }
    BetterTheme(content?.seed) {
        val scheme = MaterialTheme.colorScheme
        val under = content?.background?.let { colorOf(it, scheme) }
        BoxWithConstraints(
            modifier.fillMaxSize().pressSquish(press, 0.98f)
                .then(if (under == null) Modifier.frosted(frost, shape, scheme.surfaceContainerHigh) else Modifier.clip(shape).background(under)).clip(shape)
                .then(
                    when {
                        !allowed -> Modifier.clickable(press, LocalIndication.current) { kind?.let { betters.ask(it, item) } }
                        reply == null -> Modifier.clickable(press, LocalIndication.current) { if (silent) again++ }
                        content?.tap != null -> Modifier.clickable(press, LocalIndication.current) { act(content.tap, null) }
                        else -> Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val now = BetterSize(maxWidth.value.toInt(), maxHeight.value.toInt(), dark)
            LaunchedEffect(now) {
                // While it's made bigger or smaller, only what it ends up as.
                if (size != null) delay(120)
                size = now
            }
            val name = item.label.ifEmpty { kind?.appLabel ?: "This app" }
            when {
                kind == null -> if (betters.looked) Waiting(null, "$name isn't there anymore")
                !allowed -> Waiting(kind, "${kind.appLabel} is turned off. Tap to allow it.")
                reply == null -> Waiting(kind, if (silent && kind.service == null) "${kind.appLabel} doesn't answer. Tap to try again." else null)
                else -> CompositionLocalProvider(LocalContentColor provides (content?.background?.let { onColorOf(it, scheme) } ?: scheme.onSurface)) {
                    val inside = remember(reply, act) { Inside(reply.images, act) }
                    content?.body?.let { Box(Modifier.fillMaxSize().padding(content.padding.dp), contentAlignment = Alignment.Center) { Show(it, inside, fillOf(it)) } }
                }
            }
        }
    }
}

/** The fastest a widget is asked again, however often its app calls. */
private const val FastestMs = 200L

/** The biggest group fills the widget, like a page. */
private fun fillOf(it: El) = if (it is El.Group) Modifier.fillMaxSize() else Modifier

@Composable
private fun Waiting(kind: BetterKind?, why: String?) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    val roomy = maxWidth >= 150.dp && maxHeight >= 110.dp
    Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        if (kind != null) BetterIcon(kind, if (roomy) 48.dp else 40.dp)
        if (why != null && (roomy || kind == null)) Text(why, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** The widget's own picture, or else its app's icon. */
@Composable
fun BetterIcon(kind: BetterKind, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = if (BuildConfig.TV) null else context.hearth.apps.ofPackage(kind.app)
    val own by produceState<ImageBitmap?>(null, kind) {
        if (kind.icon != 0 || app == null) value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = if (kind.icon != 0) ResourcesCompat.getDrawable(context.packageManager.getResourcesForApplication(kind.app), kind.icon, null) else context.packageManager.getApplicationIcon(kind.app)
                drawable?.toBitmap(192, 192)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val picture = own
        if (picture != null) Image(picture, null, Modifier.fillMaxSize().clip(RoundedCornerShape(size / 4))) else if (app != null) IconImage(app, size = size)
    }
}

/** The user's own colors, or ones made from the [seed] that the app gave. */
@Composable
private fun BetterTheme(seed: Int?, content: @Composable () -> Unit) {
    if (seed == null) return content()
    val dark = isSystemInDarkTheme()
    val scheme = remember(seed, dark) { dynamicColorScheme(seedColor = Color(seed), isDark = dark, style = PaletteStyle.Content, specVersion = ColorSpec.SpecVersion.SPEC_2025) }
    MaterialTheme(com.rigatoni534.hearth.theme.blendInto(scheme), motionScheme = MaterialTheme.motionScheme, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography, content = content)
}

// ---- The elements ----

@Composable
private fun Show(it: El, inside: Inside, modifier: Modifier) {
    val frame = it.frame
    val scheme = MaterialTheme.colorScheme
    val shape = shapeOf(frame)
    val press = remember { MutableInteractionSource() }
    // These do something of their own when they're touched.
    val tap = frame.tap.takeIf { _ -> it !is El.Press && it !is El.Toggle && it !is El.Slide && it !is El.Choices }
    val outer = modifier
        .then(if (frame.fill) Modifier.fillMaxSize() else Modifier)
        .then(if (frame.width != null) Modifier.width(frame.width.dp) else Modifier)
        .then(if (frame.height != null) Modifier.height(frame.height.dp) else Modifier)
        .then(if (tap != null) Modifier.pressSquish(press) else Modifier)
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .then(frame.background?.let { b -> colorOf(b, scheme) }?.let { b -> Modifier.background(b) } ?: Modifier)
        .then(if (tap != null) Modifier.clickable(press, LocalIndication.current, role = Role.Button) { inside.act(tap, null) } else Modifier)
        .then(frame.about?.let { a -> Modifier.semantics { contentDescription = a } } ?: Modifier)
        .padding(frame.padding.dp)
    val ink = frame.background?.let { b -> onColorOf(b, scheme) } ?: LocalContentColor.current
    CompositionLocalProvider(LocalContentColor provides ink) {
        when (it) {
            is El.Group -> Group(it, inside, outer)
            is El.Words -> {
                val style = styleOf(it.style, it.bold)
                val color = it.ink?.let { i -> colorOf(i, scheme) } ?: ink
                val align = when (it.align) { "center" -> TextAlign.Center; "end" -> TextAlign.End; else -> TextAlign.Start }
                if (it.slide) MarqueeText(it.text, style, outer, color = color, align = align)
                else Text(it.text, outer, color, style = style, textAlign = align, maxLines = it.lines, overflow = TextOverflow.Ellipsis)
            }
            is El.Time -> Time(it, it.ink?.let { i -> colorOf(i, scheme) } ?: ink, outer)
            is El.Picture -> inside.images[it.image]?.let { p -> Image(p, null, outer, contentScale = if (it.fit) ContentScale.Fit else ContentScale.Crop) } ?: Spacer(outer)
            is El.Sign -> inside.images[it.image]?.let { p -> Icon(p, null, outer.size(it.size.dp), it.ink?.let { i -> colorOf(i, scheme) } ?: ink) }
            is El.Press -> PressButton(it, inside, outer)
            is El.Toggle -> Toggle(it, inside, outer)
            is El.Slide -> Slide(it, inside, outer)
            is El.Progress -> Progress(it, outer)
            is El.Bars -> Bars(it, outer)
            is El.Choices -> Choices(it, inside, outer)
            is El.Gap -> Spacer(outer.size(it.size.dp))
        }
    }
}

@Composable
private fun Group(it: El.Group, inside: Inside, modifier: Modifier) {
    val gap = it.gap.dp
    when (it.way) {
        El.Way.Column -> Column(
            modifier,
            when (it.arrange) { "center" -> Arrangement.spacedBy(gap, Alignment.CenterVertically); "end" -> Arrangement.spacedBy(gap, Alignment.Bottom); "between" -> Arrangement.SpaceBetween; else -> Arrangement.spacedBy(gap) },
            when (it.align) { "center" -> Alignment.CenterHorizontally; "end" -> Alignment.End; else -> Alignment.Start },
        ) { for (one in it.children) Show(one, inside, if (one.frame.weight != null) Modifier.weight(one.frame.weight!!).fillMaxWidth() else if (wide(one)) Modifier.fillMaxWidth() else Modifier) }
        El.Way.Row -> Row(
            if (it.scroll) modifier.horizontalScroll(rememberScrollState()) else modifier,
            when (it.arrange) { "center" -> Arrangement.spacedBy(gap, Alignment.CenterHorizontally); "end" -> Arrangement.spacedBy(gap, Alignment.End); "between" -> Arrangement.SpaceBetween; else -> Arrangement.spacedBy(gap) },
            when (it.align) { "start" -> Alignment.Top; "end" -> Alignment.Bottom; else -> Alignment.CenterVertically },
        ) { for (one in it.children) Show(one, inside, if (one.frame.weight != null && !it.scroll) Modifier.weight(one.frame.weight!!) else Modifier) }
        El.Way.Box -> Box(
            modifier,
            when (it.align) {
                "top_start" -> Alignment.TopStart; "top" -> Alignment.TopCenter; "top_end" -> Alignment.TopEnd
                "start" -> Alignment.CenterStart; "end" -> Alignment.CenterEnd
                "bottom_start" -> Alignment.BottomStart; "bottom" -> Alignment.BottomCenter; "bottom_end" -> Alignment.BottomEnd
                else -> Alignment.Center
            },
        ) { for (one in it.children) Show(one, inside, Modifier) }
    }
}

/** What's as wide as the column it's in, without having to say so. */
private fun wide(it: El) = it.frame.width == null && (it is El.Slide || it is El.Progress && !it.round || it is El.Bars || it is El.Choices || it is El.Toggle || it is El.Group && it.way == El.Way.Row)

@Composable
private fun Time(it: El.Time, color: Color, modifier: Modifier) {
    val clock24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(it) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000 - now % 1_000 + 5)
        }
    }
    val text = if (it.at == null) android.text.format.DateFormat.format(if (clock24) "HH:mm" else "h:mm", now).toString() else {
        val s = (if (it.down) it.at - now + 999 else now - it.at).coerceAtLeast(0) / 1000
        if (s >= 3600) String.format(Locale.getDefault(), "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60)
    }
    Text(text, modifier, color, style = styleOf(it.style, it.bold).copy(fontFeatureSettings = "tnum"), maxLines = 1)
}

@Composable
private fun PressButton(it: El.Press, inside: Inside, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val (under, ink) = when (it.look) {
        "tonal" -> scheme.secondaryContainer to scheme.onSecondaryContainer
        "text" -> Color.Transparent to scheme.primary
        "tertiary" -> scheme.tertiary to scheme.onTertiary
        else -> scheme.primary to scheme.onPrimary
    }
    val alpha = if (it.enabled) 1f else 0.38f
    Row(
        modifier.pressSquish(press).clip(RoundedCornerShape(pressedCorner(press, 24.dp, 12.dp))).background(under.copy(alpha = under.alpha * alpha))
            .clickable(press, LocalIndication.current, it.enabled && it.frame.tap != null, role = Role.Button) { it.frame.tap?.let { t -> inside.act(t, null) } }
            .heightIn(min = 40.dp).padding(horizontal = if (it.text == null) 10.dp else 16.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        it.image?.let(inside.images::get)?.let { p -> Icon(p, null, Modifier.size(20.dp), ink.copy(alpha = alpha)) }
        if (it.text != null) Text(it.text, color = ink.copy(alpha = alpha), style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Toggle(it: El.Toggle, inside: Inside, modifier: Modifier) {
    // It flips right away. The app's answer has the last word.
    var on by remember(it) { mutableStateOf(it.on) }
    Row(
        modifier.toggleable(on, role = Role.Switch) { new -> on = new; it.frame.tap?.let { t -> inside.act(t, new) } },
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (it.text != null) Text(it.text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Switch(on, null)
    }
}

@Composable
private fun Slide(it: El.Slide, inside: Inside, modifier: Modifier) {
    var value by remember(it) { mutableFloatStateOf(it.value) }
    Slider(value, { new -> value = new }, modifier, valueRange = it.from..it.to, steps = it.steps, onValueChangeFinished = { it.frame.tap?.let { t -> inside.act(t, value) } })
}

@Composable
private fun Progress(it: El.Progress, modifier: Modifier) {
    val color = it.ink?.let { i -> colorOf(i, MaterialTheme.colorScheme) } ?: MaterialTheme.colorScheme.primary
    val moving = it.since != null && it.until != null && it.until > it.since
    fun along() = ((System.currentTimeMillis() - (it.since ?: 0)).toFloat() / ((it.until ?: 0) - (it.since ?: 0))).coerceIn(0f, 1f)
    var at by remember(it) { mutableFloatStateOf(if (moving) along() else it.value) }
    if (moving) LaunchedEffect(it) {
        while (at < 1f) {
            delay(500)
            at = along()
        }
    }
    val shown by animateFloatAsState(at, MaterialTheme.motionScheme.slowSpatialSpec(), label = "progress")
    val track = color.copy(alpha = 0.25f)
    val waves: (Float) -> Float = { p -> if (it.wavy && p > 0.04f && p < 0.96f) 1f else 0f }
    if (it.round) CircularWavyProgressIndicator({ shown.coerceIn(0f, 1f) }, modifier, color, track, amplitude = waves)
    else LinearWavyProgressIndicator({ shown.coerceIn(0f, 1f) }, modifier, color, track, amplitude = waves)
}

@Composable
private fun Bars(it: El.Bars, modifier: Modifier) {
    if (it.values.isEmpty()) return Spacer(modifier)
    val scheme = MaterialTheme.colorScheme
    val color = it.ink?.let { i -> colorOf(i, scheme) } ?: scheme.primary
    val most = it.values.max().coerceAtLeast(0.0001f)
    val motion = MaterialTheme.motionScheme
    Row(modifier.heightIn(min = 32.dp), Arrangement.spacedBy(if (it.values.size > 14) 2.dp else 6.dp)) {
        for ((i, value) in it.values.withIndex()) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            val part by animateFloatAsState(value / most, motion.defaultSpatialSpec(), label = "bar")
            val ink = if (it.marked == null || it.marked == i) color else color.copy(alpha = 0.4f)
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                val w = minOf(size.width, 28.dp.toPx())
                val h = (size.height * part).coerceIn(minOf(w, size.height), size.height)
                drawRoundRect(ink, Offset((size.width - w) / 2, size.height - h), Size(w, h), CornerRadius(w / 2))
            }
            it.labels.getOrNull(i)?.let { l -> Text(l, style = MaterialTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = if (it.marked == i) 1f else 0.7f), maxLines = 1) }
        }
    }
}

/** A row to pick one from: with their names, or as swatches of color. */
@Composable
private fun Choices(it: El.Choices, inside: Inside, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    var picked by remember(it) { mutableStateOf(it.picked) }
    Row(modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        for (one in it.all) {
            val on = one.id == picked
            val press = remember(one.id) { MutableInteractionSource() }
            val under by animateColorAsState(if (on) scheme.primary else scheme.surfaceContainerHighest, motion.defaultEffectsSpec(), label = "picked")
            val swatch = one.colors.isNotEmpty()
            Column(
                Modifier.pressSquish(press).clip(RoundedCornerShape(pressedCorner(press, if (on) 24.dp else 14.dp))).background(under)
                    .selectable(on, press, LocalIndication.current, role = Role.RadioButton) { picked = one.id; it.frame.tap?.let { t -> inside.act(t, one.id) } }
                    .then(if (swatch) Modifier.padding(6.dp) else Modifier.padding(horizontal = 14.dp, vertical = 9.dp)),
                Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
            ) {
                val ink = if (on) scheme.onPrimary else scheme.onSurface
                if (swatch) Swatch(one.colors, if (one.text == null) one.id else null)
                one.image?.let(inside.images::get)?.let { p -> Image(p, null, Modifier.size(32.dp)) }
                if (one.text != null) Text(one.text, Modifier.padding(horizontal = if (swatch) 4.dp else 0.dp), ink, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

/** Up to four colors in a circle: one half, and the others share the rest. */
@Composable
private fun Swatch(colors: List<Int>, name: String?) = Canvas(Modifier.size(40.dp).clip(CircleShape).then(if (name != null) Modifier.semantics { contentDescription = name } else Modifier)) {
    drawRect(Color(colors[0]))
    val rest = colors.drop(1)
    for ((i, color) in rest.withIndex()) drawRect(Color(color), Offset(size.width * i / rest.size, size.height / 2), Size(size.width / rest.size + 1, size.height / 2))
}

// ---- Names for looks ----

@Composable
private fun styleOf(name: String, bold: Boolean): TextStyle {
    val t = MaterialTheme.typography
    return when (name) {
        "display" -> if (bold) t.displayMediumEmphasized else t.displayMedium
        "headline" -> if (bold) t.headlineMediumEmphasized else t.headlineMedium
        "title" -> if (bold) t.titleMediumEmphasized else t.titleMedium
        "title_large" -> if (bold) t.titleLargeEmphasized else t.titleLarge
        "label" -> if (bold) t.labelMediumEmphasized else t.labelMedium
        "small" -> if (bold) t.bodySmallEmphasized else t.bodySmall
        else -> if (bold) t.bodyMediumEmphasized else t.bodyMedium
    }
}

private val Roles: Map<String, Pair<(ColorScheme) -> Color, (ColorScheme) -> Color>> = mapOf(
    "primary" to (ColorScheme::primary to ColorScheme::onPrimary),
    "secondary" to (ColorScheme::secondary to ColorScheme::onSecondary),
    "tertiary" to (ColorScheme::tertiary to ColorScheme::onTertiary),
    "error" to (ColorScheme::error to ColorScheme::onError),
    "primary_container" to (ColorScheme::primaryContainer to ColorScheme::onPrimaryContainer),
    "secondary_container" to (ColorScheme::secondaryContainer to ColorScheme::onSecondaryContainer),
    "tertiary_container" to (ColorScheme::tertiaryContainer to ColorScheme::onTertiaryContainer),
    "error_container" to (ColorScheme::errorContainer to ColorScheme::onErrorContainer),
    "surface" to (ColorScheme::surface to ColorScheme::onSurface),
    "surface_low" to (ColorScheme::surfaceContainerLow to ColorScheme::onSurface),
    "surface_high" to (ColorScheme::surfaceContainerHighest to ColorScheme::onSurface),
    "muted" to (ColorScheme::onSurfaceVariant to ColorScheme::surface),
    "outline" to (ColorScheme::outline to ColorScheme::surface),
)

private fun colorOf(it: Ink, scheme: ColorScheme): Color? = when (it) {
    is Ink.Exact -> Color(it.argb)
    is Ink.Role -> if (it.name.startsWith("on_")) Roles[it.name.drop(3)]?.second?.invoke(scheme) else Roles[it.name]?.first?.invoke(scheme)
}

/** What can be read on top of it. */
private fun onColorOf(it: Ink, scheme: ColorScheme): Color = when (it) {
    is Ink.Exact -> if (Color(it.argb).luminance() > 0.4f) Color(0xFF1B1B1F) else Color.White
    is Ink.Role -> Roles[it.name]?.second?.invoke(scheme) ?: scheme.onSurface
}

@Composable
private fun shapeOf(frame: Frame): Shape? {
    val name = frame.shape ?: return frame.corner?.let { RoundedCornerShape(it.dp) }
    return when (name) {
        "circle", "pill" -> CircleShape
        "square" -> MaterialShapes.Square.toShape()
        "slanted" -> MaterialShapes.Slanted.toShape()
        "arch" -> MaterialShapes.Arch.toShape()
        "oval" -> MaterialShapes.Oval.toShape()
        "diamond" -> MaterialShapes.Diamond.toShape()
        "pentagon" -> MaterialShapes.Pentagon.toShape()
        "gem" -> MaterialShapes.Gem.toShape()
        "sunny" -> MaterialShapes.Sunny.toShape()
        "very_sunny" -> MaterialShapes.VerySunny.toShape()
        "cookie_4" -> MaterialShapes.Cookie4Sided.toShape()
        "cookie_6" -> MaterialShapes.Cookie6Sided.toShape()
        "cookie_7" -> MaterialShapes.Cookie7Sided.toShape()
        "cookie_9" -> MaterialShapes.Cookie9Sided.toShape()
        "cookie_12" -> MaterialShapes.Cookie12Sided.toShape()
        "clover_4" -> MaterialShapes.Clover4Leaf.toShape()
        "clover_8" -> MaterialShapes.Clover8Leaf.toShape()
        "burst" -> MaterialShapes.Burst.toShape()
        "soft_burst" -> MaterialShapes.SoftBurst.toShape()
        "flower" -> MaterialShapes.Flower.toShape()
        "puffy" -> MaterialShapes.Puffy.toShape()
        "ghostish" -> MaterialShapes.Ghostish.toShape()
        "bun" -> MaterialShapes.Bun.toShape()
        "heart" -> MaterialShapes.Heart.toShape()
        else -> null
    }
}
