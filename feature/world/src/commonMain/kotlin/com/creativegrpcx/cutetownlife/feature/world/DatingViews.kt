package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The date sheet (CTL-900, D-1302): "A date with Ivy", the three places (one selected), the "Meet at 18:00" line
 * before the evening, why the button is Disabled, and **Ask · Riverside at sunset** pinned in the footer. [layout]
 * forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun DateSheetView(sheet: DateSheetUi, onAction: (WorldAction) -> Unit, layout: SheetLayout? = null) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseDate) },
        modifier = Modifier.testTag(DATE_SHEET_TAG),
        layout = layout,
        footer = {
            sheet.blocked?.let { PixelText(it, Modifier.testTag(DATE_BLOCKED_TAG), color = colors.statusWarning) }
            PixelButton(
                sheet.button,
                { onAction(WorldAction.AskOnDate) },
                Modifier.fillMaxWidth().testTag(DATE_ASK_TAG),
                enabled = sheet.blocked == null,
            )
        },
    ) {
        sheet.meet?.let { PixelText(it, Modifier.testTag(DATE_MEET_TAG), color = colors.textSecondary) }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            sheet.rows.forEach { row ->
                ChoiceRow(
                    selected = row.selected,
                    description = row.label,
                    onClick = { onAction(WorldAction.ChooseDatePlace(row.place)) },
                ) {
                    PixelText(row.label, Modifier.testTag("$DATE_PLACE_TAG-${row.place.name}"))
                }
            }
        }
    }
}

/** The ask-out card (CTL-900): a ConfirmDialog, **Not now** / **Ask her out**. */
@Composable
internal fun AskOutDialog(ask: AskOutUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = ask.title,
        message = ask.body,
        confirmLabel = ask.confirm,
        onConfirm = { onAction(WorldAction.ConfirmAskOut(ask = true)) },
        onDismiss = { onAction(WorldAction.ConfirmAskOut(ask = false)) },
        dismissLabel = ask.dismiss,
        danger = false,
    )
}

/** The date sheet's and the ask card's nodes (UI tests). */
const val DATE_SHEET_TAG = "date-sheet"
const val DATE_MEET_TAG = "date-meet"
const val DATE_BLOCKED_TAG = "date-blocked"
const val DATE_ASK_TAG = "date-ask"
const val DATE_PLACE_TAG = "date-place"
