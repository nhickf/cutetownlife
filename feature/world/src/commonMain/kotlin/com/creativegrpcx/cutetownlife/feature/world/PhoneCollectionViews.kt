package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.GaugeLevel
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.QualityStar
import com.creativegrpcx.cutetownlife.core.designsystem.QualityTier
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.Quality

/** Test tags of the Collection app (UI tests, screenshots). */
internal const val BOOK_SET_LINE_TAG = "phone:book:set"
internal const val BOOK_BONUS_TAG = "phone:book:bonus"
internal const val BOOK_ENTRY_TAG = "phone:book:entry"
internal const val BOOK_HINT_TAG = "phone:book:hint"
internal const val FIRST_FIND_TAG = "first-find"
internal const val SET_COMPLETE_TAG = "set-complete"

internal fun bookCellTag(itemId: String) = "phone:book:cell:$itemId"

/** Entries to a row of the grid (D-1201). */
internal const val BOOK_COLUMNS = 5

/**
 * The phone's Collection app (CTL-946, D-1201) in its sheet: tabs Crops · Fish · Mined · Dishes, the set's line, bar and
 * bonus, the grid; or an entry (no tabs then). Back goes to the grid first, then home. [layout] forces one sheet layout,
 * for the headless screenshots.
 */
@Composable
internal fun PhoneCollectionSheetView(
    book: PhoneBook,
    atlas: Atlas = Atlas.Placeholder,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = "Collection",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        tabs = {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(
                    "Back",
                    {
                        onAction(
                            if (book.entry != null) WorldAction.OpenBookEntry(null) else WorldAction.PhoneBackToHome,
                        )
                    },
                    contentDescription = "Back",
                )
                if (book.entry == null) {
                    PixelTabs(
                        CollectionSet.entries.map { it.tabLabel() },
                        book.set.ordinal,
                        { onAction(WorldAction.SelectBookTab(CollectionSet.entries[it])) },
                    )
                }
            }
        },
    ) {
        PhoneCollectionView(book, atlas, onAction)
    }
}

/** The app's content, from a pure model: the opened entry, or the page. */
@Composable
internal fun PhoneCollectionView(book: PhoneBook, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val entry = book.entry
    if (entry != null) {
        BookEntryView(entry, atlas)
        return
    }
    PixelText(book.setLine, Modifier.testTag(BOOK_SET_LINE_TAG))
    PixelProgressBar(book.fraction, book.setLine, widthArtPx = BOOK_BAR_WIDTH, level = GaugeLevel.High)
    PixelText(
        book.bonus,
        Modifier.testTag(BOOK_BONUS_TAG),
        color = if (book.complete) colors.statusPositive else colors.textSecondary,
    )
    book.cells.chunked(BOOK_COLUMNS).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            row.forEach { cell ->
                BookCell(cell, atlas, Modifier.weight(1f)) { onAction(WorldAction.OpenBookEntry(cell.itemId)) }
            }
            repeat(BOOK_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun BookCell(cell: BookCellUi, atlas: Atlas, modifier: Modifier, onClick: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val description = if (cell.found) cell.name else "Not found yet"
    Box(
        modifier
            .height(scale.dp(CELL_HEIGHT))
            .testTag(bookCellTag(cell.itemId))
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        PixelPanel(Modifier.fillMaxSize(), style = PanelStyle.Inset, padding = 1) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val sprite = cell.sprite?.takeIf { it in atlas.sprites }
                when {
                    !cell.found -> PixelText("?", color = colors.textDisabled)

                    sprite != null -> BookPicture(atlas, sprite, zoom = 1)

                    // D-1201's placeholder: no icon yet, so the short name stands in (one line, it fits the cell).
                    else -> PixelText(
                        cell.name.substringBefore(' ').take(SHORT_NAME_LETTERS),
                        style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
                        maxLines = 1,
                    )
                }
            }
        }
        val tier = cell.best?.bookTier()
        if (cell.found && tier != null && tier != QualityTier.Normal) {
            QualityStar(tier, Modifier.align(Alignment.BottomEnd).padding(scale.dp(1)))
        }
    }
}

/** An entry: the picture at 2x, the name and kind, when and how much, the three quality pages; or only the hint. */
@Composable
private fun BookEntryView(entry: BookEntryUi, atlas: Atlas) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(BOOK_ENTRY_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        if (!entry.found) {
            // Never the name or the picture: where it lives and what it needs (D-1201, PO decision).
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset) {
                    Box(Modifier.size(scale.dp(ENTRY_PICTURE)), contentAlignment = Alignment.Center) {
                        PixelText("?", style = CuteTown.type.title, color = colors.textDisabled)
                    }
                }
                PixelText("Not found yet", color = colors.textSecondary)
            }
            PixelText(entry.hint.orEmpty(), Modifier.testTag(BOOK_HINT_TAG))
            return@Column
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelPanel(style = PanelStyle.Inset) {
                Box(Modifier.size(scale.dp(ENTRY_PICTURE)), contentAlignment = Alignment.Center) {
                    val sprite = entry.sprite?.takeIf { it in atlas.sprites }
                    if (sprite != null) {
                        BookPicture(atlas, sprite, zoom = 2)
                    } else {
                        PixelText(
                            entry.name.orEmpty(),
                            style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
                            maxLines = 2,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                PixelText(entry.name.orEmpty(), style = CuteTown.type.title)
                PixelText(entry.kind.orEmpty(), color = colors.textSecondary)
            }
        }
        PixelText(entry.firstFound.orEmpty())
        PixelText(entry.count.orEmpty())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            entry.pages.forEach { page ->
                PixelPanel(Modifier.weight(1f).testTag("$BOOK_ENTRY_TAG:${page.label}"), style = PanelStyle.Inset) {
                    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(1))) {
                        PixelText(page.label)
                        PixelText(
                            page.line,
                            color = if (page.found) colors.statusPositive else colors.textDisabled,
                        )
                    }
                }
            }
        }
    }
}

/** A sprite at [zoom] times its natural size, whole art px. */
@Composable
private fun BookPicture(atlas: Atlas, name: String, zoom: Int) {
    val scale = CuteTown.scale
    val source = atlas.sprites[name] ?: return
    Sprite(atlas, name, Modifier.size(scale.dp(source.frameWidth * zoom), scale.dp(source.h * zoom)))
}

private fun Quality.bookTier(): QualityTier = when (this) {
    Quality.NORMAL -> QualityTier.Normal
    Quality.SILVER -> QualityTier.Silver
    Quality.GOLD -> QualityTier.Gold
}

/**
 * The first-find card (D-1201): a small, non-modal panel under the toast for 3 seconds, the picture, "New find: Milkfish",
 * where it lives, its quality and the set count. A tap opens its entry.
 */
@Composable
internal fun FirstFindPanel(card: FirstFindUi, atlas: Atlas, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(FIRST_FIND_WIDTH)).testTag(FIRST_FIND_TAG)
            .clickable(onClickLabel = "Open the collection", role = Role.Button, onClick = onClick),
        padding = Spacing.Space2,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bookSprite(card.itemId)?.takeIf { it in atlas.sprites }?.let { BookPicture(atlas, it, zoom = 1) }
            Column {
                PixelText(card.card.title)
                PixelText(card.card.where, color = colors.textSecondary)
                PixelText(card.card.quality, color = colors.textSecondary)
                PixelText(card.card.progress, color = colors.statusPositive)
            }
        }
    }
}

/** The set-complete card (D-1201): the title and what it gives; a tap or **OK** puts it away. */
@Composable
internal fun SetCompletePanel(card: SetCompleteUi, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(
        modifier.widthIn(max = scale.dp(SET_COMPLETE_WIDTH)).testTag(SET_COMPLETE_TAG).clickable(onClick = onDismiss),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title, style = CuteTown.type.title)
            PixelText(card.bonus, color = CuteTown.colors.statusPositive)
            PixelButton("OK", onDismiss, Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)))
        }
    }
}

/** How many letters of a found entry's first word stand in for its missing icon (D-1201's short name). */
private const val SHORT_NAME_LETTERS = 4

/** The grid slot's height, the entry's picture box, the bar, the cards' widths, art px. */
private const val CELL_HEIGHT = 30
private const val ENTRY_PICTURE = 40
private const val BOOK_BAR_WIDTH = 120
private const val FIRST_FIND_WIDTH = 190
private const val SET_COMPLETE_WIDTH = 200
