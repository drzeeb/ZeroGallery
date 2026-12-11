package de.zerogallery.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.toSize

/**
 * Window width size classes following Material Design 3's breakpoints
 * (https://m3.material.io/foundations/layout/applying-layout/window-size-classes):
 *
 * - [COMPACT]: < 600dp - most phones in portrait
 * - [MEDIUM]: 600-839dp - phones in landscape, small/foldable tablets
 * - [EXPANDED]: >= 840dp - tablets and desktops
 */
enum class WindowWidthSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

/** Pure, easily unit-testable classification of a width in dp into a [WindowWidthSizeClass]. */
fun windowWidthSizeClassOf(widthDp: Int): WindowWidthSizeClass = when {
    widthDp < 600 -> WindowWidthSizeClass.COMPACT
    widthDp < 840 -> WindowWidthSizeClass.MEDIUM
    else -> WindowWidthSizeClass.EXPANDED
}

/**
 * Reads the current window's width and classifies it. Uses [LocalWindowInfo]'s pixel-based
 * `containerSize` rather than `Configuration.screenWidthDp` - the latter reflects the whole
 * device/activity window rather than this composition's actual container, which can disagree in
 * multi-window/split-screen (lint's `ConfigurationScreenWidthHeight` flags exactly this).
 */
@Composable
fun rememberWindowWidthSizeClass(): WindowWidthSizeClass {
    val containerSize = LocalWindowInfo.current.containerSize
    val widthDp = with(LocalDensity.current) { containerSize.toSize().width.toDp().value.toInt() }
    return windowWidthSizeClassOf(widthDp)
}

