package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.prepare

/** Test tag of a play day's row in the Village Guide. */
internal fun guideRowTag(day: Int) = "phone:guide:row:$day"

/** Test tag of an opened day. */
internal const val GUIDE_DAY_TAG = "phone:guide:day"

/**
 * The phone's Village Guide (CTL-857, D-106) in its sheet: a row per tutorial day (New, Read or locked), or a day's
 * tips with Grandma Pilar's portrait. Back goes to the list first, then home. [layout] forces one sheet layout, for
 * the headless screenshots.
 */
@Composable
internal fun PhoneGuideSheetView(
    guide: PhoneGuide,
    atlas: Atlas = Atlas.Placeholder,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    AdaptiveSheet(
        title = "Village Guide",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        tabs = {
            PixelButton(
                "Back",
                {
                    onAction(if (guide.open != null) WorldAction.OpenGuideDay(null) else WorldAction.PhoneBackToHome)
                },
                contentDescription = "Back",
            )
        },
    ) {
        PhoneGuideView(guide, atlas, onAction)
    }
}

/** The app's content, from a pure model: the opened day, or the list. */
@Composable
internal fun PhoneGuideView(guide: PhoneGuide, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val open = guide.open
    if (open != null) {
        GuideDayView(open, atlas)
    } else {
        PixelText(
            "Grandma Pilar's tips, a day at a time.",
            style = CuteTown.type.label,
            color = CuteTown.colors.textSecondary,
        )
        guide.rows.forEach { GuideRowView(it) { onAction(WorldAction.OpenGuideDay(it.day)) } }
    }
}

@Composable
private fun GuideRowView(row: GuideRow, onClick: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val locked = row.status == GuideStatus.Locked
    val clickable = if (locked) {
        Modifier
    } else {
        Modifier.clickable(onClickLabel = row.title, role = Role.Button, onClick = onClick)
    }
    PixelPanel(
        Modifier
            .fillMaxWidth()
            .testTag(guideRowTag(row.day))
            .then(clickable)
            .semantics { contentDescription = "${row.title}, ${row.status.label}" },
        style = PanelStyle.Inset,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelText(
                row.title,
                Modifier.weight(1f),
                color = if (locked) colors.textDisabled else colors.textPrimary,
            )
            PixelText(
                row.status.label,
                style = CuteTown.type.label,
                color = when (row.status) {
                    GuideStatus.New -> colors.statusWarning
                    GuideStatus.Read -> colors.textSecondary
                    GuideStatus.Locked -> colors.textDisabled
                },
            )
        }
    }
}

/** A day's tips again, as the tip panel shows them: Grandma Pilar's portrait and name, then each tip's lines. */
@Composable
private fun GuideDayView(day: GuideDay, atlas: Atlas) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val pilar = remember(atlas) { atlas.prepare(CharacterLook.named(atlas, PILAR_LOOK) ?: CharacterLook(emptyList())) }
    Column(
        Modifier.fillMaxWidth().testTag(GUIDE_DAY_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelPanel(style = PanelStyle.Inset) {
                CharacterPortrait(atlas, pilar, Modifier.size(scale.dp(TIP_PORTRAIT)))
            }
            Column {
                PixelText("Grandma Pilar")
                PixelText(day.title, style = CuteTown.type.label, color = colors.textSecondary)
            }
        }
        day.tips.forEachIndexed { index, lines ->
            PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
                Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    PixelText(
                        "${index + 1} of ${day.tips.size}",
                        style = CuteTown.type.label,
                        color = colors.textSecondary,
                    )
                    lines.forEach { PixelText(it) }
                }
            }
        }
    }
}
