package com.packageme.installer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.packageme.installer.R

/**
 * The face the app draws its text in.
 *
 * OneGitSans is Pebble's own face and the default; Google Sans Flex is the other
 * bundled option. Both ship in the APK, so the choice works offline.
 */
enum class AppFont(val storageId: String, val label: String) {
    ONEGIT("onegit", "OneGit Sans"),
    GOOGLE_SANS("google_sans", "Google Sans Flex"),
    SYSTEM("system", "System");

    companion object {
        fun fromStorage(id: String?): AppFont = entries.firstOrNull { it.storageId == id } ?: ONEGIT
    }
}

private val FontWeights =
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

/**
 * The app's face: OneGitSans, the face Pebble is set in.
 *
 * It is a variable font, so one file carries every weight the type scale asks
 * for — the headings can be as heavy as Pebble wants them without shipping six
 * cut files.
 */
@OptIn(ExperimentalTextApi::class)
val PebbleFontFamily: FontFamily =
    FontFamily(
        listOf(400, 500, 600, 700, 800).map { weight ->
            Font(
                resId = R.font.onegit_sans,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        },
    )

@OptIn(ExperimentalTextApi::class)
val GoogleSansFamily: FontFamily =
    FontFamily(
        listOf(400, 500, 600, 700, 800).map { weight ->
            Font(
                resId = R.font.google_sans_flex,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        },
    )

fun appFontFamily(font: AppFont): FontFamily =
    when (font) {
        AppFont.ONEGIT -> PebbleFontFamily
        AppFont.GOOGLE_SANS -> GoogleSansFamily
        AppFont.SYSTEM -> FontFamily.SansSerif
    }

/**
 * Pebble, stated in Material's vocabulary.
 *
 * A screen asks for a *card*, a *panel*, *ink*, *muted ink* and a *hairline*, and
 * the palette decides what those are. Material's role names carry that mapping:
 * `surface` is the card, `surfaceVariant` is the inset panel, `outline` is the
 * hairline, `primary` is the accent.
 */
@Composable
fun PackageMeTheme(
    dark: Boolean,
    pitchBlack: Boolean = false,
    accent: Color? = null,
    font: AppFont = AppFont.ONEGIT,
    content: @Composable () -> Unit,
) {
    val pal =
        remember(dark, pitchBlack, accent) {
            val night = dark || pitchBlack
            if (accent == null) PebblePalette.sage(night, pitchBlack) else PebblePalette.tinted(night, pitchBlack, accent)
        }
    val scheme = remember(pal) { pal.toColorScheme() }
    val shapes = pebbleShapes()
    val family = remember(font) { appFontFamily(font) }
    val typography = pebbleTypography(family)

    CompositionLocalProvider(LocalPebblePal provides pal) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = shapes,
            typography = typography,
            content = content,
        )
    }
}
