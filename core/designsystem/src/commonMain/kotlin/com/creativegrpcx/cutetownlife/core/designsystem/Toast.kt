package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/** What a toast tells (D-102 Toast Type); the message must make sense without the accent colour. */
enum class ToastType { Info, Positive, Warning, Danger }

/** One toast: [message] of [type]. */
data class ToastMessage(val message: String, val type: ToastType = ToastType.Info)

/** Toasts hide after 3 s, except Danger, which waits for a tap. */
const val TOAST_AUTO_HIDE_MS: Long = 3_000L

/**
 * The toast on screen, as state: [show] replaces the current one. Screens keep it in their UI state's reach (one
 * per screen) and draw it with [ToastHost].
 */
@Stable
class ToastState {
    var current: ToastMessage? by mutableStateOf(null)
        private set

    fun show(message: ToastMessage) {
        current = message
    }

    fun dismiss() {
        current = null
    }
}

/** Draws [state]'s toast, hides it after [TOAST_AUTO_HIDE_MS] (not Danger), and on a tap. */
@Composable
fun ToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val toast = state.current ?: return
    LaunchedEffect(toast) {
        if (toast.type != ToastType.Danger) {
            delay(TOAST_AUTO_HIDE_MS)
            state.dismiss()
        }
    }
    PixelToast(toast, modifier.clickable(onClickLabel = "Dismiss") { state.dismiss() })
}

/** A toast (D-102): 164 art px wide, a 3 px accent bar on the left in the type's status colour. */
@Composable
fun PixelToast(toast: ToastMessage, modifier: Modifier = Modifier) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    val accent = when (toast.type) {
        ToastType.Info -> colors.statusInfo
        ToastType.Positive -> colors.statusPositive
        ToastType.Warning -> colors.statusWarning
        ToastType.Danger -> colors.statusDanger
    }
    Box(
        modifier
            .width(scale.dp(164))
            .semantics {
                liveRegion = if (toast.type == ToastType.Danger) LiveRegionMode.Assertive else LiveRegionMode.Polite
            }
            .drawBehind {
                pixels(scale.px(this)) {
                    notchedBox(
                        0,
                        0,
                        width,
                        height,
                        fill = colors.panelFill,
                        border = colors.panelBorder,
                        shade = colors.panelFillShade,
                        shadeBottom = 2,
                    )
                    rect(accent, 1, 1, 3, height - 2)
                }
            }
            .padding(
                start = scale.dp(4 + Spacing.Space1),
                end = scale.dp(1 + Spacing.Space1),
                top = scale.dp(1 + Spacing.Space1),
                bottom = scale.dp(3 + Spacing.Space1),
            ),
    ) {
        PixelText(toast.message)
    }
}
