package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind

/** The two panel styles (D-102 Panel): a raised panel and an inset well inside one. */
enum class PanelStyle { Panel, Inset }

/**
 * A panel (D-102): notched 1 px corners, edges that stretch like a 9-slice. Panel has a 2 px bottom shade, Inset a
 * 1 px top shade. Content sits [padding] art px inside the border (4 by default).
 */
@Composable
fun PixelPanel(
    modifier: Modifier = Modifier,
    style: PanelStyle = PanelStyle.Panel,
    padding: Int = Spacing.Space1,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    Box(
        modifier
            .drawBehind {
                pixels(scale.px(this)) {
                    when (style) {
                        PanelStyle.Panel -> notchedBox(
                            0,
                            0,
                            width,
                            height,
                            fill = colors.panelFill,
                            border = colors.panelBorder,
                            shade = colors.panelFillShade,
                            shadeBottom = 2,
                        )

                        PanelStyle.Inset -> notchedBox(
                            0,
                            0,
                            width,
                            height,
                            fill = colors.insetFill,
                            border = colors.insetBorder,
                            shade = colors.insetFillShade,
                            shadeTop = 1,
                        )
                    }
                }
            }
            .padding(scale.dp(padding + 1)),
        content = content,
    )
}
