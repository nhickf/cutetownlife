package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.ItemSlot
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.sim.Quality
import kotlinx.coroutines.delay

/**
 * The talk box (D-701) for any present villager: a 32 x 32 portrait, the name in the Title font with the role under
 * it, the hearts ("2 of 10", a heart and a bar to the next heart), after a gift the hearts change ("+0.8" green,
 * "−1" red), after a request what it paid (CTL-866), the line, **Give 5 kg tomato** while a request's goods are in the
 * bag (D-903), a due heart event's line (CTL-896), and the buttons: **Gift** (not after today's gift),
 * **Spend time · 30 min** above the row (a heart event due; Disabled "Too late"), then **Shop** / **Menu** (at a
 * counter) and **Bye**. Full width (the caller's padding leaves 4 px a side) in portrait, 260 px wide in landscape and on
 * desktop; the caller places it at the bottom.
 */
@Composable
internal fun TalkBox(talk: TalkUi, atlas: Atlas, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val look = remember(atlas, talk.look) {
        atlas.prepare(CharacterLook.named(atlas, talk.look) ?: CharacterLook(listOf("look/${talk.look}")))
    }
    PixelPanel(
        modifier.widthIn(max = scale.dp(TALK_WIDTH)).fillMaxWidth().testTag(TALK_TAG),
        padding = Spacing.Space2,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = 0) {
                    if (talk.figure != null) {
                        // CTL-917: a child's figure (or the baby's crib), natural size in the portrait's box.
                        FigurePicture(atlas, talk.figure, TALK_PORTRAIT, Modifier.testTag(TALK_FIGURE_TAG))
                    } else {
                        CharacterPortrait(atlas, look, Modifier.size(scale.dp(TALK_PORTRAIT)))
                    }
                }
                Column(Modifier.weight(1f)) {
                    PixelText(talk.name, style = CuteTown.type.title)
                    PixelText(talk.role, color = colors.textSecondary)
                }
                Column(
                    Modifier.semantics(mergeDescendants = true) { contentDescription = "Hearts ${talk.hearts}" },
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if ("Icon/Heart" in atlas.sprites) {
                            Sprite(atlas, "Icon/Heart", Modifier.size(scale.dp(HEART_SIZE)))
                            Spacer(Modifier.size(scale.dp(Spacing.Space1)))
                        }
                        PixelText(talk.hearts, modifier = Modifier.testTag(TALK_HEARTS_TAG))
                    }
                    talk.bond?.let {
                        PixelText(it, Modifier.testTag(TALK_DATING_TAG), color = colors.statusPositive)
                    }
                    PixelProgressBar(talk.heartProgress, "Next heart", widthArtPx = HEART_BAR_WIDTH)
                }
            }
            talk.reaction?.heartsChange?.let { change ->
                PixelText(
                    "$change hearts",
                    modifier = Modifier.testTag(TALK_HEARTS_CHANGE_TAG),
                    color = if (talk.reaction.gain) colors.statusPositive else colors.statusDanger,
                )
            }
            talk.done?.let { done ->
                PixelText(
                    listOfNotNull("+${done.pay}", done.hearts).joinToString(" · "),
                    modifier = Modifier.testTag(TALK_REQUEST_DONE_TAG),
                    color = colors.statusPositive,
                )
            }
            talk.spent?.heartsChange?.let { change ->
                PixelText(
                    "$change hearts",
                    modifier = Modifier.testTag(TALK_HEARTS_CHANGE_TAG),
                    color = colors.statusPositive,
                )
            }
            PixelParagraph(talk.line, Modifier.testTag(TALK_LINE_TAG))
            // A heart event is due (CTL-896): the heart line.
            talk.heart?.let { heart ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if ("Icon/Heart" in atlas.sprites) Sprite(atlas, "Icon/Heart", Modifier.size(scale.dp(HEART_SIZE)))
                    PixelText(heart.line, Modifier.testTag(TALK_HEART_LINE_TAG), color = colors.statusPositive)
                }
            }
            // Its own row above Gift and Bye: "Spend time · 30 min" doesn't fit beside them on a phone.
            talk.heart?.let { heart ->
                PixelButton(
                    heart.blocked ?: heart.button,
                    { onAction(WorldAction.StartHeartScene) },
                    Modifier.fillMaxWidth().testTag(TALK_SPEND_TIME_TAG),
                    enabled = heart.blocked == null,
                )
            }
            // A request's goods in the bag: Give comes first (D-903).
            talk.give?.let { give ->
                PixelButton(
                    give,
                    { talk.giveRequest?.let { onAction(WorldAction.GiveRequest(it)) } },
                    Modifier.fillMaxWidth().testTag(TALK_GIVE_TAG),
                )
            }
            // CTL-908: Pilar keeps a neglected pet until a treat fetches it (its own row, like Spend time).
            talk.takeHome?.let { label ->
                talk.takeHomeBlocked?.let { PixelText(it, color = colors.statusWarning) }
                PixelButton(
                    label,
                    { onAction(WorldAction.TakePetHome) },
                    Modifier.fillMaxWidth().testTag(TALK_TAKE_HOME_TAG),
                    enabled = talk.takeHomeBlocked == null,
                )
            }
            // CTL-943: the witness's Note it, on its own row.
            talk.noteIt?.let {
                PixelButton(it, {
                    onAction(WorldAction.NoteWitness)
                }, Modifier.fillMaxWidth().testTag(TALK_NOTE_IT_TAG))
            }
            // CTL-943: Nora's pitch: the two answers take the place of the usual buttons.
            talk.pitch?.let { pitch ->
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    PixelButton(
                        pitch.take,
                        { onAction(WorldAction.TakeReporterJob) },
                        Modifier.weight(1f).testTag(TALK_TAKE_JOB_TAG),
                    )
                    PixelButton(
                        pitch.notNow,
                        { onAction(WorldAction.ClosePitch) },
                        Modifier.weight(1f).testTag(TALK_NOT_NOW_TAG),
                    )
                }
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                if (talk.gift) PixelButton("Gift", { onAction(WorldAction.OpenGift) }, Modifier.weight(1f))
                // CTL-943: Nora's Work (the pitch) or Story (the builder).
                talk.work?.let {
                    PixelButton(it, { onAction(WorldAction.OpenPitch) }, Modifier.weight(1f).testTag(TALK_WORK_TAG))
                }
                talk.story?.let {
                    PixelButton(it, { onAction(WorldAction.OpenStory) }, Modifier.weight(1f).testTag(TALK_STORY_TAG))
                }
                talk.shop?.let { PixelButton(it, { onAction(WorldAction.Shop) }, Modifier.weight(1f)) }
                // CTL-972: a young adult's Future (the choice card) until they choose.
                talk.future?.let {
                    PixelButton(it, { onAction(WorldAction.OpenFuture) }, Modifier.weight(1f).testTag(TALK_FUTURE_TAG))
                }
                // CTL-919: a child's or teen's Teach.
                talk.teach?.let {
                    PixelButton(it, { onAction(WorldAction.OpenTeach) }, Modifier.weight(1f).testTag(TALK_TEACH_TAG))
                }
                // The partner's Date takes the Shop slot (CTL-900): candidates have no counter.
                talk.date?.let {
                    PixelButton(it, { onAction(WorldAction.OpenDate) }, Modifier.weight(1f).testTag(TALK_DATE_TAG))
                }
                // CTL-904: the fiance(e) can set the wedding day; Date stays.
                talk.wedding?.let {
                    PixelButton(it, {
                        onAction(WorldAction.OpenWedding)
                    }, Modifier.weight(1f).testTag(TALK_WEDDING_TAG))
                }
                // CTL-906: the moved-in spouse's Chore takes the Date slot.
                talk.chore?.let {
                    PixelButton(it, { onAction(WorldAction.OpenChore) }, Modifier.weight(1f).testTag(TALK_CHORE_TAG))
                }
                PixelButton("Bye", { onAction(WorldAction.CloseSheet) }, Modifier.weight(1f))
            }
        }
    }
}

/**
 * The gift picker (D-703), titled "A gift for <name>": the tabs, the birthday banner, a grid of what the bag holds
 * (a quality star where not Normal, the count), the selected item's line and **Give** / **Back** pinned in the footer.
 * Tools show Disabled.
 */
@Composable
internal fun GiftSheetView(
    picker: GiftPicker,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    layout: SheetLayout? = null,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = picker.title,
        onDismiss = { onAction(WorldAction.CloseGift) },
        modifier = Modifier.testTag(GIFT_SHEET_TAG),
        layout = layout,
        sideWidth = GIFT_SIDE_WIDTH,
        tabs = {
            PixelTabs(
                GiftTab.entries.map { it.label },
                picker.tab.ordinal,
                { onAction(WorldAction.ChooseGiftTab(GiftTab.entries[it])) },
            )
        },
        footer = {
            picker.selected?.let { cell ->
                PixelText(
                    "${cell.name} ×${cell.count}" + if (cell.enabled) "" else " · can't be given",
                    modifier = Modifier.testTag(GIFT_SELECTED_TAG),
                )
                picker.seen?.let {
                    PixelText(
                        it,
                        modifier = Modifier.testTag(GIFT_SEEN_TAG),
                        color = colors.textSecondary,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(
                    "Give",
                    { onAction(WorldAction.GiveSelectedGift) },
                    Modifier.weight(1f),
                    enabled = picker.canGive,
                )
                PixelButton("Back", { onAction(WorldAction.CloseGift) }, Modifier.weight(1f))
            }
        },
    ) {
        picker.banner?.let {
            PixelPanel(Modifier.fillMaxWidth().testTag(GIFT_BANNER_TAG), style = PanelStyle.Inset) {
                PixelText(it, color = colors.statusPositive)
            }
        }
        picker.empty?.let { PixelText(it, color = colors.textSecondary) }
        picker.cells.chunked(GIFT_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                row.forEach { cell ->
                    val selected = cell == picker.selected
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ItemSlot(
                            label = "${cell.name}, ${cell.count}${if (cell.enabled) "" else ", can't be given"}",
                            icon = {
                                Box(Modifier.align(Alignment.Center)) {
                                    PixelText(cell.name.take(GIFT_ICON_LETTERS))
                                }
                            },
                            quantity = cell.count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                            quality = cell.quality.tier(),
                            selected = selected,
                            enabled = cell.enabled,
                            onClick = { onAction(WorldAction.SelectGift(cell.itemId, cell.quality)) },
                        )
                        PixelText(
                            cell.name,
                            color = colors.textSecondary,
                            maxLines = 2,
                        )
                    }
                }
                repeat(GIFT_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The picker's side panel in landscape and on desktop (art px): the title and four columns fit. */
private const val GIFT_SIDE_WIDTH = 220

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/** The talk box's nodes and the gift picker's (UI tests). */
const val TALK_TAG = "talk-box"
const val TALK_LINE_TAG = "talk-line"
const val TALK_HEARTS_TAG = "talk-hearts"
const val TALK_HEARTS_CHANGE_TAG = "talk-hearts-change"
const val TALK_GIVE_TAG = "talk-give"
const val TALK_REQUEST_DONE_TAG = "talk-request-done"
const val TALK_HEART_LINE_TAG = "talk-heart-line"
const val TALK_SPEND_TIME_TAG = "talk-spend-time"
const val TALK_DATING_TAG = "talk-dating"
const val TALK_DATE_TAG = "talk-date"
const val TALK_WEDDING_TAG = "talk-wedding"
const val TALK_CHORE_TAG = "talk-chore"
const val TALK_TEACH_TAG = "talk-teach"
const val TALK_FUTURE_TAG = "talk-future"
const val TALK_WORK_TAG = "talk-work"
const val TALK_STORY_TAG = "talk-story"
const val TALK_TAKE_JOB_TAG = "talk-take-job"
const val TALK_NOT_NOW_TAG = "talk-not-now"
const val TALK_NOTE_IT_TAG = "talk-note-it"
const val TALK_TAKE_HOME_TAG = "talk-take-home"
const val GIFT_SHEET_TAG = "gift-sheet"
const val GIFT_BANNER_TAG = "gift-banner"
const val GIFT_SELECTED_TAG = "gift-selected"
const val GIFT_SEEN_TAG = "gift-seen"

/** The talk box's width in landscape, art px (D-701), its portrait's side, and the hearts' icon and bar. */
internal const val TALK_WIDTH = 260
internal const val TALK_PORTRAIT = 32
private const val HEART_SIZE = 10
private const val HEART_BAR_WIDTH = 56

/** The picker's grid: cells a row, and the letters in a cell until items have icons. */
private const val GIFT_COLUMNS = 4
private const val GIFT_ICON_LETTERS = 3

/** How long a reaction's emote stays over their head (D-701); the clock is Compose state, not the UiState. */
internal const val EMOTE_MS = 1_500L

/** The emote [sprite] to pop over the person standing at feet [at], once per [serial]. */
internal data class EmotePop(val sprite: String, val serial: Int, val at: PixelPoint)

/**
 * The emote bubble over a person's head for [EMOTE_MS] (one pop per [EmotePop.serial]), above their sprite, at [unit]
 * screen px an art px with the map's [camera] origin. Draws nothing when the atlas lacks the sprite.
 */
@Composable
internal fun EmoteBubble(emote: EmotePop, atlas: Atlas, camera: PixelPoint, unit: Int) {
    var visible by remember(emote.serial) { mutableStateOf(true) }
    LaunchedEffect(emote.serial) {
        delay(EMOTE_MS)
        visible = false
    }
    if (!visible || emote.sprite !in atlas.sprites) return
    val density = LocalDensity.current
    val size = with(density) { (EMOTE_SIZE * unit).toDp() }
    Sprite(
        atlas,
        emote.sprite,
        Modifier
            .offset {
                IntOffset(
                    (emote.at.x - camera.x - EMOTE_SIZE / 2) * unit,
                    (emote.at.y - EMOTE_ABOVE_FEET - camera.y) * unit,
                )
            }
            .size(size)
            .testTag(EMOTE_TAG),
    )
}

/** The emote bubble's node (UI tests). */
const val EMOTE_TAG = "emote-bubble"

/** The bubble is 16 art px; it floats from this far above their feet (a character is 32 art px tall). */
private const val EMOTE_SIZE = 16
private const val EMOTE_ABOVE_FEET = 40
