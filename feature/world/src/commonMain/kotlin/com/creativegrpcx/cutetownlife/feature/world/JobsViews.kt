package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.ui.ALL_DELIVERIES
import com.creativegrpcx.cutetownlife.core.ui.FITS_MY_VEHICLE
import com.creativegrpcx.cutetownlife.core.ui.YOUR_POST

/**
 * The jobs board (D-204): the header (clock, stamina, Labor, the worker's pay line, which shift of the day) and a card
 * a job with its start times, pay, cost and button (Work, Wait N min then work, or the reason, Disabled). CTL-866
 * (D-903): tabs **Jobs** · **Requests** · **Mine (n)**; the villagers' requests and the player's own, a card each.
 * [atlas] draws the requesters' portraits (none without it).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JobsSheet(
    board: JobsBoard,
    atlas: Atlas? = null,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val requests = board.requests
    AdaptiveSheet(
        title = "Jobs board",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(JOBS_SHEET_TAG),
        layout = layout,
        tabs = requests?.let {
            {
                PixelTabs(
                    listOf("Jobs", "Requests", it.mineLabel),
                    board.tab.ordinal,
                    { index -> onAction(WorldAction.ChooseJobsTab(JobsTab.entries[index])) },
                )
            }
        },
    ) {
        when {
            requests != null && board.tab == JobsTab.Requests -> {
                // CTL-1016: the kind chips, and on Deliveries what fits the vehicle you ride.
                SegmentedChoice(
                    options = RequestFilter.entries,
                    selected = requests.filter,
                    onSelect = { onAction(WorldAction.ChooseRequestFilter(it)) },
                    label = { it.label },
                    contentDescription = "Show requests",
                    modifier = Modifier.testTag(REQUEST_FILTER_TAG),
                )
                if (requests.filter == RequestFilter.Deliveries) {
                    SegmentedChoice(
                        options = listOf(true, false),
                        selected = requests.fitsOnly,
                        onSelect = { onAction(WorldAction.ChooseDeliveriesFit(it)) },
                        label = { if (it) FITS_MY_VEHICLE else ALL_DELIVERIES },
                        contentDescription = "Show deliveries",
                        modifier = Modifier.testTag(DELIVERIES_FIT_TAG),
                    )
                }
                RequestList(requests.open, requests.openEmpty, atlas, onAction)
            }

            requests != null && board.tab == JobsTab.Mine ->
                RequestList(requests.mine, requests.mineEmpty, atlas, onAction)

            else -> {
                // CTL-874: the panel text is bigger, so the header wraps rather than squeezing Labor.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    PixelText(board.clock, color = colors.textSecondary)
                    PixelText(board.stamina, color = colors.textSecondary)
                    PixelText(board.labor, color = colors.textSecondary)
                }
                board.perk?.let { PixelText(it, color = colors.statusPositive) }
                PixelText(board.shifts)
                // CTL-968: the post's shift first, under "Your post", then the side jobs.
                board.post?.let { post ->
                    PixelText(YOUR_POST, Modifier.testTag(JOBS_POST_TAG), color = colors.textSecondary)
                    JobCard(post, onAction)
                    PixelText(SIDE_JOBS, color = colors.textSecondary)
                }
                board.rows.forEach { row -> JobCard(row, onAction) }
            }
        }
    }
}

/** One job on the board: name and place, start chips (past ones dimmed), pay, cost, and the button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JobCard(row: JobRow, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1))
            .testTag("$JOB_CARD_TAG-${row.job.name}"),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(row.name, Modifier.weight(1f))
            PixelText(row.pay, color = colors.statusPositive)
        }
        PixelText(row.place, color = colors.textSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            row.starts.forEach { chip ->
                Box(
                    Modifier
                        .background(colors.panelFill)
                        .border(scale.dp(1), colors.insetBorder)
                        .padding(horizontal = scale.dp(Spacing.Space1), vertical = scale.dp(1)),
                ) {
                    PixelText(
                        chip.time,
                        color = if (chip.past) colors.textDisabled else colors.textPrimary,
                    )
                }
            }
        }
        PixelText(row.cost, color = colors.textSecondary)
        PixelButton(
            row.button,
            { onAction(WorldAction.WorkJob(row.job)) },
            Modifier.fillMaxWidth(),
            enabled = row.enabled,
        )
    }
}

/** How long the working card runs before the shift is done, in milliseconds. */
internal const val WORKING_MS = 2_500

/**
 * The shift on screen (D-204): the working card first (a clock running from the start to the end, a bar, **Skip**),
 * then the shift-done card (**OK** sends [WorldAction.DismissShift]). The animation is Compose state only, played
 * once for each [ShiftCard.id].
 */
@Composable
internal fun ShiftOverlay(card: ShiftCard, onAction: (WorldAction) -> Unit) {
    var working by remember(card.id) { mutableStateOf(true) }
    val progress = remember(card.id) { Animatable(0f) }
    LaunchedEffect(card.id) {
        progress.animateTo(1f, tween(WORKING_MS, easing = LinearEasing))
        working = false
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        if (working) {
            ShiftWorkingCard(card, progress.value, onSkip = { working = false })
        } else {
            ShiftDoneCard(card, onOk = { onAction(WorldAction.DismissShift) })
        }
    }
}

/** The clock [progress] (0..1) of the way from the shift's start to its end. */
internal fun ShiftCard.clockAt(progress: Float): Clock {
    val span = end.minutes - start.minutes
    return Clock((start.minutes + (span * progress.coerceIn(0f, 1f)).toInt()).coerceAtMost(end.minutes))
}

/** The working card: the job, its hours, the running clock and a bar to [progress]; **Skip** jumps to the end. */
@Composable
internal fun ShiftWorkingCard(card: ShiftCard, progress: Float, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(modifier.testTag(SHIFT_WORKING_TAG), padding = Spacing.Space2) {
        Column(
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PixelText("Working: ${card.job}")
            PixelText("${card.start}–${card.end}", color = colors.textSecondary)
            PixelText(card.clockAt(progress).toString(), style = CuteTown.type.title)
            PixelProgressBar(progress, "Shift progress")
            PixelButton("Skip", onSkip)
        }
    }
}

/** The shift-done card: pay due tonight, stamina spent, XP, level-ups and the Labor bar; **OK**. */
@Composable
internal fun ShiftDoneCard(card: ShiftCard, onOk: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(modifier.testTag(SHIFT_DONE_TAG), padding = Spacing.Space2) {
        Column(
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PixelText("Shift done: ${card.job}")
            PixelText("${card.start}–${card.end}", color = colors.textSecondary)
            PixelText(card.pay, color = colors.statusPositive)
            PixelText(card.stamina, color = colors.statusWarning)
            PixelText(card.xp)
            card.levelUps.forEach { PixelText(it, color = colors.statusPositive) }
            card.bar?.let {
                PixelProgressBar(card.barFraction, it)
                PixelText(it, color = colors.textSecondary)
            }
            PixelButton("OK", onOk)
        }
    }
}

/** The jobs board's sheet, a job's card, and the shift's two cards (UI tests). */
const val JOBS_SHEET_TAG = "jobs-sheet"
const val JOB_CARD_TAG = "job-card"
const val JOBS_POST_TAG = "jobs-post"
const val SHIFT_WORKING_TAG = "shift-working"
const val SHIFT_DONE_TAG = "shift-done"

/** The heading over the side jobs while a post card is listed first (CTL-968). */
internal const val SIDE_JOBS = "Side jobs"

/** Test tags of the requests' kind chips and the Deliveries' fit chips (CTL-1016). */
const val REQUEST_FILTER_TAG = "request-filter"
const val DELIVERIES_FIT_TAG = "deliveries-fit"
