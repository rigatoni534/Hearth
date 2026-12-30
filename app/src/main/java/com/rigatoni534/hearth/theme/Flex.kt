package com.rigatoni534.hearth.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.rigatoni534.hearth.R

/*
 * Google Sans Flex, the font the app comes with. It's one file that can be any weight, width,
 * roundness and slant, drawn for any size, so every kind of text gets a cut of its own.
 */


/** A cut of the font: drawn for text of [size] sp, [width] percent wide, with ends [round] percent rounded. */
private fun flex(size: Float, width: Float, round: Float) = FontFamily(
    (4..9).flatMap { w ->
        listOf(FontStyle.Normal, FontStyle.Italic).map { style ->
            flexFont(
                FontWeight(w * 100), style,
                FontVariation.Settings(
                    FontVariation.weight(w * 100), FontVariation.width(width),
                    FontVariation.Setting("opsz", size), FontVariation.Setting("ROND", round),
                    FontVariation.Setting("slnt", if (style == FontStyle.Italic) -10f else 0f),
                ),
            )
        }
    },
)

/** The biggest text: wide, with fully round ends. */
private val Display = flex(48f, 112f, 100f)

/** Titles of pages and sheets, and the lyrics. */
private val Headline = flex(28f, 104f, 100f)
private val Title = flex(18f, 100f, 100f)

/** Text to read keeps its corners: they tell small letters apart. */
val FlexBody = flex(14f, 100f, 0f)

/** Buttons and the small print. */
private val Label = flex(12f, 102f, 60f)

/** Material's type scale in Google Sans Flex. What's emphasized is bolder than usual, which it has the weights for. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val FlexTypography: Typography = Typography().let { t ->
    fun TextStyle.cut(family: FontFamily, weight: Int? = null) = copy(fontFamily = family, fontWeight = weight?.let(::FontWeight) ?: fontWeight)
    Typography(
        displayLarge = t.displayLarge.cut(Display), displayMedium = t.displayMedium.cut(Display), displaySmall = t.displaySmall.cut(Display),
        headlineLarge = t.headlineLarge.cut(Headline), headlineMedium = t.headlineMedium.cut(Headline), headlineSmall = t.headlineSmall.cut(Headline),
        titleLarge = t.titleLarge.cut(Title), titleMedium = t.titleMedium.cut(Title), titleSmall = t.titleSmall.cut(Title),
        bodyLarge = t.bodyLarge.cut(FlexBody), bodyMedium = t.bodyMedium.cut(FlexBody), bodySmall = t.bodySmall.cut(FlexBody),
        labelLarge = t.labelLarge.cut(Label), labelMedium = t.labelMedium.cut(Label), labelSmall = t.labelSmall.cut(Label),
        displayLargeEmphasized = t.displayLargeEmphasized.cut(Display, 700), displayMediumEmphasized = t.displayMediumEmphasized.cut(Display, 700),
        displaySmallEmphasized = t.displaySmallEmphasized.cut(Display, 700), headlineLargeEmphasized = t.headlineLargeEmphasized.cut(Headline, 700),
        headlineMediumEmphasized = t.headlineMediumEmphasized.cut(Headline, 700), headlineSmallEmphasized = t.headlineSmallEmphasized.cut(Headline, 700),
        titleLargeEmphasized = t.titleLargeEmphasized.cut(Title, 700), titleMediumEmphasized = t.titleMediumEmphasized.cut(Title, 700),
        titleSmallEmphasized = t.titleSmallEmphasized.cut(Title, 700), bodyLargeEmphasized = t.bodyLargeEmphasized.cut(FlexBody),
        bodyMediumEmphasized = t.bodyMediumEmphasized.cut(FlexBody), bodySmallEmphasized = t.bodySmallEmphasized.cut(FlexBody),
        labelLargeEmphasized = t.labelLargeEmphasized.cut(Label), labelMediumEmphasized = t.labelMediumEmphasized.cut(Label),
        labelSmallEmphasized = t.labelSmallEmphasized.cut(Label),
    )
}

/** One cut of the font. */
private fun flexFont(weight: FontWeight, style: FontStyle, cut: FontVariation.Settings): Font =
    Font(R.font.google_sans_flex, weight, style, variationSettings = cut)
