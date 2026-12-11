package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityStar
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.QuantityStepper
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.ui.itemName
import kotlinx.coroutines.delay

/** The chat nodes (UI tests, screenshots). */
const val CHAT_BUTTON_TAG = "chat-button"
const val CHAT_TRAY_TAG = "chat-tray"
const val CHAT_TILE_TAG = "chat-tile"
const val CHAT_CHIP_TAG = "chat-chip"
const val CHAT_BUBBLE_TAG = "chat-bubble"
const val CHAT_SMALL_LOG_TAG = "chat-small-log"
const val CHAT_SMALL_LINE_TAG = "chat-small-line"
const val CHAT_LOG_SHEET_TAG = "chat-log-sheet"
const val CHAT_LOG_LINE_TAG = "chat-log-line"
const val CHAT_FIND_TAG = "chat-find"
const val SELLING_SHEET_TAG = "selling-sheet"
const val SELLING_GOOD_TAG = "selling-good"
const val SELLING_POST_TAG = "selling-post"
const val SELLING_SAY_TAG = "selling-say"

/** A bubble is this wide (art px) around its speaker, this tall, and floats from this far above their feet. */
private const val BUBBLE_WIDTH = 120
private const val BUBBLE_HEIGHT = 24
private const val BUBBLE_ABOVE_YOU = 38
private const val BUBBLE_ABOVE_OTHER = 54
private const val BUBBLE_ICON = 16
private const val TILE_SIZE = 32
private const val TILE_ICON = 24
private const val TRAY_MAX_WIDTH = 280
private const val ICON_LETTERS = 3
private const val FADE_OUT_MS = 400
private const val LOG_FILL_ALPHA = 0.85f

/**
 * What has already gone from the screen, in Compose state (CTL-991: timing never goes through the UiState): the
 * [bubblesGone] line ids (4 s after they showed) and the [logGone] ones (10 s). A line that is already there when the
 * screen opens is [seed]ed as gone, so reopening a world doesn't replay the day's chat.
 */
class ChatFade {
    val bubblesGone = mutableStateSetOf<Long>()
    val logGone = mutableStateSetOf<Long>()

    fun seed(chat: ChatUi) {
        bubblesGone += chat.bubbles.map { it.lineId }
        logGone += chat.recent.map { it.id }
    }
}

private fun Quality.tier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/** An item's picture for a bubble, a line or a cell: the atlas sprite when there is one, else its first letters. */
@Composable
private fun ChatItemIcon(itemId: String, atlas: Atlas, size: Int = BUBBLE_ICON) {
    val scale = CuteTown.scale
    val sprite = bookSprite(itemId)
    if (sprite != null && sprite in atlas.sprites) {
        Sprite(atlas, sprite, Modifier.size(scale.dp(size)))
    } else {
        PixelText(itemName(itemId).take(ICON_LETTERS))
    }
}

/** What was said, inline: an emote's picture, a selling line's item, stars and price, or the words. */
@Composable
private fun ChatSayInline(say: ChatSayUi, atlas: Atlas, iconSize: Int = BUBBLE_ICON) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    when {
        say.emote != null ->
            if (say.emote in atlas.sprites) {
                Sprite(atlas, say.emote, Modifier.size(scale.dp(iconSize)))
            } else {
                PixelText(say.text)
            }

        say.item != null -> Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatItemIcon(say.item, atlas, iconSize)
            say.quality?.let { QualityStar(it.tier()) }
            say.price?.let { PixelText(it, color = colors.textPrimary) }
        }

        else -> PixelText(say.text, maxLines = 2)
    }
}

/** The chat button (D-1004): 24 x 24 under the phone button, `Emote/Wave`, **T** on desktop. */
@Composable
internal fun ChatButton(keyHint: Boolean, onClick: () -> Unit, atlas: Atlas, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    Box(modifier) {
        PressablePanel(onClick, "Chat", Modifier.size(scale.dp(24)).testTag(CHAT_BUTTON_TAG)) {
            if ("Emote/Wave" in atlas.sprites) {
                Sprite(atlas, "Emote/Wave", Modifier.align(Alignment.Center).size(scale.dp(BUBBLE_ICON)))
            } else {
                PixelText("…", Modifier.align(Alignment.Center))
            }
        }
        if (keyHint) Keycap("T", Modifier.align(Alignment.BottomStart).offset(x = -scale.dp(Spacing.Space2)))
    }
}

/**
 * The tray (D-1004): slides up over the bottom of the screen with the world lightly dimmed above it. **Say** and a
 * close button, the five emotes as tiles (keys 1–5 on desktop, hinted with [keyHints]), the phrases as wrapping chips.
 * One tap sends and closes (the VM does that); tapping the dimmed world closes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatTrayView(
    tray: ChatTrayUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
    keyHints: Boolean = false,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val entered = remember { MutableTransitionState(false).apply { targetState = true } }
    Box(
        modifier
            .fillMaxSize()
            .background(colors.overlayScrim.copy(alpha = colors.overlayScrim.alpha / 2))
            .pointerInput(Unit) { detectTapGestures { onAction(WorldAction.CloseChat) } }
            .testTag(CHAT_TRAY_TAG),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visibleState = entered,
            enter = slideInVertically(tween(TRAY_SLIDE_MS)) { it },
        ) {
            PixelPanel(
                Modifier
                    .safeDrawingPadding()
                    .widthIn(max = scale.dp(TRAY_MAX_WIDTH))
                    .fillMaxWidth()
                    // Taps on the tray itself don't reach the dimmed world's close.
                    .pointerInput(Unit) { detectTapGestures { } },
                padding = Spacing.Space2,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText("Say", Modifier.weight(1f), style = CuteTown.type.title)
                        PixelButton("Close", { onAction(WorldAction.CloseChat) })
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    ) {
                        tray.emotes.forEach { tile ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                ChatTile(tile, atlas, onAction, keyHints)
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    ) {
                        tray.phrases.forEach { chip ->
                            Box(
                                Modifier
                                    .background(colors.insetFill)
                                    .border(scale.dp(1), colors.insetBorder)
                                    .clickable(role = Role.Button) { onAction(WorldAction.Say(chip.say)) }
                                    .semantics { contentDescription = chip.label }
                                    .padding(horizontal = scale.dp(Spacing.Space2), vertical = scale.dp(Spacing.Space1))
                                    .testTag("$CHAT_CHIP_TAG:${chip.say.name}"),
                            ) {
                                PixelText(chip.label)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val TRAY_SLIDE_MS = 180

@Composable
private fun ChatTile(tile: ChatTileUi, atlas: Atlas, onAction: (WorldAction) -> Unit, keyHints: Boolean) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        Modifier
            .size(scale.dp(TILE_SIZE))
            .background(colors.insetFill)
            .border(scale.dp(1), colors.insetBorder)
            .clickable(role = Role.Button) { onAction(WorldAction.Say(tile.say)) }
            .semantics { contentDescription = tile.title }
            .testTag("$CHAT_TILE_TAG:${tile.say.name}"),
        contentAlignment = Alignment.Center,
    ) {
        if (tile.sprite in atlas.sprites) {
            Sprite(atlas, tile.sprite, Modifier.size(scale.dp(TILE_ICON)))
        } else {
            PixelText(tile.title.take(ICON_LETTERS))
        }
        if (keyHints) Keycap(tile.key, Modifier.align(Alignment.BottomEnd))
    }
}

/**
 * The speech bubbles over the speakers on screen (D-1004): one a speaker, the newest line replacing the one before,
 * gone [CHAT_BUBBLE_MS] after it showed (in [fade], Compose state). [you] is where your feet are and [others] where
 * the other players on this map stand (map px); [camera] is the map px at the screen's top left, [unit] screen px an
 * art px. A speaker with no place on screen draws nothing.
 */
@Composable
internal fun ChatBubbles(
    bubbles: List<ChatBubbleUi>,
    you: PixelPoint,
    others: Map<String, PixelPoint>,
    atlas: Atlas,
    camera: PixelPoint,
    unit: Int,
    fade: ChatFade,
    onTap: (playerId: String) -> Unit = {},
) {
    val density = LocalDensity.current
    val width = with(density) { (BUBBLE_WIDTH * unit).toDp() }
    val height = with(density) { (BUBBLE_HEIGHT * unit).toDp() }
    bubbles.forEach { bubble ->
        key(bubble.playerId) {
            val at = if (bubble.you) you else others[bubble.playerId]
            LaunchedEffect(bubble.lineId) {
                delay(CHAT_BUBBLE_MS)
                fade.bubblesGone += bubble.lineId
            }
            if (at != null && bubble.lineId !in fade.bubblesGone) {
                val above = if (bubble.you) BUBBLE_ABOVE_YOU else BUBBLE_ABOVE_OTHER
                Box(
                    Modifier
                        .offset {
                            IntOffset(
                                (at.x - camera.x - BUBBLE_WIDTH / 2) * unit,
                                (at.y - above - BUBBLE_HEIGHT - camera.y) * unit,
                            )
                        }
                        .size(width, height)
                        .testTag("$CHAT_BUBBLE_TAG:${bubble.playerId}"),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    // CTL-992: a tap on another player's bubble opens their card.
                    val tap = if (bubble.you) {
                        Modifier
                    } else {
                        Modifier.clickable(role = Role.Button, onClickLabel = "Open their card") {
                            onTap(bubble.playerId)
                        }
                    }
                    PixelPanel(tap, padding = Spacing.Space1) { ChatSayInline(bubble.say, atlas) }
                }
            }
        }
    }
}

/**
 * The small log under the clock (D-1004): the last three lines, each gone [CHAT_LOG_FADE_MS] after it came (in
 * [fade], Compose state), joins and leaves grey; a tap opens the chat log.
 */
@Composable
internal fun ChatSmallLog(
    lines: List<ChatLineUi>,
    atlas: Atlas,
    fade: ChatFade,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    Column(
        modifier
            .clickable(role = Role.Button, onClickLabel = "Open the chat log", onClick = onOpen)
            .testTag(CHAT_SMALL_LOG_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        lines.forEach { line ->
            key(line.id) {
                LaunchedEffect(line.id) {
                    delay(CHAT_LOG_FADE_MS)
                    fade.logGone += line.id
                }
                AnimatedVisibility(
                    visible = line.id !in fade.logGone,
                    exit = fadeOut(tween(FADE_OUT_MS)),
                ) {
                    ChatLineRow(line, atlas, Modifier.testTag(CHAT_SMALL_LINE_TAG), boxed = true)
                }
            }
        }
    }
}

/** A line: "Mara: " then what she said inline (emotes as their picture); grey for a join or leave. */
@Composable
private fun ChatLineRow(
    line: ChatLineUi,
    atlas: Atlas,
    modifier: Modifier = Modifier,
    boxed: Boolean = false,
    time: Boolean = false,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val row: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (time) PixelText(line.time, color = colors.textSecondary)
            val say = line.say
            if (say == null) {
                PixelText(line.text, color = colors.textSecondary)
            } else if (say.item != null) {
                // The words give way (one line, cut) so the star and the price always fit whole (CTL-991 screenshots).
                PixelText("${line.name}: ${say.label}", Modifier.weight(1f, fill = false), maxLines = 1)
                say.quality?.let { QualityStar(it.tier()) }
                say.price?.let { PixelText(it, maxLines = 1) }
            } else {
                PixelText("${line.name}:")
                ChatSayInline(say, atlas)
            }
        }
    }
    if (boxed) {
        Box(
            modifier
                .background(colors.panelFill.copy(alpha = LOG_FILL_ALPHA))
                .padding(horizontal = scale.dp(Spacing.Space1), vertical = scale.dp(1))
                .semantics { contentDescription = line.text },
        ) { row() }
    } else {
        Box(modifier.semantics { contentDescription = line.text }) { row() }
    }
}

/**
 * The chat log (D-1004): today's lines with their times, joins and leaves grey; a **Find** on another player's
 * Selling line opens the board's Orders at their order.
 */
@Composable
fun ChatLogSheetView(log: ChatLogUi, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Chat",
        onDismiss = { onAction(WorldAction.CloseChatLog) },
        modifier = Modifier.testTag(CHAT_LOG_SHEET_TAG),
    ) {
        log.empty?.let { PixelText(it, color = colors.textSecondary) }
        log.lines.forEach { line ->
            Row(
                Modifier.fillMaxWidth().testTag("$CHAT_LOG_LINE_TAG:${line.id}"),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatLineRow(line, atlas, Modifier.weight(1f), time = true)
                if (line.findable) {
                    PixelButton(
                        "Find",
                        { onAction(WorldAction.FindChatOrder(line.id)) },
                        Modifier.testTag("$CHAT_FIND_TAG:${line.id}"),
                    )
                }
            }
        }
    }
}

/**
 * Selling… (D-1004): a good from the bag with its quality stars, the amount, the price a unit with today's wholesale
 * range beside it, the bubble preview, **Also post it on the board** (a 1-day sell order, the fee shown) and
 * **Say it**.
 */
@Composable
fun SellingSheetView(sheet: SellingSheet, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = "Selling…",
        onDismiss = { onAction(WorldAction.CloseSelling) },
        modifier = Modifier.testTag(SELLING_SHEET_TAG),
        footer = {
            PixelButton(
                "Say it",
                { onAction(WorldAction.SaySelling) },
                Modifier.fillMaxWidth().testTag(SELLING_SAY_TAG),
                enabled = sheet.enabled,
            )
        },
    ) {
        sheet.empty?.let {
            PixelText(it, color = colors.textSecondary)
            return@AdaptiveSheet
        }
        PixelText("Pick a good from your bag.", color = colors.textSecondary)
        sheet.goods.chunked(SELLING_CELLS_A_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                row.forEach { SellingGoodCell(it, atlas, onAction) }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.insetFill)
                .border(scale.dp(1), colors.insetBorder)
                .padding(scale.dp(Spacing.Space1)),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText("Amount (${sheet.unit})", Modifier.weight(1f))
                QuantityStepper(
                    value = sheet.quantity.toInt(),
                    onValueChange = { onAction(WorldAction.SetSellAmount(it.toLong())) },
                    min = 1,
                    max = sheet.maxQuantity.coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
                    label = "Amount",
                    enabled = sheet.maxQuantity > 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText("Price ₱ a ${sheet.unit}", Modifier.weight(1f))
                QuantityStepper(
                    value = sheet.price.toInt(),
                    onValueChange = { onAction(WorldAction.SetSellPrice(it.toLong())) },
                    min = sheet.minPrice.toInt(),
                    max = sheet.maxPrice.toInt(),
                    label = "Price",
                )
            }
            PixelText(sheet.market, color = colors.textSecondary)
        }
        sheet.preview?.let { preview ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelText("They'll see", color = colors.textSecondary)
                PixelPanel(padding = Spacing.Space1) { ChatSayInline(preview, atlas) }
            }
        }
        SegmentedChoice(
            options = listOf(true, false),
            selected = sheet.alsoPost,
            onSelect = { onAction(WorldAction.SetSellAlsoPost(it)) },
            label = { if (it) "Also post it on the board" else "Just say it" },
            contentDescription = "Also post it on the board",
        )
        if (sheet.alsoPost) PixelText(sheet.postLine, Modifier.testTag(SELLING_POST_TAG), color = colors.textSecondary)
        sheet.why?.let { PixelText(it, color = colors.statusWarning) }
    }
}

private const val SELLING_CELLS_A_ROW = 4

@Composable
private fun SellingGoodCell(good: SellingGoodUi, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier
            .size(scale.dp(SELLING_CELL_W), scale.dp(SELLING_CELL_H))
            .background(if (good.selected) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (good.selected) colors.selectedBorder else colors.insetBorder)
            .clickable(role = Role.RadioButton) { onAction(WorldAction.ChooseSellGood(good.itemId, good.quality)) }
            .semantics(mergeDescendants = true) {
                contentDescription = "${good.name}, ${good.count}"
                selected = good.selected
            }
            .padding(scale.dp(1))
            .testTag("$SELLING_GOOD_TAG:${good.itemId}:${good.quality.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChatItemIcon(good.itemId, atlas)
            QualityStar(good.quality.tier())
        }
        PixelText(good.name, maxLines = 1)
        PixelText("${good.count}", color = colors.textSecondary)
    }
}

private const val SELLING_CELL_W = 44
private const val SELLING_CELL_H = 54
