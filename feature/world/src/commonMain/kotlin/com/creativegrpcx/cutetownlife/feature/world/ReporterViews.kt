package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The story builder (CTL-943, D-1403) over Nora's talk box: the credibility, a card for each open lead (its notebook
 * line, the days left and the evidence chips; a tap selects it), **Facts only** / **Bold headline** with the note
 * under them, the pay preview and where the story would run, and **Send to Nora** (Disabled with why) beside **Quit
 * job** in the pinned footer. [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun StoryBuilderSheetView(
    builder: StoryBuilderUi,
    onAction: (WorldAction) -> Unit,
    layout: SheetLayout? = null,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = builder.title,
        onDismiss = { onAction(WorldAction.CloseStory) },
        modifier = Modifier.testTag(STORY_BUILDER_TAG),
        layout = layout,
        footer = {
            builder.blocked?.let {
                PixelText(it, Modifier.testTag(STORY_BLOCKED_TAG), color = colors.statusWarning)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(
                    builder.send,
                    { onAction(WorldAction.SendStory) },
                    Modifier.weight(1f).testTag(STORY_SEND_TAG),
                    enabled = builder.blocked == null,
                )
                PixelButton(
                    builder.quit,
                    { onAction(WorldAction.QuitReporterJob) },
                    Modifier.weight(1f).testTag(STORY_QUIT_TAG),
                )
            }
        },
    ) {
        PixelText(builder.credibility, Modifier.testTag(STORY_CREDIBILITY_TAG), color = colors.textSecondary)
        builder.empty?.let { PixelText(it, Modifier.testTag(STORY_EMPTY_TAG), color = colors.textSecondary) }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            builder.leads.forEach { lead ->
                LeadCard(lead, Modifier.testTag("$STORY_LEAD_TAG-${lead.id}")) {
                    onAction(WorldAction.SelectLead(lead.id))
                }
            }
        }
        if (builder.leads.isNotEmpty()) {
            SegmentedChoice(
                options = listOf(false, true),
                selected = builder.bold,
                onSelect = { onAction(WorldAction.SetBold(it)) },
                label = { if (it) BOLD_CHIP else FACTS_ONLY_CHIP },
                modifier = Modifier.fillMaxWidth().testTag(STORY_BOLD_TAG),
                contentDescription = "Headline",
            )
            PixelParagraph(builder.boldNote, Modifier.testTag(STORY_BOLD_NOTE_TAG), color = colors.textSecondary)
            builder.pay?.let { PixelText(it, Modifier.testTag(STORY_PAY_TAG), color = colors.statusPositive) }
            builder.where?.let { PixelText(it, Modifier.testTag(STORY_WHERE_TAG), color = colors.textSecondary) }
        }
    }
}

/** A lead's card: its line, the days left and the evidence chips; [onClick] (null: not tappable) selects it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadCard(lead: LeadUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val fill = if (lead.selected) colors.selectedFill else colors.insetFill
    val edge = if (lead.selected) colors.selectedBorder else colors.insetBorder
    val tap = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Column(
        modifier
            .fillMaxWidth()
            .background(fill)
            .border(scale.dp(1), edge)
            .semantics { contentDescription = "${lead.line}, ${lead.daysLeft}" }
            .then(tap)
            .padding(scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        PixelText(lead.line)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText(lead.daysLeft, color = colors.textSecondary)
            lead.chips.forEach { chip ->
                PixelText(
                    chip.label,
                    Modifier.testTag("$LEAD_CHIP_TAG-${lead.id}-${chip.evidence.name}"),
                    color = if (chip.noted) colors.statusPositive else colors.textSecondary,
                )
            }
        }
        // CTL-961: a scandal's "2 of 3 for a fair story, 3 for a strong one.".
        lead.note?.let { PixelText(it, Modifier.testTag("$LEAD_NOTE_TAG-${lead.id}"), color = colors.textSecondary) }
    }
}

/**
 * The phone's Notebook (CTL-943): tabs **Open** / **Published**, the credibility, then each open lead's card or the
 * published stories. Back goes to the phone's home. [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun PhoneNotebookSheetView(
    notebook: PhoneNotebook,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    AdaptiveSheet(
        title = "Notebook",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        tabs = {
            Row {
                PixelButton("Back", { onAction(WorldAction.PhoneBackToHome) }, contentDescription = "Back")
                PixelTabs(
                    NotebookTab.entries.map { it.label },
                    notebook.tab.ordinal,
                    { onAction(WorldAction.SelectNotebookTab(NotebookTab.entries[it])) },
                )
            }
        },
    ) {
        NotebookView(notebook)
    }
}

@Composable
private fun ColumnScope.NotebookView(notebook: PhoneNotebook) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelText(notebook.credibility, Modifier.testTag(NOTEBOOK_CREDIBILITY_TAG), color = colors.textSecondary)
    notebook.empty?.let { PixelParagraph(it, Modifier.testTag(NOTEBOOK_EMPTY_TAG), color = colors.textSecondary) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
        if (notebook.tab == NotebookTab.Open) {
            notebook.leads.forEach { lead -> LeadCard(lead, Modifier.testTag("$NOTEBOOK_LEAD_TAG-${lead.id}")) }
        } else {
            notebook.published.forEachIndexed { index, story ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag("$NOTEBOOK_PUBLISHED_TAG-$index")
                        .background(colors.insetFill)
                        .border(scale.dp(1), colors.insetBorder)
                        .padding(scale.dp(Spacing.Space1)),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
                ) {
                    PixelText(story.headline)
                    PixelText(story.detail, color = colors.textSecondary)
                }
            }
        }
    }
}

/** The story builder's nodes (UI tests, screenshots). */
const val STORY_BUILDER_TAG = "story-builder"
const val STORY_CREDIBILITY_TAG = "story-credibility"
const val STORY_EMPTY_TAG = "story-empty"
const val STORY_LEAD_TAG = "story-lead"
const val LEAD_CHIP_TAG = "lead-chip"
const val LEAD_NOTE_TAG = "lead-note"
const val STORY_BOLD_TAG = "story-bold"
const val STORY_BOLD_NOTE_TAG = "story-bold-note"
const val STORY_PAY_TAG = "story-pay"
const val STORY_WHERE_TAG = "story-where"
const val STORY_BLOCKED_TAG = "story-blocked"
const val STORY_SEND_TAG = "story-send"
const val STORY_QUIT_TAG = "story-quit"

/** The Notebook's nodes (UI tests, screenshots). */
const val NOTEBOOK_CREDIBILITY_TAG = "phone:notebook:credibility"
const val NOTEBOOK_EMPTY_TAG = "phone:notebook:empty"
const val NOTEBOOK_LEAD_TAG = "phone:notebook:lead"
const val NOTEBOOK_PUBLISHED_TAG = "phone:notebook:published"
