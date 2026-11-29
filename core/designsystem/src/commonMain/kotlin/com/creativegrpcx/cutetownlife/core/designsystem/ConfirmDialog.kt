package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog

/**
 * The confirm dialog (D-201 `Confirm dialog`, reusable: deleting a save, skipping the tutorial, leaving a server):
 * [title], what will happen in [message], then [dismissLabel] and [confirmLabel]. With [danger] the confirm label is
 * in `status/danger`. Back, Esc or a tap on the scrim cancels ([onDismiss]).
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Keep",
    danger: Boolean = true,
) {
    Dialog(onDismissRequest = onDismiss) {
        val scale = CuteTown.scale
        PixelPanel(
            Modifier.widthIn(max = scale.dp(DIALOG_WIDTH)).semantics { paneTitle = title },
            padding = Spacing.Space3,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelText(title, style = CuteTown.type.title)
                PixelText(message, color = CuteTown.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    PixelButton(dismissLabel, onDismiss, Modifier.weight(1f))
                    PixelButton(
                        confirmLabel,
                        onConfirm,
                        Modifier.weight(1f),
                        labelColor = if (danger) CuteTown.colors.statusDanger else null,
                    )
                }
            }
        }
    }
}

private const val DIALOG_WIDTH = 180
