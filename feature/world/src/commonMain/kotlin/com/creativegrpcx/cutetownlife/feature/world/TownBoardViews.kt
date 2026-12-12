package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.GaugeLevel
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.ui.OPEN_JOBS_BOARD
import com.creativegrpcx.cutetownlife.core.ui.SEE_WHAT_OPENED
import com.creativegrpcx.cutetownlife.core.ui.TOWN_BOARD_BUTTON

/** The town board (CTL-996) in its sheet: heading, residents, the next level's rows, pace, and the two buttons. */
@Composable
internal fun TownBoardSheetView(board: TownBoardUi, layout: SheetLayout? = null, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = TOWN_BOARD_BUTTON,
        onDismiss = { onAction(WorldAction.CloseTownBoard) },
        modifier = Modifier.testTag(TOWN_BOARD_TAG),
        layout = layout,
    ) {
        // CTL-999: the fair's entry sheet takes the board's place while it is open (Back returns to the board).
        board.fairEntry?.let {
            FairEntryView(it, onAction)
            return@AdaptiveSheet
        }
        PixelText(board.heading, Modifier.testTag(TOWN_BOARD_HEADING_TAG), style = CuteTown.type.title)
        if (board.legacy != null) {
            Box(Modifier.testTag(TOWN_BOARD_TABS_TAG)) {
                PixelTabs(
                    TownBoardTab.entries.map { it.label },
                    board.tab.ordinal,
                    { onAction(WorldAction.SelectTownBoardTab(TownBoardTab.entries[it])) },
                )
            }
        }
        // CTL-999: the Fair tab holds the Regional fair row.
        if (board.fair != null && board.tab == TownBoardTab.Fair) {
            FairRowView(board.fair, onAction)
            return@AdaptiveSheet
        }
        if (board.legacy != null && board.tab == TownBoardTab.Legacy) {
            LegacyTabView(board.legacy, onAction)
            return@AdaptiveSheet
        }
        board.topLine?.let { PixelParagraph(it, Modifier.testTag(TOWN_BOARD_TOP_TAG), color = colors.statusPositive) }
        board.next?.let { PixelText(it, Modifier.testTag(TOWN_BOARD_NEXT_TAG), color = colors.textSecondary) }
        board.residents?.let {
            PixelText(it, Modifier.testTag(TOWN_BOARD_RESIDENTS_TAG))
            PixelProgressBar(board.residentsFraction, it, Modifier.fillMaxWidth(), level = GaugeLevel.High)
        }
        board.rows.forEach { row ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag(townBoardRowTag(row.name))
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .padding(scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                Row(Modifier.fillMaxWidth()) {
                    PixelText(row.name, Modifier.weight(1f))
                    PixelText(row.status, color = if (row.built) colors.statusPositive else colors.textSecondary)
                }
                row.fraction?.takeIf { !row.built }?.let {
                    PixelProgressBar(it, "${row.name}: ${row.status}", Modifier.fillMaxWidth(), level = GaugeLevel.High)
                }
            }
        }
        board.upkeep?.let { UpkeepSectionView(it) }
        PixelText(board.pace, Modifier.testTag(TOWN_BOARD_PACE_TAG), color = colors.textSecondary)
        board.opens?.let { PixelParagraph(it, Modifier.testTag(TOWN_BOARD_OPENS_TAG)) }
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelButton(
                board.giveButton,
                { onAction(WorldAction.TownBoardGive) },
                Modifier.weight(1f).testTag(TOWN_BOARD_GIVE_TAG),
            )
            PixelButton(
                board.projectsButton,
                { onAction(WorldAction.TownBoardProjects) },
                Modifier.weight(1f).testTag(TOWN_BOARD_PROJECTS_TAG),
            )
        }
    }
}

/** The Town tab's Upkeep section (CTL-1031): the week line and a row a building; a closed one in statusDanger. */
@Composable
private fun UpkeepSectionView(upkeep: UpkeepSectionUi) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(TOWN_BOARD_UPKEEP_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText(upkeep.title, color = colors.textPrimary)
        PixelText(upkeep.week, Modifier.testTag(TOWN_BOARD_UPKEEP_WEEK_TAG), color = colors.textSecondary)
        upkeep.none?.let { PixelText(it, color = colors.textSecondary) }
        upkeep.rows.forEach { row ->
            Row(Modifier.fillMaxWidth().testTag(upkeepRowTag(row.project))) {
                PixelText(row.name, Modifier.weight(1f))
                PixelText(row.status, color = if (row.closed) colors.statusDanger else colors.textSecondary)
            }
        }
    }
}

/** The Legacy tab (CTL-997): the intro, a row per legacy project (a built one opens its plaque), or the plaque. */
@Composable
private fun ColumnScope.LegacyTabView(legacy: LegacyTabUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    legacy.plaque?.let { plaque ->
        Column(
            Modifier.testTag(LEGACY_PLAQUE_TAG),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelText(plaque.title, Modifier.testTag(LEGACY_PLAQUE_TITLE_TAG), style = CuteTown.type.title)
            PixelParagraph(plaque.thanks)
            plaque.donors.forEach { donor ->
                Row(Modifier.fillMaxWidth().testTag(legacyDonorTag(donor.name))) {
                    PixelText(
                        donor.name,
                        Modifier.weight(1f),
                        color = if (donor.you) colors.statusPositive else colors.textPrimary,
                    )
                    PixelText(donor.pesos, color = colors.textSecondary)
                }
            }
            plaque.fundOnly?.let {
                PixelText(it, Modifier.testTag(LEGACY_PLAQUE_FUND_TAG), color = colors.textSecondary)
            }
            PixelButton(plaque.back, {
                onAction(WorldAction.CloseTownBoard)
            }, Modifier.fillMaxWidth().testTag(LEGACY_PLAQUE_BACK_TAG))
        }
        return
    }
    PixelParagraph(legacy.intro, Modifier.testTag(LEGACY_INTRO_TAG), color = colors.textSecondary)
    legacy.openLine?.let { PixelText(it, Modifier.testTag(LEGACY_OPEN_TAG), color = colors.statusWarning) }
    legacy.rows.forEach { row ->
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(legacyRowTag(row.name))
                .then(
                    if (row.built) {
                        Modifier.clickable {
                            onAction(WorldAction.OpenLegacyPlaque(row.project))
                        }
                    } else {
                        Modifier
                    },
                )
                .background(colors.insetFill)
                .border(scale.dp(1), colors.insetBorder)
                .padding(scale.dp(Spacing.Space1)),
            verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
        ) {
            Row(Modifier.fillMaxWidth()) {
                PixelText(row.name, Modifier.weight(1f))
                PixelText(row.cost, color = colors.textSecondary)
            }
            PixelText(row.status, color = if (row.built) colors.statusPositive else colors.textSecondary)
            row.fraction?.takeIf { !row.built }?.let {
                PixelProgressBar(it, "${row.name}: ${row.status}", Modifier.fillMaxWidth(), level = GaugeLevel.High)
            }
        }
    }
}

/** The chief desk's **Town board** button, above the Fund board. */
@Composable
internal fun TownBoardButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(TOWN_BOARD_BUTTON, { onAction(WorldAction.OpenTownBoard) }, modifier.testTag(TOWN_BOARD_BUTTON_TAG))
}

/**
 * The level-up card (CTL-996): the title and the "New:" lines, **See what opened** (a Town's two jobs, then **Open the
 * Jobs Board**) and **OK**; a tap anywhere on the card puts it away.
 */
@Composable
internal fun TownLevelUpPanel(card: TownLevelUpUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(LEVEL_UP_WIDTH)).testTag(TOWN_LEVEL_UP_TAG)
            .clickable { onAction(WorldAction.DismissTownLevelUp) },
        style = PanelStyle.Panel,
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title, style = CuteTown.type.title)
            if (card.showing) {
                card.jobs.forEach { job ->
                    Column(Modifier.testTag(townJobTag(job.name))) {
                        PixelText(job.name)
                        PixelText("${job.place} · ${job.starts}", color = colors.textSecondary)
                    }
                }
                PixelButton(
                    OPEN_JOBS_BOARD,
                    { onAction(WorldAction.OpenJobsFromLevelUp) },
                    Modifier.fillMaxWidth().testTag(TOWN_LEVEL_UP_JOBS_TAG),
                )
            } else {
                card.lines.forEach { PixelText(it, color = colors.statusPositive) }
                if (card.hasJobs) {
                    PixelButton(
                        SEE_WHAT_OPENED,
                        { onAction(WorldAction.SeeWhatOpened) },
                        Modifier.fillMaxWidth().testTag(TOWN_LEVEL_UP_SEE_TAG),
                    )
                }
            }
            PixelButton(
                "OK",
                { onAction(WorldAction.DismissTownLevelUp) },
                Modifier.fillMaxWidth().testTag(TOWN_LEVEL_UP_OK_TAG),
            )
        }
    }
}

private const val LEVEL_UP_WIDTH = 210

/** How the town board and the card are found (UI tests). */
const val TOWN_BOARD_TAG = "town-board"
const val TOWN_BOARD_BUTTON_TAG = "town-board-button"
const val TOWN_BOARD_HEADING_TAG = "town-board-heading"
const val TOWN_BOARD_NEXT_TAG = "town-board-next"
const val TOWN_BOARD_RESIDENTS_TAG = "town-board-residents"
const val TOWN_BOARD_PACE_TAG = "town-board-pace"
const val TOWN_BOARD_OPENS_TAG = "town-board-opens"
const val TOWN_BOARD_TOP_TAG = "town-board-top"
const val TOWN_BOARD_TABS_TAG = "town-board-tabs"
const val LEGACY_INTRO_TAG = "legacy-intro"
const val LEGACY_OPEN_TAG = "legacy-open"
const val LEGACY_PLAQUE_TAG = "legacy-plaque"
const val LEGACY_PLAQUE_TITLE_TAG = "legacy-plaque-title"
const val LEGACY_PLAQUE_FUND_TAG = "legacy-plaque-fund"
const val LEGACY_PLAQUE_BACK_TAG = "legacy-plaque-back"

fun legacyRowTag(name: String) = "legacy-row-$name"

fun legacyDonorTag(name: String) = "legacy-donor-$name"
const val TOWN_BOARD_GIVE_TAG = "town-board-give"
const val TOWN_BOARD_PROJECTS_TAG = "town-board-projects"
const val TOWN_LEVEL_UP_TAG = "town-level-up"
const val TOWN_LEVEL_UP_SEE_TAG = "town-level-up-see"
const val TOWN_LEVEL_UP_JOBS_TAG = "town-level-up-jobs"
const val TOWN_LEVEL_UP_OK_TAG = "town-level-up-ok"

fun townBoardRowTag(name: String) = "town-board-row-$name"

const val TOWN_BOARD_UPKEEP_TAG = "town-board-upkeep"
const val TOWN_BOARD_UPKEEP_WEEK_TAG = "town-board-upkeep-week"

fun upkeepRowTag(project: TownProject) = "town-board-upkeep-${project.name}"

fun townJobTag(name: String) = "town-level-up-job-$name"
