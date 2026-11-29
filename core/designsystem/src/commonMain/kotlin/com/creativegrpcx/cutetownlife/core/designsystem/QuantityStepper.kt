package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay

/** How long a press waits before it repeats, and how often it repeats then. */
private const val REPEAT_AFTER_MS = 400L
private const val REPEAT_EVERY_MS = 80L

/**
 * A quantity stepper (D-102): minus, the amount, plus. Minus is disabled at [min] and plus at [max] (stock, cash,
 * carry weight); holding either repeats. [onValueChange] only ever gets values inside min..max. [label] names the
 * amount for TalkBack and VoiceOver ("Seeds to buy").
 */
@Composable
fun QuantityStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    min: Int,
    max: Int,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    fun step(by: Int) {
        val next = (current + by).coerceIn(min, maxOf(min, max))
        if (next != current) change(next)
    }
    val scale = CuteTown.scale
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RepeatingButton("-", "Decrease $label", enabled && value > min) { step(-1) }
        PixelText(
            value.toString(),
            Modifier
                .widthIn(min = scale.dp(24))
                .semantics {
                    contentDescription = "$label: $value"
                    liveRegion = LiveRegionMode.Polite
                },
            style = CuteTown.type.title.copy(textAlign = TextAlign.Center),
            maxLines = 1,
        )
        RepeatingButton("+", "Increase $label", enabled && value < max) { step(1) }
    }
}

/** A button that steps once on a tap and repeats while held. */
@Composable
private fun RepeatingButton(text: String, description: String, enabled: Boolean, onStep: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled) {
            repeated = false
            delay(REPEAT_AFTER_MS)
            while (true) {
                repeated = true
                step()
                delay(REPEAT_EVERY_MS)
            }
        }
    }
    PixelButton(
        text = text,
        onClick = { if (!repeated) step() },
        enabled = enabled,
        contentDescription = description,
        modifier = Modifier.widthIn(min = CuteTown.scale.dp(ScaleTokens.MIN_TOUCH_ART_PX)),
        interactionSource = interaction,
    )
}
