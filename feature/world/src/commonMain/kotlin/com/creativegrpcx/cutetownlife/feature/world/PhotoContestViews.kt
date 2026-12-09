package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.ui.ENTER_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_CONTEST_TITLE

// The photo contest on screen (CTL-955, D-1204): the contest sheet's second tab and the results card.

/** The contest sheet's two tabs (the festival's own contest, the photo contest) while the photo contest runs. */
@Composable
internal fun ContestTabs(sheet: ContestSheet, onAction: (WorldAction) -> Unit) {
    PixelTabs(
        listOf(CONTEST_TAB, PHOTO_CONTEST_TITLE),
        if (sheet.photoTab) 1 else 0,
        { onAction(WorldAction.SelectContestTab(photo = it == 1)) },
        Modifier.testTag(PHOTO_CONTEST_TABS_TAG),
    )
}

/**
 * The **Photo contest** tab (D-1204): the rule, the prizes, today's festival photos to pick from (a thumbnail from
 * [PhotoContestTabUi.files], where it was taken and who is in it) and **Enter**; "Your photo is entered." afterwards.
 * The photo's score is never shown.
 */
@Composable
fun PhotoContestTabView(tab: PhotoContestTabUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        modifier.fillMaxWidth().testTag(PHOTO_CONTEST_TAB_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        PixelParagraph(tab.rule.joinToString(" "))
        PixelText(tab.prizes)
        tab.entered?.let { PixelText(it, Modifier.testTag(PHOTO_CONTEST_ENTERED_TAG), color = colors.statusPositive) }
        tab.rows.forEach { row ->
            Box(Modifier.testTag(photoContestRowTag(row.id))) {
                ChoiceRow(
                    selected = row.selected,
                    description = "Photo ${row.id}, ${row.details}",
                    onClick = { onAction(WorldAction.SelectContestPhoto(row.id)) },
                ) {
                    PhotoPicture(
                        tab.files,
                        row.id,
                        ContentScale.Crop,
                        Modifier.width(scale.dp(THUMB_WIDTH)).aspectRatio(THUMB_ASPECT),
                    )
                    PixelText(
                        row.details,
                        Modifier.weight(1f).padding(start = scale.dp(Spacing.Space1)),
                        color = colors.textSecondary,
                    )
                }
            }
        }
        tab.status?.let { PixelText(it, Modifier.testTag(PHOTO_CONTEST_STATUS_TAG), color = colors.statusWarning) }
        if (tab.entered == null) {
            PixelButton(
                ENTER_PHOTO,
                { onAction(WorldAction.EnterContestPhoto) },
                Modifier.fillMaxWidth().testTag(PHOTO_CONTEST_ENTER_TAG),
                enabled = tab.canEnter,
            )
        }
    }
}

/**
 * The photo contest's results card (D-1204): the title and festival, the top three on ribbons (Mika's too), who won,
 * your photo's place and prize, and your reputation. A tap or **OK** closes it.
 */
@Composable
fun PhotoContestResultsCardView(
    card: PhotoContestResultsCard,
    atlas: Atlas,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(CARD_WIDTH)).testTag(PHOTO_CONTEST_RESULTS_TAG).clickable(onClick = onDismiss),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelText(card.title, style = CuteTown.type.title)
            PixelText(card.festival, color = colors.textSecondary)
            card.top.forEach { row ->
                Row(
                    Modifier.fillMaxWidth().background(if (row.you) colors.selectedFill else Color.Transparent)
                        .padding(vertical = scale.dp(1)),
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ribbon = row.ribbon
                    if (ribbon != null && ribbon in atlas.sprites) {
                        Sprite(atlas, ribbon, Modifier.size(scale.dp(RIBBON)))
                    } else {
                        PixelText(ordinal(row.place), Modifier.widthIn(min = scale.dp(RIBBON)))
                    }
                    PixelText(row.name, Modifier.weight(1f))
                    PixelText("${row.score}")
                }
            }
            PixelText(card.headline, Modifier.testTag(PHOTO_CONTEST_WINNER_TAG))
            PixelText(card.you, Modifier.testTag(PHOTO_CONTEST_PLACE_TAG), style = CuteTown.type.title)
            card.reputation?.let { PixelText(it, color = colors.statusPositive) }
            PixelButton("OK", onDismiss, Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)))
        }
    }
}

/** A thumbnail's width, its 4 : 3 shape, the results card's width and the ribbon's size, art px. */
private const val THUMB_WIDTH = 48
private const val THUMB_ASPECT = 4f / 3f
private const val CARD_WIDTH = 200
private const val RIBBON = 16
