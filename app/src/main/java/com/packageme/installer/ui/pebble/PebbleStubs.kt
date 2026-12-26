package com.packageme.installer.ui.pebble

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * TV / D-pad navigation is off on a phone build; the components read this local
 * and skip their focus-ring paths when it is false.
 */
val LocalDpadNavigation = compositionLocalOf { false }

/** No-op on a touch build: the alert dialog keeps the same modifier chain as PebbleTube. */
fun Modifier.ignoreHeldOk(): Modifier = this
