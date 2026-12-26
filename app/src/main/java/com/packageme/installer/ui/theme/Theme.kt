package com.packageme.installer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.packageme.installer.R
import com.packageme.installer.ui.PmPrefs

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
 * The PackageMe palette, taken from the old web app's own CSS tokens.
 *
 * The web UI had four themes: Light (#F2F2F2 page, white cards), Dark (#161719),
 * Pitch black (#000000) and Material (the sage wash), plus the accent choices
 * (blue by default, purple, green, pink, amber). These are those numbers.
 */
object PmPalette {
    private fun pal(
        dark: Boolean,
        bg: Long,
        card: Long,
        ink: Long,
        muted: Long,
        divider: Long,
        chip: Long,
        seg: Long,
        accent: Long,
        accentDeep: Long,
        ok: Long = 0xFF2EA043,
        warn: Long = 0xFFC08A1E,
        danger: Long = 0xFFE53935,
    ): PebblePal {
        val c = Color(card)
        val a = Color(accent)
        return PebblePal(
            dark = dark,
            bg = Color(bg),
            bgTop = Color(bg),
            card = c,
            panel = Color(chip),
            ink = Color(ink),
            muted = Color(muted),
            hair = Color(divider),
            chip = Color(chip),
            seg = Color(seg),
            accent = a,
            accentDeep = Color(accentDeep),
            onAccent = if (a.luminance() > 0.45f) Color(0xFF151515) else Color.White,
            soft = if (dark) androidx.compose.ui.graphics.lerp(c, a, 0.22f) else androidx.compose.ui.graphics.lerp(c, a, 0.13f),
            ok = Color(ok),
            warn = Color(warn),
            danger = Color(danger),
        )
    }

    fun light(accent: Color? = null): PebblePal =
        pal(
            false, 0xFFF2F2F2, 0xFFFFFFFF, 0xFF191919, 0xFF767676, 0xFFEFEFEF, 0xFFF0F0F0, 0xFFE8E8E8,
            accent?.let { accentToLong(it) } ?: 0xFF1B6EF3,
            accent?.let { deep(it) } ?: 0xFF1557C0,
        )

    fun dark(accent: Color? = null): PebblePal =
        pal(
            true, 0xFF161719, 0xFF242527, 0xFFF2F2F2, 0xFFB3B3B3, 0xFF333436, 0xFF323335, 0xFF323335,
            accent?.let { accentToLong(it) } ?: 0xFF1B6EF3,
            accent?.let { deep(it) } ?: 0xFF1557C0,
        )

    fun pitch(accent: Color? = null): PebblePal =
        pal(
            true, 0xFF000000, 0xFF0D0D0F, 0xFFF2F2F2, 0xFFA8A8A8, 0xFF1D1D20, 0xFF171719, 0xFF171719,
            accent?.let { accentToLong(it) } ?: 0xFF1B6EF3,
            accent?.let { deep(it) } ?: 0xFF1557C0,
        )

    private fun accentToLong(c: Color): Long =
        (0xFFL shl 24) or
            ((c.red * 255).toLong().toInt().toLong() shl 16) or
            ((c.green * 255).toLong().toInt().toLong() shl 8) or
            (c.blue * 255).toLong().toInt().toLong()

    private fun deep(c: Color): Long = accentToLong(androidx.compose.ui.graphics.lerp(c, Color.Black, 0.18f))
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
        remember(dark, pitchBlack, accent, PmPrefs.theme) {
            val night = dark || pitchBlack
            when (PmPrefs.theme) {
                "material" -> if (accent == null) PebblePalette.sage(night, pitchBlack) else PebblePalette.tinted(night, pitchBlack, accent)
                "pitch" -> PmPalette.pitch(accent)
                "dark" -> PmPalette.dark(accent)
                "light" -> PmPalette.light(accent)
                else -> if (night) PmPalette.dark(accent) else PmPalette.light(accent)
            }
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
