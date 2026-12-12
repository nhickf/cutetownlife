package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PesoGlyph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.ui.LOADED
import com.creativegrpcx.cutetownlife.core.ui.TRADES_TAG

/** Test tag of a request's card (its request id). */
internal fun requestCardTag(requestId: Int) = "request-card:$requestId"

/** The empty line of a requests list (UI tests). */
const val REQUESTS_EMPTY_TAG = "requests-empty"

private const val REQUEST_PORTRAIT = 24

/** The bubble that pops over a requester when a request is done (D-903: the heart). */
internal const val REQUEST_DONE_EMOTE = "Emote/Love"

/** Request marks' sprite ids, clear of the others (crops −200…, effects −300…, soil −400…, rocks −600…, puddles −900…). */
internal const val REQUEST_MARK_ID_BASE = -800

/** The mark is 16 art px; its bottom sits this far above the feet (a character is 32 art px tall). */
private const val MARK_SIZE = 16
private const val MARK_ABOVE_FEET = 34

/**
 * The request mark (`Mark/Request`, D-903) over a person standing at [feet] when [marked], as a map sprite with
 * [id]; null when not marked. It joins the actors, its foot just above their head.
 */
internal fun requestMarkSprite(marked: Boolean, feet: PixelPoint, id: Int): MapSprite? {
    if (!marked) return null
    val rect = PixelRect(feet.x - MARK_SIZE / 2, feet.y - MARK_ABOVE_FEET - MARK_SIZE, MARK_SIZE, MARK_SIZE)
    return MapSprite(id, REQUEST_MARK, REQUEST_MARK, rect)
}

/** [requestMarkSprite], only when the [atlas] has the mark (no placeholder box over anyone's head). */
internal fun requestMark(atlas: Atlas, marked: Boolean, feet: PixelPoint, id: Int): MapSprite? =
    requestMarkSprite(marked && REQUEST_MARK in atlas.sprites, feet, id)

/**
 * A list of request cards (CTL-866, D-903), or [empty] when there are none. [takeOnly] (the phone) leaves Drop out
 * of the player's own cards.
 */
@Composable
internal fun RequestList(
    cards: List<RequestCard>,
    empty: String?,
    atlas: Atlas?,
    onAction: (WorldAction) -> Unit,
    takeOnly: Boolean = false,
) {
    empty?.let {
        PixelText(it, Modifier.testTag(REQUESTS_EMPTY_TAG), color = CuteTown.colors.textSecondary)
    }
    cards.forEach { RequestCardView(it, atlas, onAction, takeOnly) }
}

/** The Storm tag on a fix a typhoon broke (CTL-892): `Mark/Storm` when the atlas has it, then "Storm" in warning. */
@Composable
private fun StormTag(atlas: Atlas?) {
    val scale = CuteTown.scale
    Row(
        Modifier.testTag(REQUEST_STORM_TAG),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // CTL-977c: the pack's storm token at its own size (16 x 16).
        atlas?.sprites?.get(STORM_MARK)?.let { mark ->
            Sprite(atlas, STORM_MARK, Modifier.size(scale.dp(mark.frameWidth), scale.dp(mark.h)))
        }
        PixelText("Storm", color = CuteTown.colors.statusWarning)
    }
}

/**
 * The Trades tag on a repair request (CTL-1020): `Icon/Repair` when the atlas has it, then "Trades" in secondary text.
 */
@Composable
private fun TradesTag(atlas: Atlas?) {
    val scale = CuteTown.scale
    Row(
        Modifier.testTag(REQUEST_TRADES_TAG),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        atlas?.sprites?.get(REPAIR_ICON)?.let { icon ->
            Sprite(atlas, REPAIR_ICON, Modifier.size(scale.dp(icon.frameWidth), scale.dp(icon.h)))
        }
        PixelText(TRADES_TAG, color = CuteTown.colors.textSecondary)
    }
}

/** Test tag of a repair card's Trades tag (CTL-1020). */
const val REQUEST_TRADES_TAG = "request-trades"

/** Test tag of a repair card's "Needs the Trades course" note (CTL-1020). */
const val REQUEST_NOTE_TAG = "request-note"

/** The repair icon (pack art), the Trades tag's picture. */
private const val REPAIR_ICON = "Icon/Repair"

/** Test tag of a lost thing's "Mika lost her camera by the river." line (CTL-960). */
const val REQUEST_WHERE_TAG = "request-where"

/** Test tag of a card's Storm tag. */
const val REQUEST_STORM_TAG = "request-storm"

/** The calendar's storm mark, reused on the card (our art). */
private const val STORM_MARK = "Mark/Storm"

/**
 * One request (D-903): the requester's portrait and name, what they want, the pay (`Glyph/Peso`, green), "You have N"
 * (green once enough), the days left, and **Take it** (Disabled with why past the cap) or, on your own, **Drop**.
 */
@Composable
internal fun RequestCardView(
    card: RequestCard,
    atlas: Atlas?,
    onAction: (WorldAction) -> Unit,
    takeOnly: Boolean = false,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .padding(scale.dp(Spacing.Space1))
            .testTag(requestCardTag(card.requestId)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (atlas != null) {
                val look = remember(atlas, card.look) {
                    atlas.prepare(CharacterLook.named(atlas, card.look) ?: CharacterLook(listOf("look/${card.look}")))
                }
                PixelPanel(style = PanelStyle.Inset, padding = 0) {
                    CharacterPortrait(atlas, look, Modifier.size(scale.dp(REQUEST_PORTRAIT)))
                }
            }
            Column(Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelText(card.name, color = colors.textSecondary)
                    // The Storm tag sits beside the name, where the card has room on every width.
                    if (card.storm) StormTag(atlas)
                    if (card.repair) TradesTag(atlas)
                }
                PixelText(card.title)
            }
            Row(
                Modifier.semantics(mergeDescendants = true) { contentDescription = "Pays ${card.pay}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PesoGlyph(color = colors.statusPositive)
                PixelText(card.pay.removePrefix("₱"), color = colors.statusPositive)
            }
        }
        if (card.haul) {
            // CTL-1016: "Market → Eatery", the cargo line (green when it fits), the days left.
            card.where?.let { PixelText(it, Modifier.testTag(REQUEST_WHERE_TAG)) }
            PixelText(card.have, color = if (card.ready) colors.statusPositive else colors.textSecondary)
            PixelText(card.left, color = colors.textSecondary)
        } else if (card.fix || card.find || card.repair) {
            // A fix's cost line is long: the days left go under it.
            card.where?.let { PixelText(it, Modifier.testTag(REQUEST_WHERE_TAG)) }
            PixelText(card.have, color = colors.textSecondary)
            // CTL-1020: a repair you can't do yet; taking it is still free.
            card.note?.let { PixelText(it, Modifier.testTag(REQUEST_NOTE_TAG), color = colors.statusWarning) }
            PixelText(card.left, color = colors.textSecondary)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelText(
                    card.have,
                    color = if (card.ready) colors.statusPositive else colors.textSecondary,
                )
                PixelText(card.left, color = colors.textSecondary)
            }
        }
        when {
            // CTL-1016: a loaded haul rides with you until it is delivered.
            card.loaded && !takeOnly -> PixelButton(LOADED, {}, Modifier.fillMaxWidth(), enabled = false)

            card.mine && !takeOnly ->
                PixelButton("Drop", { onAction(WorldAction.DropRequest(card.requestId)) }, Modifier.fillMaxWidth())

            card.mine -> Unit

            else -> PixelButton(
                if (card.canTake) "Take it" else card.takeBlocked.orEmpty(),
                { onAction(WorldAction.TakeRequest(card.requestId)) },
                Modifier.fillMaxWidth(),
                enabled = card.canTake,
            )
        }
    }
}
