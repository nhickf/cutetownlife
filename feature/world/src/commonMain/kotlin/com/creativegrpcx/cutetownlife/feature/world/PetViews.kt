package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.ItemSlot
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.sim.Quality

/**
 * The pet's care sheet (CTL-908, D-1304): the pet's picture, its name and kind, a row per pet food in the bag (treats,
 * fish, meat; one selected) and **Feed and pet · 5 min** pinned in the footer, Disabled with why ("Cared today", "No pet
 * food"). [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun PetCareSheetView(
    sheet: PetCareUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    layout: SheetLayout? = null,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.name,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PET_CARE_SHEET_TAG),
        layout = layout,
        footer = {
            sheet.blocked?.let {
                PixelText(it, Modifier.testTag(PET_CARE_BLOCKED_TAG), color = colors.statusWarning)
            }
            PixelButton(
                sheet.button,
                { onAction(WorldAction.CarePet) },
                Modifier.fillMaxWidth().testTag(PET_CARE_BUTTON_TAG),
                enabled = sheet.blocked == null,
            )
        },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sheet.sprite in atlas.sprites) Sprite(atlas, sheet.sprite, Modifier.size(scale.dp(PET_PICTURE)))
            PixelText(sheet.kindLine, Modifier.testTag(PET_CARE_KIND_TAG), color = colors.textSecondary)
        }
        if (sheet.rows.isEmpty()) {
            PixelText(
                "Nothing in your bag for ${sheet.name}. Pet treats are sold at the cooperative.",
                Modifier.testTag(PET_CARE_EMPTY_TAG),
                color = colors.textSecondary,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            sheet.rows.forEach { row ->
                ChoiceRow(
                    selected = row.selected,
                    description = "${row.name}, ${row.count}",
                    onClick = { onAction(WorldAction.SelectPetFood(row.itemId, row.quality)) },
                ) {
                    ItemSlot(
                        label = row.name,
                        icon = {
                            Box(Modifier.align(Alignment.Center)) {
                                if (row.sprite != null && row.sprite in atlas.sprites) {
                                    Sprite(atlas, row.sprite, Modifier.size(scale.dp(PET_FOOD_ICON)))
                                } else {
                                    PixelText(row.name.take(PET_FOOD_LETTERS))
                                }
                            }
                        },
                        quality = row.quality.tier(),
                    )
                    Spacer(Modifier.size(scale.dp(Spacing.Space1)))
                    PixelText(
                        row.name,
                        Modifier.weight(1f).testTag("$PET_CARE_ROW_TAG-${row.itemId}"),
                        color = colors.textPrimary,
                    )
                    PixelText("×${row.count}", color = colors.textSecondary)
                }
            }
        }
    }
}

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/**
 * The stray's card (CTL-908): "A stray dog is waiting by your door." over its picture, the name field (prefilled with
 * the default; the engine's refusal under it), **Name it** and **Not now**, and on the last morning "It won't wait
 * another day.".
 */
@Composable
internal fun StrayCardPanel(
    card: StrayUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(STRAY_WIDTH)).fillMaxWidth().testTag(STRAY_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = Spacing.Space1) {
                    if (card.sprite in atlas.sprites) {
                        Sprite(atlas, card.sprite, Modifier.size(scale.dp(STRAY_PICTURE)))
                    } else {
                        Spacer(Modifier.size(scale.dp(STRAY_PICTURE)))
                    }
                }
                PixelText(card.title, Modifier.weight(1f).testTag(STRAY_TITLE_TAG), style = CuteTown.type.title)
            }
            PixelText(STRAY_NAME_LABEL, color = colors.textSecondary)
            PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
                BasicTextField(
                    value = card.name,
                    onValueChange = { onAction(WorldAction.SetStrayName(it)) },
                    singleLine = true,
                    textStyle = CuteTown.type.text.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.textPrimary),
                    modifier = Modifier.fillMaxWidth().testTag(STRAY_NAME_TAG)
                        .semantics { contentDescription = STRAY_NAME_LABEL },
                )
            }
            card.error?.let { PixelText(it, Modifier.testTag(STRAY_ERROR_TAG), color = colors.statusDanger) }
            card.note?.let { PixelText(it, Modifier.testTag(STRAY_NOTE_TAG), color = colors.statusWarning) }
            Row(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelButton(
                    card.adopt,
                    { onAction(WorldAction.AdoptStray) },
                    Modifier.weight(1f).testTag(STRAY_ADOPT_TAG),
                )
                PixelButton(
                    card.later,
                    { onAction(WorldAction.PostponeStray) },
                    Modifier.weight(1f).testTag(STRAY_LATER_TAG),
                )
            }
        }
    }
}

private const val PET_PICTURE = 24
private const val PET_FOOD_ICON = 16
private const val PET_FOOD_LETTERS = 3
private const val STRAY_PICTURE = 24
private const val STRAY_WIDTH = 220

/** The care sheet's and the stray card's nodes (UI tests, screenshots). */
const val PET_CARE_SHEET_TAG = "pet-care-sheet"
const val PET_CARE_BUTTON_TAG = "pet-care-button"
const val PET_CARE_BLOCKED_TAG = "pet-care-blocked"
const val PET_CARE_KIND_TAG = "pet-care-kind"
const val PET_CARE_EMPTY_TAG = "pet-care-empty"
const val PET_CARE_ROW_TAG = "pet-care-row"
const val STRAY_CARD_TAG = "stray-card"
const val STRAY_TITLE_TAG = "stray-title"
const val STRAY_NAME_TAG = "stray-name"
const val STRAY_ERROR_TAG = "stray-error"
const val STRAY_NOTE_TAG = "stray-note"
const val STRAY_ADOPT_TAG = "stray-adopt"
const val STRAY_LATER_TAG = "stray-later"
