package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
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

/**
 * The young adult's choice (CTL-972, D-1304): the child's picture and the headline ("Luz is a young adult now."), the
 * question, then **Help at home** / **Own life** and **Later**. **Own life** asks first: the confirm line with **Not
 * yet** / **Move out**. Only its buttons answer it.
 */
@Composable
internal fun FutureChoicePanel(
    card: FutureChoiceUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    PixelPanel(
        modifier.widthIn(max = scale.dp(FUTURE_CARD_WIDTH)).fillMaxWidth().testTag(FUTURE_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                card.picture?.let {
                    PixelPanel(style = PanelStyle.Inset, padding = Spacing.Space1) {
                        FigurePicture(atlas, it, FUTURE_PICTURE)
                    }
                }
                PixelText(card.headline, Modifier.weight(1f).testTag(FUTURE_HEADLINE_TAG), style = CuteTown.type.title)
            }
            if (card.confirming) {
                PixelParagraph(card.confirm, Modifier.testTag(FUTURE_CONFIRM_TAG))
                Row(
                    Modifier.padding(top = scale.dp(Spacing.Space1)),
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                ) {
                    PixelButton(
                        card.confirmNo,
                        { onAction(WorldAction.FutureCancelOwnLife) },
                        Modifier.weight(1f).testTag(FUTURE_NOT_YET_TAG),
                    )
                    PixelButton(
                        card.confirmYes,
                        { onAction(WorldAction.FutureConfirmOwnLife) },
                        Modifier.weight(1f).testTag(FUTURE_MOVE_OUT_TAG),
                    )
                }
            } else {
                PixelParagraph(card.question, Modifier.testTag(FUTURE_QUESTION_TAG))
                Row(
                    Modifier.padding(top = scale.dp(Spacing.Space1)),
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                ) {
                    PixelButton(
                        card.help,
                        { onAction(WorldAction.FutureHelp) },
                        Modifier.weight(1f).testTag(FUTURE_HELP_TAG),
                    )
                    PixelButton(
                        card.ownLife,
                        { onAction(WorldAction.FutureOwnLife) },
                        Modifier.weight(1f).testTag(FUTURE_OWN_LIFE_TAG),
                    )
                }
                PixelButton(
                    card.later,
                    { onAction(WorldAction.FutureLater) },
                    Modifier.fillMaxWidth().testTag(FUTURE_LATER_TAG),
                )
            }
        }
    }
}

private const val FUTURE_CARD_WIDTH = 220
private const val FUTURE_PICTURE = 32

/** The choice card's nodes (UI tests, screenshots). */
const val FUTURE_CARD_TAG = "future-card"
const val FUTURE_HEADLINE_TAG = "future-headline"
const val FUTURE_QUESTION_TAG = "future-question"
const val FUTURE_HELP_TAG = "future-help"
const val FUTURE_OWN_LIFE_TAG = "future-own-life"
const val FUTURE_LATER_TAG = "future-later"
const val FUTURE_CONFIRM_TAG = "future-confirm"
const val FUTURE_NOT_YET_TAG = "future-not-yet"
const val FUTURE_MOVE_OUT_TAG = "future-move-out"
