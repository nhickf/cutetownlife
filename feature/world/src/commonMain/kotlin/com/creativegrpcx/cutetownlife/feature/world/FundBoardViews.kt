package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.FundLine

/**
 * The Fund board (CTL-935, D-1402) in its sheet: tabs **This season** / **Last season**, then the lines or a line's
 * entries. On the [phone] a Back button leads to the Bank app; at the Hall the sheet just closes. Read only. [layout]
 * forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun FundBoardSheetView(
    board: FundBoardUi,
    phone: Boolean,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    AdaptiveSheet(
        title = FUND_BOARD_TITLE,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(if (phone) PHONE_SHEET_TAG else FUND_BOARD_TAG),
        layout = layout,
        tabs = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (phone) {
                    PixelButton("Back", { onAction(WorldAction.FundBoardBack) }, contentDescription = "Back")
                }
                PixelTabs(
                    FundBoardTab.entries.map { it.label },
                    board.tab.ordinal,
                    { onAction(WorldAction.SelectFundTab(FundBoardTab.entries[it])) },
                    disabled = if (board.lastSeasonOpen) emptySet() else setOf(FundBoardTab.LastSeason.ordinal),
                )
            }
        },
    ) {
        FundBoardView(board, onAction, noteIt = !phone)
    }
}

/** The board's content: the season, the opening, In and Out with their totals, the balance; or a line's entries. */
@Composable
internal fun ColumnScope.FundBoardView(board: FundBoardUi, onAction: (WorldAction) -> Unit, noteIt: Boolean = false) {
    val colors = CuteTown.colors
    PixelText(board.season, color = colors.textSecondary)
    val open = board.open
    if (open != null) {
        PixelButton("All lines", { onAction(WorldAction.SelectFundLine(null)) }, contentDescription = "All lines")
        Column(Modifier.fillMaxWidth().testTag(FUND_ENTRIES_TAG)) {
            PixelText(open.title)
            open.entries.forEach { PixelText(it) }
            open.note?.let { PixelParagraph(it, color = colors.textSecondary) }
        }
        // CTL-943: a reporter proves a project lead at the Hall's board (the phone's copy is read only).
        if (noteIt) {
            open.noteIt?.let {
                PixelButton(it, { onAction(WorldAction.NoteLedger) }, Modifier.fillMaxWidth().testTag(FUND_NOTE_IT_TAG))
            }
        }
        return
    }
    PixelText(board.opening)
    FundSection("In", board.inLines, board.totalIn, onAction)
    FundSection("Out", board.outLines, board.totalOut, onAction)
    PixelText(board.closing, Modifier.testTag(FUND_CLOSING_TAG), color = colors.statusPositive)
}

@Composable
private fun FundSection(title: String, rows: List<FundLineRow>, total: String, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        Row(Modifier.fillMaxWidth()) {
            PixelText(title, Modifier.weight(1f), color = colors.textSecondary)
            PixelText(total)
        }
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag(fundLineTag(row.line))
                    .semantics { contentDescription = "${row.label} ${row.pesos}" }
                    .clickable(role = Role.Button) { onAction(WorldAction.SelectFundLine(row.line)) }
                    .padding(start = scale.dp(Spacing.Space2)),
            ) {
                PixelText(row.label, Modifier.weight(1f))
                PixelText(row.pesos)
            }
        }
    }
}

/** The Bank app's Village Fund row (CTL-935): the balance and this season's in and out; a tap opens the board. */
@Composable
internal fun PhoneFundRowView(row: PhoneFundRow, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(PHONE_FUND_ROW_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .semantics { contentDescription = row.balance }
            .clickable(role = Role.Button) { onAction(WorldAction.OpenPhoneFundBoard) }
            .padding(scale.dp(Spacing.Space1)),
    ) {
        Row(Modifier.fillMaxWidth()) {
            PixelText(row.balance, Modifier.weight(1f))
            PixelText(FUND_BOARD_BUTTON, color = colors.textSecondary)
        }
        PixelText(row.season, color = colors.textSecondary)
    }
}

/** The chief desk's **Fund board** button, above Projects (CTL-935). */
@Composable
internal fun FundBoardButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(FUND_BOARD_BUTTON, { onAction(WorldAction.OpenFundBoard) }, modifier.testTag(FUND_BOARD_BUTTON_TAG))
}

/** How far above Projects the Fund board button sits, art px: a button's least height (24, D-102) and a gap. */
internal const val FUND_BOARD_ABOVE = 24 + Spacing.Space1

/** The Fund board's nodes (UI tests). */
const val FUND_BOARD_TAG = "fund-board"
const val FUND_BOARD_BUTTON_TAG = "fund-board-button"
const val FUND_ENTRIES_TAG = "fund-board-entries"
const val FUND_NOTE_IT_TAG = "fund-board-note-it"
const val FUND_CLOSING_TAG = "fund-board-closing"
const val PHONE_FUND_ROW_TAG = "phone:bank:fund"

/** A line's row on the board. */
fun fundLineTag(line: FundLine) = "fund-board-line-${line.name}"
