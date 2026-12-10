package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFigure
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.FIGURE_CELL
import com.creativegrpcx.cutetownlife.core.render.LookRow
import com.creativegrpcx.cutetownlife.core.render.prepare

/*
 * The next generation's cards (CTL-974, D-1304): the retire card, the look sheet and the new generation card, drawn
 * as the other family cards are (a centred panel, scrolling when the screen is short).
 */

/**
 * The retire card (CTL-974): the child's picture and the question ("Retire and play as Luz?"), what passes on, what
 * changes, then **Not now** and **Retire**.
 */
@Composable
internal fun RetireCardPanel(
    card: RetireCardUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(RETIRE_CARD_WIDTH)).fillMaxWidth().testTag(RETIRE_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                card.picture?.let {
                    PixelPanel(style = PanelStyle.Inset, padding = Spacing.Space1) {
                        FigurePicture(atlas, it, RETIRE_PICTURE)
                    }
                }
                PixelText(card.title, Modifier.weight(1f).testTag(RETIRE_TITLE_TAG), style = CuteTown.type.title)
            }
            PixelText(card.passesTitle, color = colors.textSecondary)
            card.passes.forEach { PixelParagraph(it, Modifier.testTag(RETIRE_PASSES_TAG)) }
            PixelText(card.changesTitle, color = colors.textSecondary)
            card.changes.forEach { PixelParagraph(it, Modifier.testTag(RETIRE_CHANGES_TAG)) }
            Row(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelButton(
                    card.notNow,
                    { onAction(WorldAction.CloseRetire) },
                    Modifier.weight(1f).testTag(RETIRE_NOT_NOW_TAG),
                )
                PixelButton(
                    card.retire,
                    { onAction(WorldAction.ConfirmRetire) },
                    Modifier.weight(1f).testTag(RETIRE_CONFIRM_TAG),
                )
            }
        }
    }
}

/** A look's whole idle figure ([FIGURE_CELL] art px), prepared once per [look] (layer ids). */
@Composable
private fun LookFigure(atlas: Atlas, look: List<String>, modifier: Modifier = Modifier) {
    val prepared = remember(atlas, look) { atlas.prepare(CharacterLook(look)) }
    CharacterFigure(atlas, prepared, modifier.size(CuteTown.scale.dp(FIGURE_CELL)))
}

/**
 * The look sheet for the new generation (CTL-974): a live preview and the title, the line, then a [LookRow] an option
 * group (`<` style `>` and `<` colour `>`, as character creation) and **Done**.
 */
@Composable
internal fun LookSheetPanel(
    sheet: LookSheetUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    PixelPanel(
        modifier.widthIn(max = scale.dp(RETIRE_CARD_WIDTH)).fillMaxWidth().testTag(LOOK_SHEET_TAG),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = Spacing.Space1) {
                    LookFigure(atlas, sheet.look, Modifier.testTag(LOOK_PREVIEW_TAG))
                }
                PixelText(sheet.title, Modifier.weight(1f).testTag(LOOK_TITLE_TAG), style = CuteTown.type.title)
            }
            PixelParagraph(sheet.line, Modifier.testTag(LOOK_LINE_TAG))
            sheet.rows.forEach { LookRowPanel(it, onAction) }
            PixelButton(
                sheet.done,
                { onAction(WorldAction.FinishLook) },
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)).testTag(LOOK_SHEET_DONE_TAG),
            )
        }
    }
}

/** One option group: "Hair", then "< Wavy >" and "< Black >" (a group with one style or colour shows only the other). */
@Composable
private fun LookRowPanel(row: LookRow, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    Column(
        Modifier.testTag("$LOOK_ROW_TAG-${row.family}"),
        verticalArrangement = Arrangement.spacedBy(scale.dp(2)),
    ) {
        PixelText(row.label, color = CuteTown.colors.textSecondary)
        if (row.styles > 1) {
            LookStepper(
                "${row.label} style",
                row.style,
                "$LOOK_STYLE_TAG-${row.family}",
                Modifier.fillMaxWidth(),
            ) { onAction(WorldAction.StepLookStyle(row.family, it)) }
        }
        if (row.colours > 1) {
            LookStepper(
                "${row.label} colour",
                row.colour,
                "$LOOK_COLOUR_TAG-${row.family}",
                Modifier.fillMaxWidth(),
            ) { onAction(WorldAction.StepLookColour(row.family, it)) }
        }
    }
}

@Composable
private fun LookStepper(what: String, value: String, tag: String, modifier: Modifier, onStep: (Int) -> Unit) {
    val scale = CuteTown.scale
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelButton("<", { onStep(-1) }, Modifier.testTag("$tag-prev"), contentDescription = "Previous $what")
        PixelText(value, Modifier.weight(1f).testTag("$tag-value"), maxLines = 1)
        PixelButton(">", { onStep(1) }, Modifier.testTag("$tag-next"), contentDescription = "Next $what")
    }
}

/** The new generation card (CTL-974): the player's figure, "Generation 2 · Luz", "Your parents retired...", **OK**. */
@Composable
internal fun NewGenerationCardPanel(
    card: NewGenerationUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    PixelPanel(
        modifier.widthIn(max = scale.dp(RETIRE_CARD_WIDTH)).fillMaxWidth().testTag(NEW_GENERATION_TAG),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = Spacing.Space1) {
                    LookFigure(atlas, card.look)
                }
                PixelText(
                    card.headline,
                    Modifier.weight(1f).testTag(NEW_GENERATION_HEADLINE_TAG),
                    style = CuteTown.type.title,
                )
            }
            PixelParagraph(card.line, Modifier.testTag(NEW_GENERATION_LINE_TAG))
            PixelButton(
                card.ok,
                { onAction(WorldAction.DismissNewGeneration) },
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)).testTag(NEW_GENERATION_OK_TAG),
            )
        }
    }
}

private const val RETIRE_CARD_WIDTH = 220
private const val RETIRE_PICTURE = 32

/** The next generation's nodes (UI tests, screenshots). */
const val RETIRE_CARD_TAG = "retire-card"
const val RETIRE_TITLE_TAG = "retire-title"
const val RETIRE_PASSES_TAG = "retire-passes"
const val RETIRE_CHANGES_TAG = "retire-changes"
const val RETIRE_NOT_NOW_TAG = "retire-not-now"
const val RETIRE_CONFIRM_TAG = "retire-confirm"
const val LOOK_SHEET_TAG = "look-sheet"
const val LOOK_TITLE_TAG = "look-title"
const val LOOK_LINE_TAG = "look-line"
const val LOOK_PREVIEW_TAG = "look-preview"

/** CTL-974: `<prefix>-<option group>` for a row, `<style / colour prefix>-<group>-prev | -value | -next` in it. */
const val LOOK_ROW_TAG = "look-row"
const val LOOK_STYLE_TAG = "look-style"
const val LOOK_COLOUR_TAG = "look-colour"
const val LOOK_SHEET_DONE_TAG = "look-done"
const val NEW_GENERATION_TAG = "new-generation"
const val NEW_GENERATION_HEADLINE_TAG = "new-generation-headline"
const val NEW_GENERATION_LINE_TAG = "new-generation-line"
const val NEW_GENERATION_OK_TAG = "new-generation-ok"
