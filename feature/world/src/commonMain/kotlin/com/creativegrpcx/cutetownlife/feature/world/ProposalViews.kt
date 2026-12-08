package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.Composable
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog

/** The propose card (CTL-904): a ConfirmDialog, **Not now** / **Propose**. */
@Composable
internal fun ProposeDialog(propose: ProposeUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = propose.title,
        message = propose.body,
        confirmLabel = propose.confirm,
        onConfirm = { onAction(WorldAction.ConfirmPropose(propose = true)) },
        onDismiss = { onAction(WorldAction.ConfirmPropose(propose = false)) },
        dismissLabel = propose.dismiss,
        danger = false,
    )
}

/** The break-up card (CTL-904): a danger ConfirmDialog, **Not now** / **Break up**. */
@Composable
internal fun BreakUpDialog(card: BreakUpUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = card.title,
        message = card.message,
        confirmLabel = card.confirm,
        onConfirm = { onAction(WorldAction.ConfirmBreakUp(breakUp = true)) },
        onDismiss = { onAction(WorldAction.ConfirmBreakUp(breakUp = false)) },
        dismissLabel = card.dismiss,
        danger = true,
    )
}
