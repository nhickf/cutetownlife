package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout

/**
 * The Hall of Fame (CTL-949, D-1201) in its sheet: tabs **Everyone** / **Yours**, a row a plaque (title, what earns it,
 * who and when; dimmed until held, "Coming later" for the three nobody can earn yet); a tap opens the plaque's holders
 * in place of the list, **All plaques** goes back. Read only. [layout] forces one sheet layout, for the screenshots.
 */
@Composable
fun HallOfFameSheetView(ui: HallOfFameUi, onAction: (WorldAction) -> Unit, layout: SheetLayout? = null) {
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = HALL_OF_FAME_TITLE,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(HALL_SHEET_TAG),
        layout = layout,
        tabs = {
            PixelTabs(
                HallTab.entries.map { it.label },
                ui.tab.ordinal,
                { onAction(WorldAction.SelectHallTab(HallTab.entries[it])) },
                Modifier.testTag(HALL_TABS_TAG),
            )
        },
    ) {
        val open = ui.open
        if (open != null) {
            PixelButton("All plaques", { onAction(WorldAction.SelectPlaque(null)) }, contentDescription = "All plaques")
            Column(Modifier.fillMaxWidth().testTag(HALL_DETAIL_TAG)) {
                PixelText(open.title)
                PixelText(open.earnedBy, color = colors.textSecondary)
                open.lines.forEach { PixelText(it) }
            }
            return@AdaptiveSheet
        }
        ui.rows.forEach { row ->
            val dim = !row.held
            ChoiceRow(
                selected = false,
                description = "${row.title}, ${row.earnedBy}, ${row.status}",
                onClick = { onAction(WorldAction.SelectPlaque(row.plaque)) },
            ) {
                Column(Modifier.weight(1f).testTag(HALL_ROW_TAG)) {
                    PixelText(row.title, color = if (dim) colors.textDisabled else colors.textPrimary)
                    PixelText(row.earnedBy, color = if (dim) colors.textDisabled else colors.textSecondary)
                    PixelText(
                        row.status,
                        color = if (dim) colors.textDisabled else colors.statusPositive,
                    )
                }
            }
        }
    }
}

/** The Hall of Fame sheet's nodes (UI tests, screenshots). */
const val HALL_SHEET_TAG = "hall-of-fame-sheet"
const val HALL_TABS_TAG = "hall-of-fame-tabs"
const val HALL_ROW_TAG = "hall-of-fame-row"
const val HALL_DETAIL_TAG = "hall-of-fame-detail"
