package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** Where a sheet opens: from the bottom (phone portrait) or as the side panel on the right. */
enum class SheetLayout {
    Bottom,
    Side,
    ;

    companion object {
        /** Landscape (wider than high) and desktop open sheets as the side panel; portrait from the bottom. */
        fun of(width: Dp, height: Dp, desktop: Boolean = platformIsDesktop): SheetLayout =
            if (desktop || width > height) Side else Bottom
    }
}

/** True on the desktop app, where sheets always open as the side panel. */
internal expect val platformIsDesktop: Boolean

/**
 * Whether sheets count the platform as desktop (always the side panel). Tests set it to false to lay sheets out as on
 * a phone, bottom in portrait and side in landscape (CTL-872's rotation test).
 */
val LocalDesktopSheets = staticCompositionLocalOf { platformIsDesktop }

/** The side panel's width in art px (D-103). */
internal const val SIDE_PANEL_ART_PX = 180

/** A bottom sheet's maximum height, as a share of the screen. */
internal const val SHEET_MAX_HEIGHT_FRACTION = 0.7f

/**
 * A sheet that fills the screen it is placed in: from the bottom in portrait (full width, at most 70 % of the
 * height, content scrolls, a tap on the scrim closes it), or as the 180 art px side panel docked right in landscape
 * and on desktop (no scrim: the map stays walkable). Title and close on top, then the optional [tabs], then
 * [content], then the optional [footer], pinned below the scrolling content (CTL-808: a sheet's main action stays
 * in view). [layout] overrides the choice from the size. [sideWidth] widens the side panel (art px, never past the
 * screen) for a sheet that lays out two columns there (CTL-822: the Calendar's grid and day detail).
 */
@Composable
fun AdaptiveSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    layout: SheetLayout? = null,
    sideWidth: Int = SIDE_PANEL_ART_PX,
    tabs: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val desktop = LocalDesktopSheets.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val chosen = layout ?: SheetLayout.of(maxWidth, maxHeight, desktop)
        if (chosen == SheetLayout.Bottom) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.overlayScrim)
                    .testTag("sheet:scrim")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Close",
                        onClick = onDismiss,
                    ),
            )
        }
        val placement = when (chosen) {
            SheetLayout.Bottom ->
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * SHEET_MAX_HEIGHT_FRACTION)
                    .testTag("sheet:bottom")

            SheetLayout.Side ->
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(minOf(scale.dp(sideWidth), maxWidth))
                    .testTag("sheet:side")
        }
        PixelPanel(
            placement
                .semantics { paneTitle = title }
                // Taps on the sheet stay on it, not on the scrim below.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(
                Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        if (chosen == SheetLayout.Side) {
                            WindowInsetsSides.End + WindowInsetsSides.Vertical
                        } else {
                            WindowInsetsSides.Bottom
                        },
                    ),
                ),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PixelText(
                        title,
                        Modifier.weight(1f).semantics { heading() },
                        style = CuteTown.type.title,
                        maxLines = 1,
                    )
                    PixelButton("X", onDismiss, contentDescription = "Close")
                }
                tabs?.invoke()
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    content = content,
                )
                // Pinned under the scrolling content: the sheet's main action stays in view (D-203's landscape).
                footer?.invoke(this)
            }
        }
    }
}
