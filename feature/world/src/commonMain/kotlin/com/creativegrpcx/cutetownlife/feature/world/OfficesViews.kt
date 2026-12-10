package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.Seat

/**
 * The Offices sheet (CTL-937, D-1401): the Chief and the council, the election rule, your record, then **Run for
 * office** / **Withdraw** / **Vote**; the filing sheet and the ballot take its place on their pages (a **Back** button
 * returns). [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun OfficesSheetView(offices: OfficesUi, layout: SheetLayout? = null, onAction: (WorldAction) -> Unit) {
    AdaptiveSheet(
        title = OFFICES_TITLE,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(OFFICES_TAG),
        layout = layout,
    ) {
        when (offices.page) {
            OfficesPage.Home -> OfficesHome(offices, onAction)
            OfficesPage.Filing -> offices.filing?.let { FilingPage(it, onAction) }
            OfficesPage.Ballot -> offices.ballot?.let { BallotPage(it, onAction) }
        }
    }
}

@Composable
private fun OfficesHome(offices: OfficesUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelText(offices.chief, Modifier.testTag(OFFICES_CHIEF_TAG))
    PixelText(offices.council, Modifier.testTag(OFFICES_COUNCIL_TAG))
    offices.holders.forEach { PixelText(it, Modifier.padding(start = scale.dp(Spacing.Space2))) }
    if (offices.treasurer.isNotEmpty()) PixelText(offices.treasurer, Modifier.testTag(OFFICES_TREASURER_TAG))
    PixelParagraph(offices.rule, color = colors.textSecondary)
    // CTL-948: a player Chief can be recalled; the count and the button (the vote itself is in Messages).
    offices.recall?.let { recall ->
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(OFFICES_RECALL_TAG)
                .background(colors.insetFill)
                .border(scale.dp(1), colors.insetBorder)
                .padding(scale.dp(Spacing.Space1)),
            verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
        ) {
            PixelText("Recall", color = colors.textSecondary)
            recall.lines.forEach { PixelParagraph(it) }
            recall.ask?.let { OfficeActionButton(it, WorldAction.AskRecall, OFFICES_ASK_RECALL_TAG, onAction) }
        }
    }
    if (offices.proposal.isNotEmpty()) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(OFFICES_PROPOSAL_TAG)
                .background(colors.insetFill)
                .border(scale.dp(1), colors.insetBorder)
                .padding(scale.dp(Spacing.Space1)),
            verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
        ) {
            offices.proposal.forEachIndexed { i, line ->
                PixelParagraph(line, color = if (i == 0) colors.textPrimary else colors.textSecondary)
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(OFFICES_RECORD_TAG)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText("Your record", color = colors.textSecondary)
        offices.record.forEach {
            PixelText(it.text, color = if (it.done) colors.statusPositive else colors.textPrimary)
        }
    }
    // CTL-968: the public posts, a box each.
    if (offices.posts.isNotEmpty()) PixelText(POSTS_HEADING, color = colors.textSecondary)
    offices.posts.forEach { row -> PostBox(row, onAction) }
    offices.standing?.let { PixelParagraph(it, Modifier.testTag(OFFICES_STANDING_TAG)) }
    offices.voted?.let { PixelText(it, Modifier.testTag(OFFICES_VOTED_TAG), color = colors.statusPositive) }
    offices.run?.let { OfficeActionButton(it, WorldAction.OpenFiling, OFFICES_RUN_TAG, onAction) }
    offices.withdraw?.let { OfficeActionButton(it, WorldAction.WithdrawCandidacy, OFFICES_WITHDRAW_TAG, onAction) }
    offices.vote?.let { OfficeActionButton(it, WorldAction.OpenBallot, OFFICES_VOTE_TAG, onAction) }
}

/** A public post (CTL-968): title, what it does, the reputation it needs, who holds it, **Apply** or **Leave**. */
@Composable
private fun PostBox(row: PostRowUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val tag = "$OFFICES_POST_TAG-${row.post.name}"
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(tag)
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText(row.title)
        PixelParagraph(row.line, color = colors.textSecondary)
        PixelText(row.need, color = colors.textSecondary)
        PixelText(row.holders, Modifier.testTag("$tag-holders"))
        row.apply?.let { OfficeActionButton(it, WorldAction.ApplyForPost(row.post), "$tag-apply", onAction) }
        row.leave?.let { OfficeActionButton(it, WorldAction.AskLeavePost(row.post), "$tag-leave", onAction) }
    }
}

/** The Leave question (CTL-968): a danger ConfirmDialog, **Not now** / **Leave**. */
@Composable
internal fun LeavePostDialog(card: LeavePostUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = card.title,
        message = card.message,
        confirmLabel = LEAVE_BUTTON,
        onConfirm = { onAction(WorldAction.ConfirmLeavePost(leave = true)) },
        onDismiss = { onAction(WorldAction.ConfirmLeavePost(leave = false)) },
        dismissLabel = "Not now",
        danger = true,
    )
}

/** A button with its Disabled reason above it. */
@Composable
private fun OfficeActionButton(
    button: OfficeButton,
    action: WorldAction,
    tag: String,
    onAction: (WorldAction) -> Unit,
) {
    button.why?.let { PixelText(it, Modifier.testTag("$tag-why"), color = CuteTown.colors.statusWarning) }
    PixelButton(button.label, { onAction(action) }, Modifier.fillMaxWidth().testTag(tag), enabled = button.enabled)
}

@Composable
private fun FilingPage(filing: FilingUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    PixelButton("Back", { onAction(WorldAction.OfficesBack) }, contentDescription = "Back")
    PixelText("Run for", color = CuteTown.colors.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        filing.seats.forEach { chip ->
            ChoiceChip(
                chip.label,
                null,
                chip.selected,
                true,
                { onAction(WorldAction.SelectOfficeSeat(chip.seat)) },
                "$OFFICES_SEAT_TAG-${chip.seat.name}",
            )
        }
    }
    PixelText("Promise", color = CuteTown.colors.textSecondary)
    filing.promises.forEach { row ->
        ChoiceChip(
            row.label,
            null,
            row.selected,
            true,
            { onAction(WorldAction.SelectPromise(row.project)) },
            "$OFFICES_PROMISE_TAG-${row.project?.name ?: "none"}",
            Modifier.fillMaxWidth(),
        )
    }
    OfficeActionButton(filing.file, WorldAction.SubmitFiling, OFFICES_FILE_TAG, onAction)
}

@Composable
private fun BallotPage(ballot: BallotUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    PixelButton("Back", { onAction(WorldAction.OfficesBack) }, contentDescription = "Back")
    PixelText(ballot.chiefTitle, color = colors.textSecondary)
    ballot.chief.forEach { BallotRow(Seat.CHIEF, it, onAction) }
    PixelText(ballot.councilTitle, color = colors.textSecondary)
    ballot.council.forEach { BallotRow(Seat.COUNCILOR, it, onAction) }
    PixelText(ballot.secret, color = colors.textSecondary)
    OfficeActionButton(ballot.cast, WorldAction.SubmitBallot, OFFICES_CAST_TAG, onAction)
}

@Composable
private fun BallotRow(seat: Seat, choice: BallotChoice, onAction: (WorldAction) -> Unit) {
    ChoiceChip(
        choice.name,
        choice.detail,
        choice.selected,
        choice.enabled,
        { onAction(WorldAction.PickCandidate(seat, choice.holder)) },
        "$OFFICES_PICK_TAG-${seat.name}-${choice.holder.id}",
        Modifier.fillMaxWidth(),
    )
}

/** A selectable chip: [label] and an optional [detail] line, picked ([selected]) or dimmed ([enabled] false). */
@Composable
private fun ChoiceChip(
    label: String,
    detail: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val on = selected && enabled
    Column(
        modifier
            .testTag(tag)
            .background(if (on) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (on) colors.selectedBorder else colors.insetBorder)
            .semantics { contentDescription = if (selected) "$label, chosen" else label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1)),
    ) {
        PixelText(label, color = if (enabled) colors.textPrimary else colors.textDisabled)
        detail?.let { PixelText(it, color = colors.textSecondary) }
    }
}

/** The chief desk's **Offices** button, above Fund board (CTL-937). */
@Composable
internal fun OfficesButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(OFFICES_BUTTON, { onAction(WorldAction.OpenOffices) }, modifier.testTag(OFFICES_BUTTON_TAG))
}

/** How far above Fund board the Offices button sits, art px: the same step as Fund board above Projects. */
internal const val OFFICES_ABOVE = FUND_BOARD_ABOVE

/**
 * The election's results card (CTL-937, D-1401): the headline, the notes, **Details** (every candidate's share per
 * race, open in Compose state) and **Take office** after a win, else **OK**.
 */
@Composable
internal fun ElectionResultsPanel(
    card: ElectionResultsCard,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
    detailsOpen: Boolean = false,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    var open by remember(card) { mutableStateOf(detailsOpen) }
    PixelPanel(
        modifier.widthIn(max = scale.dp(RESULTS_PANEL_WIDTH)).testTag(ELECTION_RESULTS_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText("Election results", color = colors.textSecondary)
            PixelParagraph(card.headline, Modifier.testTag(ELECTION_HEADLINE_TAG))
            val noteColor = if (card.won != null) colors.statusPositive else colors.textPrimary
            card.notes.forEach { PixelParagraph(it, color = noteColor) }
            if (open) {
                Column(
                    Modifier.testTag(ELECTION_DETAILS_TAG),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
                ) {
                    card.details.forEach { race ->
                        PixelText(race.title, color = colors.textSecondary)
                        race.rows.forEach { PixelText(it, Modifier.padding(start = scale.dp(Spacing.Space2))) }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelButton(
                    DETAILS_BUTTON,
                    { open = !open },
                    Modifier.weight(1f).testTag(ELECTION_DETAILS_BUTTON_TAG),
                )
                if (card.won != null) {
                    PixelButton(
                        TAKE_OFFICE_BUTTON,
                        { onAction(WorldAction.TakeOffice) },
                        Modifier.weight(1f).testTag(ELECTION_TAKE_OFFICE_TAG),
                    )
                } else {
                    PixelButton(
                        "OK",
                        { onAction(WorldAction.DismissElectionResults) },
                        Modifier.weight(1f).testTag(ELECTION_OK_TAG),
                    )
                }
            }
        }
    }
}

/** The offices' nodes (UI tests). */
const val OFFICES_TAG = "offices"
const val OFFICES_BUTTON_TAG = "offices-button"
const val OFFICES_CHIEF_TAG = "offices-chief"
const val OFFICES_COUNCIL_TAG = "offices-council"
const val OFFICES_RECORD_TAG = "offices-record"
const val OFFICES_POST_TAG = "offices-post"
const val OFFICES_PROPOSAL_TAG = "offices-proposal"
const val OFFICES_TREASURER_TAG = "offices-treasurer"
const val OFFICES_RECALL_TAG = "offices-recall"
const val OFFICES_ASK_RECALL_TAG = "offices-ask-recall"
const val OFFICES_STANDING_TAG = "offices-standing"
const val OFFICES_VOTED_TAG = "offices-voted"
const val OFFICES_RUN_TAG = "offices-run"
const val OFFICES_WITHDRAW_TAG = "offices-withdraw"
const val OFFICES_VOTE_TAG = "offices-vote"
const val OFFICES_SEAT_TAG = "offices-seat"
const val OFFICES_PROMISE_TAG = "offices-promise"
const val OFFICES_FILE_TAG = "offices-file"
const val OFFICES_PICK_TAG = "offices-pick"
const val OFFICES_CAST_TAG = "offices-cast"
const val ELECTION_RESULTS_TAG = "election-results"
const val ELECTION_HEADLINE_TAG = "election-headline"
const val ELECTION_DETAILS_TAG = "election-details"
const val ELECTION_DETAILS_BUTTON_TAG = "election-details-button"
const val ELECTION_TAKE_OFFICE_TAG = "election-take-office"
const val ELECTION_OK_TAG = "election-ok"

internal const val POSTS_HEADING = "Posts"

/** The results card's width, art px. */
private const val RESULTS_PANEL_WIDTH = 200
