package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_CAP_ROW
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_FUNDS_ROW
import com.creativegrpcx.cutetownlife.core.ui.QUARRY_QUOTA_ROW

/**
 * The Chief's desk (CTL-939, D-1402): the Fund's balance, the open proposal, a row each for the next project and the
 * five rates; a rate's page and the next project's page take its place (**Back** returns). [layout] forces one sheet
 * layout, for the headless screenshots.
 */
@Composable
internal fun ChiefDeskSheetView(desk: ChiefDeskUi, layout: SheetLayout? = null, onAction: (WorldAction) -> Unit) {
    AdaptiveSheet(
        title = when (desk.page) {
            DeskPage.Home -> desk.title
            DeskPage.Rate -> desk.rate?.title ?: desk.title
            DeskPage.Project -> "Next project"
            DeskPage.Fiesta -> FIESTA_BUDGET
            DeskPage.Treasurer -> TREASURER
            DeskPage.Skim -> PROJECT_FUNDS_ROW
            DeskPage.Franchise -> FRANCHISE_CAP_ROW
            DeskPage.Quota -> QUARRY_QUOTA_ROW
        },
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(CHIEF_DESK_TAG),
        layout = layout,
    ) {
        val colors = CuteTown.colors
        PixelText(desk.fund, Modifier.testTag(CHIEF_DESK_FUND_TAG))
        desk.open?.let { PixelParagraph(it, Modifier.testTag(CHIEF_DESK_OPEN_TAG), color = colors.statusWarning) }
        when (desk.page) {
            DeskPage.Home -> {
                // CTL-1031: what the Fund owes for upkeep this Sunday.
                desk.upkeep?.let {
                    PixelText(it, Modifier.testTag(CHIEF_DESK_UPKEEP_TAG), color = colors.textSecondary)
                }
                desk.rows.forEach { DeskRow(it, onAction) }
            }

            DeskPage.Rate -> desk.rate?.let { RatePage(it, onAction) }

            DeskPage.Project -> desk.project?.let { ProjectPage(it, onAction) }

            DeskPage.Fiesta -> desk.fiesta?.let { FiestaPage(it, onAction) }

            DeskPage.Treasurer -> desk.treasurer?.let { TreasurerPage(it, onAction) }

            DeskPage.Skim -> desk.skim?.let { SkimPage(it, onAction) }

            DeskPage.Franchise -> desk.franchise?.let { PainSwitchPage(it, CHIEF_DESK_FRANCHISE_TAG, onAction) }

            DeskPage.Quota -> desk.quota?.let { PainSwitchPage(it, CHIEF_DESK_QUOTA_TAG, onAction) }
        }
    }
}

@Composable
private fun DeskRow(row: DeskRowUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val action = when (row.page) {
        DeskPage.Rate -> row.rate?.let { WorldAction.OpenDeskRate(it) }
        DeskPage.Fiesta -> WorldAction.OpenDeskFiesta
        DeskPage.Treasurer -> WorldAction.OpenDeskTreasurer
        DeskPage.Skim -> WorldAction.OpenDeskSkim
        DeskPage.Franchise -> WorldAction.OpenDeskFranchise
        DeskPage.Quota -> WorldAction.OpenDeskQuota
        else -> null
    } ?: WorldAction.OpenDeskProject
    val key = row.rate?.name ?: row.page.name.lowercase()
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("$CHIEF_DESK_ROW_TAG-$key")
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .semantics { contentDescription = "${row.title}: ${row.value}" }
            .clickable(role = Role.Button) { onAction(action) }
            .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
    ) {
        PixelText(row.title)
        PixelText(row.value, color = colors.textSecondary)
    }
}

@Composable
private fun RatePage(rate: RateSheetUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelButton("Back", { onAction(WorldAction.ChiefDeskBack) }, contentDescription = "Back")
    PixelText(rate.percents, Modifier.testTag(CHIEF_DESK_PERCENTS_TAG), style = CuteTown.type.title)
    PixelText(rate.amounts)
    PixelParagraph(rate.estimate, Modifier.testTag(CHIEF_DESK_ESTIMATE_TAG), color = colors.textSecondary)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelButton(
            rate.down.label,
            { onAction(WorldAction.StepDeskRate(up = false)) },
            Modifier.weight(1f).testTag(CHIEF_DESK_DOWN_TAG),
            enabled = rate.down.enabled,
        )
        PixelButton(
            rate.up.label,
            { onAction(WorldAction.StepDeskRate(up = true)) },
            Modifier.weight(1f).testTag(CHIEF_DESK_UP_TAG),
            enabled = rate.up.enabled,
        )
    }
    rate.limit?.let { PixelText(it, Modifier.testTag(CHIEF_DESK_LIMIT_TAG), color = colors.statusWarning) }
    rate.notes.forEach { PixelParagraph(it, color = colors.textSecondary) }
    SendButton(rate.send, onAction)
}

@Composable
private fun ProjectPage(page: ProjectPickUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    PixelButton("Back", { onAction(WorldAction.ChiefDeskBack) }, contentDescription = "Back")
    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        DeskChip(CAN_PAY_NOW, null, page.canPayOnly, true, "$CHIEF_DESK_CHIP_TAG-pay") {
            onAction(WorldAction.FilterDeskProjects(canPayOnly = true))
        }
        DeskChip(ALL_PROJECTS, null, !page.canPayOnly, true, "$CHIEF_DESK_CHIP_TAG-all") {
            onAction(WorldAction.FilterDeskProjects(canPayOnly = false))
        }
    }
    page.empty?.let { PixelParagraph(it, color = CuteTown.colors.textSecondary) }
    page.rows.forEach { row ->
        val detail = listOfNotNull("${row.cost} · ${row.detail}", row.opens).joinToString("\n")
        DeskChip(
            row.name,
            detail,
            row.selected,
            true,
            "$CHIEF_DESK_PROJECT_TAG-${row.project.name}",
            Modifier.fillMaxWidth(),
        ) { onAction(WorldAction.SelectDeskProject(row.project)) }
    }
    SendButton(page.send, onAction)
}

/** The fiesta budget's page (CTL-948): the amounts, **−₱500** / **+₱500**, the next festival, its buyers, the notes. */
@Composable
private fun FiestaPage(page: FiestaSheetUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelButton("Back", { onAction(WorldAction.ChiefDeskBack) }, contentDescription = "Back")
    PixelText(page.amounts, Modifier.testTag(CHIEF_DESK_BUDGET_TAG), style = CuteTown.type.title)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelButton(
            page.down.label,
            { onAction(WorldAction.StepDeskBudget(up = false)) },
            Modifier.weight(1f).testTag(CHIEF_DESK_DOWN_TAG),
            enabled = page.down.enabled,
        )
        PixelButton(
            page.up.label,
            { onAction(WorldAction.StepDeskBudget(up = true)) },
            Modifier.weight(1f).testTag(CHIEF_DESK_UP_TAG),
            enabled = page.up.enabled,
        )
    }
    page.limit?.let { PixelText(it, Modifier.testTag(CHIEF_DESK_LIMIT_TAG), color = colors.statusWarning) }
    PixelText(page.festival, Modifier.testTag(CHIEF_DESK_FESTIVAL_TAG))
    PixelText(page.buyers, Modifier.testTag(CHIEF_DESK_BUYERS_TAG), color = colors.statusPositive)
    page.notes.forEach { PixelParagraph(it, color = colors.textSecondary) }
    SendButton(page.send, onAction)
}

/** A growing pains switch's page (CTL-1027): Off → On, what it does, the pain it fixes, whether it runs now. */
@Composable
private fun PainSwitchPage(page: PainSwitchSheetUi, tag: String, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    PixelButton("Back", { onAction(WorldAction.ChiefDeskBack) }, contentDescription = "Back")
    PixelText(page.change, Modifier.testTag(tag), style = CuteTown.type.title)
    PixelParagraph(page.does, Modifier.testTag("$tag-does"))
    PixelParagraph(page.fixes, Modifier.testTag("$tag-fixes"), color = colors.textSecondary)
    PixelText(page.now, Modifier.testTag("$tag-now"), color = colors.textSecondary)
    SendButton(page.send, onAction)
}

/** The Treasurer's page (CTL-948): who it is now, a row each for who may be named, the note. */
@Composable
private fun TreasurerPage(page: TreasurerSheetUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    PixelButton("Back", { onAction(WorldAction.ChiefDeskBack) }, contentDescription = "Back")
    PixelText(page.now, Modifier.testTag(CHIEF_DESK_TREASURER_TAG), style = CuteTown.type.title)
    page.empty?.let { PixelParagraph(it, color = colors.textSecondary) }
    page.rows.forEach { row ->
        DeskChip(
            row.name,
            row.detail.takeIf { it.isNotEmpty() },
            row.selected,
            true,
            "$CHIEF_DESK_PICK_TAG-${row.holder.id}",
            Modifier.fillMaxWidth(),
        ) { onAction(WorldAction.SelectDeskTreasurer(row.holder)) }
    }
    PixelParagraph(page.note, color = colors.textSecondary)
    SendButton(page.send, onAction)
}

/**
 * The skim card (CTL-961, D-1404): the lines, **Keep it clean** first (the default, it closes the card) and **Skim ₱N**
 * with its Disabled reason above it.
 */
@Composable
private fun SkimPage(page: SkimSheetUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    page.lines.forEachIndexed { i, line ->
        if (i == 0) {
            PixelText(line, Modifier.testTag(CHIEF_DESK_SKIM_TAG), style = CuteTown.type.title)
        } else {
            PixelParagraph(line, color = colors.textSecondary)
        }
    }
    PixelButton(
        page.keep.label,
        { onAction(WorldAction.ChiefDeskBack) },
        Modifier.fillMaxWidth().testTag(CHIEF_DESK_KEEP_TAG),
    )
    page.skim.why?.let {
        PixelText(it, Modifier.testTag("$CHIEF_DESK_SKIM_TAG-why"), color = colors.statusWarning)
    }
    PixelButton(
        page.skim.label,
        { onAction(WorldAction.SkimProject) },
        Modifier.fillMaxWidth().testTag("$CHIEF_DESK_SKIM_TAG-button"),
        enabled = page.skim.enabled,
    )
}

/** **Send to the council**, with its Disabled reason above it. */
@Composable
private fun SendButton(button: OfficeButton, onAction: (WorldAction) -> Unit) {
    button.why?.let {
        PixelText(it, Modifier.testTag("$CHIEF_DESK_SEND_TAG-why"), color = CuteTown.colors.statusWarning)
    }
    PixelButton(
        button.label,
        { onAction(WorldAction.SendToCouncil) },
        Modifier.fillMaxWidth().testTag(CHIEF_DESK_SEND_TAG),
        enabled = button.enabled,
    )
}

@Composable
private fun DeskChip(
    label: String,
    detail: String?,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        modifier
            .testTag(tag)
            .background(if (selected) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (selected) colors.selectedBorder else colors.insetBorder)
            .semantics { contentDescription = if (selected) "$label, chosen" else label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
    ) {
        PixelText(label, color = if (enabled) colors.textPrimary else colors.textDisabled)
        detail?.lines()?.forEach { PixelText(it, color = colors.textSecondary) }
    }
}

/** The chief desk's **Chief's desk** button for a player Chief, above Offices (CTL-939). */
@Composable
internal fun ChiefDeskButton(
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
    label: String = CHIEF_DESK_BUTTON,
) {
    PixelButton(label, { onAction(WorldAction.OpenChiefDesk) }, modifier.testTag(CHIEF_DESK_BUTTON_TAG))
}

/** The desk's nodes (UI tests). */
const val CHIEF_DESK_TAG = "chief-desk"
const val CHIEF_DESK_BUTTON_TAG = "chief-desk-button"
const val CHIEF_DESK_FUND_TAG = "chief-desk-fund"
const val CHIEF_DESK_UPKEEP_TAG = "chief-desk-upkeep"
const val CHIEF_DESK_OPEN_TAG = "chief-desk-open"
const val CHIEF_DESK_ROW_TAG = "chief-desk-row"
const val CHIEF_DESK_PERCENTS_TAG = "chief-desk-percents"
const val CHIEF_DESK_ESTIMATE_TAG = "chief-desk-estimate"
const val CHIEF_DESK_DOWN_TAG = "chief-desk-down"
const val CHIEF_DESK_UP_TAG = "chief-desk-up"
const val CHIEF_DESK_LIMIT_TAG = "chief-desk-limit"
const val CHIEF_DESK_CHIP_TAG = "chief-desk-chip"
const val CHIEF_DESK_PROJECT_TAG = "chief-desk-project"
const val CHIEF_DESK_SEND_TAG = "chief-desk-send"
const val CHIEF_DESK_BUDGET_TAG = "chief-desk-budget"
const val CHIEF_DESK_FESTIVAL_TAG = "chief-desk-festival"
const val CHIEF_DESK_BUYERS_TAG = "chief-desk-buyers"
const val CHIEF_DESK_TREASURER_TAG = "chief-desk-treasurer"
const val CHIEF_DESK_SKIM_TAG = "chief-desk-skim"
const val CHIEF_DESK_KEEP_TAG = "chief-desk-keep"
const val CHIEF_DESK_PICK_TAG = "chief-desk-pick"
const val CHIEF_DESK_FRANCHISE_TAG = "chief-desk-franchise"
const val CHIEF_DESK_QUOTA_TAG = "chief-desk-quota"
