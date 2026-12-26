package com.packageme.installer.ui.pebble

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Pebble's motion, in Material 3 Expressive's vocabulary.
 *
 * Everything that moves uses a spring that settles without bouncing: a pill that
 * travels, a card that presses in, a sheet that rises. The press scale is the
 * one thing every big control shares — it is what makes a large button feel
 * like a physical thing under the thumb.
 */
object PebbleMotion {
    /** The travel of an indicator, a segment, a colour: about 250 ms, no overshoot. */
    const val FAST = 180

    /** A page change or a sheet: the expressive default spring. */
    fun <T> spatial() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /** Colour, elevation and alpha: no spatial overshoot. */
    fun <T> effects() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)

    val fade = tween<Float>(FAST, easing = FastOutSlowInEasing)
}

/**
 * The press scale: a large control sinks a little under the thumb and springs
 * back when it is let go. Applied to the big buttons and the server cards.
 */
fun Modifier.pebblePress(interaction: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier =
    composed {
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) pressedScale else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            label = "press",
        )
        graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }

/** The same, for a caller that has no interaction source to hand. */
@Composable
fun rememberPressScale(): Pair<MutableInteractionSource, Modifier> {
    val source = androidx.compose.runtime.remember { MutableInteractionSource() }
    return source to Modifier.pebblePress(source)
}
