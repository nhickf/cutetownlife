package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPose
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.characterSprites
import com.creativegrpcx.cutetownlife.core.render.prepare

/**
 * The traveling jeweler's sheet (CTL-929, D-904): tabs Rings and Gems, a row a good (picture, name, what it is for,
 * price; tap to select), the Rings note, the stepper and **Buy · ₱N** pinned in the footer (or why not).
 */
@Composable
internal fun JewelerSheetView(sheet: JewelerSheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = "Traveling jeweler",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(JEWELER_SHEET_TAG),
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                if (sheet.selected != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        QuantityStepper(
                            value = sheet.amount,
                            onValueChange = { onAction(WorldAction.SetJewelAmount(it)) },
                            min = 1,
                            max = sheet.max,
                            label = "Amount",
                            enabled = sheet.max > 1,
                        )
                        PixelText(
                            "${sheet.amount}",
                            Modifier.padding(start = scale.dp(Spacing.Space2)),
                            color = colors.textSecondary,
                        )
                    }
                }
                sheet.why?.let {
                    PixelText(it, color = colors.statusWarning, modifier = Modifier.testTag(JEWELER_WHY_TAG))
                }
                PixelButton(
                    sheet.button,
                    { onAction(WorldAction.BuyJewel) },
                    Modifier.fillMaxWidth().testTag(JEWELER_BUY_TAG),
                    enabled = sheet.canBuy,
                )
            }
        },
    ) {
        PixelTabs(
            JewelerTab.entries.map { it.label },
            sheet.tab.ordinal,
            { onAction(WorldAction.SelectJewelerTab(JewelerTab.entries[it])) },
            Modifier.testTag(JEWELER_TABS_TAG),
        )
        sheet.note?.let {
            PixelText(it, color = colors.textSecondary, modifier = Modifier.testTag(JEWELER_NOTE_TAG))
        }
        sheet.rows.forEach { row ->
            ChoiceRow(
                selected = row.itemId == sheet.selected,
                description = "${row.name}, ${row.purpose}, ${row.price}",
                onClick = { onAction(WorldAction.SelectJewel(row.itemId)) },
            ) {
                FurnitureIcon(atlas, row.sprite)
                Column(Modifier.weight(1f).testTag(JEWELER_ROW_TAG)) {
                    PixelText(row.name)
                    PixelText(row.purpose, color = colors.textSecondary)
                }
                PixelText(row.price)
            }
        }
    }
}

/**
 * The jeweler behind the stand (CTL-929) as an actor: a still idle frame facing down in the atlas's `jeweler` look,
 * prepared once; nothing when [at] is null (the stand isn't out) or the atlas has no such look.
 */
@Composable
internal fun jewelerActor(at: PixelPoint?, atlas: Atlas): List<MapSprite> {
    val look = remember(atlas) { CharacterLook.named(atlas, JEWELER_LOOK)?.let { atlas.prepare(it) } }
    if (at == null || look == null) return emptyList()
    return characterSprites(-JEWELER_SPRITE_ID, "Jeweler", look, CharacterPose.Idle, CharacterFacing.Down, at)
}

/** The jeweler's sprite id, clear of the vendors' (-1700 down) and the neighbours' (-1000 down). */
private const val JEWELER_SPRITE_ID = 1790

/** The jeweler sheet's nodes (UI tests, screenshots). */
const val JEWELER_SHEET_TAG = "jeweler-sheet"
const val JEWELER_TABS_TAG = "jeweler-tabs"
const val JEWELER_ROW_TAG = "jeweler-row"
const val JEWELER_BUY_TAG = "jeweler-buy"
const val JEWELER_WHY_TAG = "jeweler-why"
const val JEWELER_NOTE_TAG = "jeweler-note"
