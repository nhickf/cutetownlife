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
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The chore sheet (CTL-906, D-1303): "A chore for Ivy", the two chores (a blocked one dimmed with the engine's reason),
 * **Every day** / **Just today**, the chore asked now, when it runs ("Tomorrow at 6:00") and **Ask** pinned in the
 * footer. [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun ChoreSheetView(sheet: ChoreSheetUi, onAction: (WorldAction) -> Unit, layout: SheetLayout? = null) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseChore) },
        modifier = Modifier.testTag(CHORE_SHEET_TAG),
        layout = layout,
        footer = {
            PixelText(sheet.runs, Modifier.testTag(CHORE_RUNS_TAG), color = colors.textSecondary)
            // CTL-972: a helper's full-chore note.
            sheet.note?.let { PixelText(it, Modifier.testTag(CHORE_NOTE_TAG), color = colors.textSecondary) }
            sheet.blocked?.let { PixelText(it, Modifier.testTag(CHORE_BLOCKED_TAG), color = colors.statusWarning) }
            PixelButton(
                sheet.button,
                { onAction(WorldAction.AskChore) },
                Modifier.fillMaxWidth().testTag(CHORE_ASK_TAG),
                enabled = sheet.blocked == null,
            )
        },
    ) {
        sheet.asked?.let { PixelText(it, Modifier.testTag(CHORE_ASKED_TAG), color = colors.statusPositive) }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            sheet.options.forEach { option ->
                val text = option.blocked?.let { "${option.label} · $it" } ?: option.label
                ChoiceRow(
                    selected = option.selected,
                    description = text,
                    onClick = { onAction(WorldAction.ChooseChore(option.chore)) },
                ) {
                    PixelText(
                        text,
                        Modifier.testTag("$CHORE_OPTION_TAG-${option.chore.name}"),
                        color = if (option.blocked == null) colors.textPrimary else colors.textDisabled,
                    )
                }
            }
        }
        SegmentedChoice(
            options = listOf(true, false),
            selected = sheet.everyDay,
            onSelect = { onAction(WorldAction.ChooseChoreEveryDay(it)) },
            label = { if (it) EVERY_DAY else JUST_TODAY },
            modifier = Modifier.fillMaxWidth().testTag(CHORE_EVERY_DAY_TAG),
            contentDescription = "How often",
        )
    }
}

/** The separation card (CTL-906): core:ui's separationCard as a danger ConfirmDialog, **Not now** / **Separate**. */
@Composable
internal fun SeparateDialog(card: SeparateUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = card.title,
        message = card.message,
        confirmLabel = card.confirm,
        onConfirm = { onAction(WorldAction.ConfirmSeparate(separate = true)) },
        onDismiss = { onAction(WorldAction.ConfirmSeparate(separate = false)) },
        dismissLabel = card.dismiss,
        danger = true,
    )
}

/** The chore sheet's nodes (UI tests). */
const val CHORE_SHEET_TAG = "chore-sheet"
const val CHORE_OPTION_TAG = "chore-option"
const val CHORE_EVERY_DAY_TAG = "chore-every-day"
const val CHORE_ASKED_TAG = "chore-asked"
const val CHORE_RUNS_TAG = "chore-runs"
const val CHORE_NOTE_TAG = "chore-note"
const val CHORE_BLOCKED_TAG = "chore-blocked"
const val CHORE_ASK_TAG = "chore-ask"
