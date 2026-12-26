package com.packageme.installer.ui.pebble

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.toSize

/**
 * The window's size in dp, read from the window rather than from the
 * configuration — so it follows multi-window and freeform bounds.
 */
@Composable
fun flowWindowDpSize(): DpSize {
    val density = LocalDensity.current
    val size = LocalWindowInfo.current.containerSize
    return with(density) { DpSize(size.width.toDp(), size.height.toDp()) }
}
