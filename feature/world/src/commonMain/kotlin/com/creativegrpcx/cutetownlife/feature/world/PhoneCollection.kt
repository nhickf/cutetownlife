package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.CollectionTunables
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.collectionEntries
import com.creativegrpcx.cutetownlife.core.sim.collectionProgress
import com.creativegrpcx.cutetownlife.core.sim.collectionSetOf
import com.creativegrpcx.cutetownlife.core.sim.setComplete
import com.creativegrpcx.cutetownlife.core.ui.BOOK_NOT_YET
import com.creativegrpcx.cutetownlife.core.ui.FirstFindCard
import com.creativegrpcx.cutetownlife.core.ui.bookCompleteLine
import com.creativegrpcx.cutetownlife.core.ui.bookCountLine
import com.creativegrpcx.cutetownlife.core.ui.bookSetLine
import com.creativegrpcx.cutetownlife.core.ui.entryKind
import com.creativegrpcx.cutetownlife.core.ui.firstFoundLine
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.notFoundHint
import com.creativegrpcx.cutetownlife.core.ui.setBonusLine
import com.creativegrpcx.cutetownlife.core.ui.setCompleteCard
import com.creativegrpcx.cutetownlife.core.ui.title

// The phone's Collection app (CTL-946, D-1201): the book's four pages, an entry, and the first-find and set-complete
// cards. Words come from core:ui's CollectionTexts; the facts from core:sim's Collection.kt.

/** What the player chose in the app: the page ([set]) and the [open] entry's item id (found or not), or null. */
data class BookView(val set: CollectionSet = CollectionSet.CROPS, val open: String? = null)

/** A tab's label: "Crops", "Fish", "Mined", "Dishes". */
fun CollectionSet.tabLabel(): String = when (this) {
    CollectionSet.CROPS -> "Crops"
    CollectionSet.FISH -> "Fish"
    CollectionSet.MINED -> "Mined"
    CollectionSet.DISHES -> "Dishes"
}

/**
 * A slot of the grid: [found] shows [name] and the [sprite] (null: the name stands in, D-1201's placeholder) and a
 * silver or gold marker for [best] (null while not found; a NORMAL best has none); a not-found slot is "?".
 */
data class BookCellUi(
    val itemId: String,
    val found: Boolean,
    val name: String,
    val sprite: String?,
    val best: Quality?,
)

/** One of an entry's three quality pages: [label] "Normal", [found] or "Not yet" ([line]). */
data class QualityPageUi(val label: String, val found: Boolean, val line: String)

/**
 * An opened entry. Found: [name], [sprite], [kind], [firstFound], [count] and the [pages]. Not found: only the [hint]
 * (never the name or the picture).
 */
data class BookEntryUi(
    val itemId: String,
    val found: Boolean,
    val name: String? = null,
    val sprite: String? = null,
    val kind: String? = null,
    val firstFound: String? = null,
    val count: String? = null,
    val pages: List<QualityPageUi> = emptyList(),
    val hint: String? = null,
)

/**
 * The Collection app's page for [set]: the [setLine] "Crop log · 5 of 7" with its [fraction] bar, the [bonus] line (what
 * completing gives, or "Complete: ..." once [complete]), the grid [cells] in the set's order, and the [entry] over it.
 */
data class PhoneBook(
    val set: CollectionSet,
    val setLine: String,
    val fraction: Float,
    val bonus: String,
    val complete: Boolean,
    val cells: List<BookCellUi>,
    val entry: BookEntryUi? = null,
)

/** The first-find card (CTL-946): D-1201's lines for the entry just found, [set] the page a tap opens. */
data class FirstFindUi(val itemId: String, val set: CollectionSet, val card: FirstFindCard)

/** The set-complete card (CTL-946): "Crop log complete!" and what it gives. */
data class SetCompleteUi(val set: CollectionSet, val title: String, val bonus: String)

/** The set-complete card for [set], its bonus from [tunables]. */
internal fun setCompleteUi(set: CollectionSet, tunables: CollectionTunables): SetCompleteUi =
    setCompleteCard(set, tunables).let { SetCompleteUi(set, it.title, it.bonus) }

/**
 * The picture of an entry in the atlas, or null (the grid then shows its name): a crop's ripe frame, a dish's art, a deep
 * cave find's (CTL-963, [minedSprite]). Fish and the other mined finds have none yet (D-1201's placeholder).
 */
internal fun bookSprite(itemId: String): String? = when (collectionSetOf(itemId)) {
    CollectionSet.CROPS -> "crop/$itemId/${CROP_STAGES - 1}"
    CollectionSet.DISHES -> dishSprite(itemId)
    CollectionSet.MINED -> minedSprite(itemId)
    else -> null
}

/** The deep cave finds' art (CTL-963, our-art v33; the ruby is the jeweler's), else null. */
internal fun minedSprite(itemId: String): String? = when (itemId) {
    ItemIds.GOLD_ORE -> "Mined/Gold ore"
    ItemIds.JADE -> "Mined/Jade"
    ItemIds.SHELL_FOSSIL -> "Mined/Shell fossil"
    ItemIds.FERN_FOSSIL -> "Mined/Fern fossil"
    ItemIds.RUBY -> RUBY_SPRITE
    else -> null
}

/** The app for [player] at [view]. */
internal fun GameState.phoneBook(player: Player, view: BookView): PhoneBook {
    val set = view.set
    val ids = collectionEntries(set)
    val progress = collectionProgress(player, set)
    val complete = player.setComplete(set)
    val collection = tunables.collection
    return PhoneBook(
        set = set,
        setLine = bookSetLine(set, progress.found, progress.total),
        fraction = if (progress.total == 0) 0f else progress.found.toFloat() / progress.total,
        bonus = if (complete) bookCompleteLine(set, collection) else setBonusLine(set, collection),
        complete = complete,
        cells = ids.map { id ->
            val entry = player.book[id]
            BookCellUi(
                itemId = id,
                found = entry != null,
                name = if (entry != null) itemName(id) else "?",
                sprite = entry?.let { bookSprite(id) },
                best = entry?.best,
            )
        },
        entry = view.open?.takeIf { it in ids }?.let { bookEntry(player, it) },
    )
}

/**
 * The entry for [itemId]. The engine keeps only the best quality found (`BookEntry.best`), so a quality page counts as
 * found when it is at or below it: gold implies silver and normal.
 */
private fun GameState.bookEntry(player: Player, itemId: String): BookEntryUi {
    val entry = player.book[itemId] ?: return BookEntryUi(itemId, found = false, hint = notFoundHint(itemId, tunables))
    return BookEntryUi(
        itemId = itemId,
        found = true,
        name = itemName(itemId),
        sprite = bookSprite(itemId),
        kind = entryKind(itemId, tunables),
        firstFound = firstFoundLine(entry.firstFoundOn),
        count = bookCountLine(itemId, entry.count),
        pages = Quality.entries.map { q ->
            val got = q <= entry.best
            QualityPageUi(q.title(), got, if (got) "Found" else BOOK_NOT_YET)
        },
    )
}

/**
 * The tile's NEW: an entry first found after [seenDay] (the day the app was last opened, null = never), or a find made
 * since it was opened ([fresh], the VM's memory, which also covers finds later the same day).
 */
internal fun Player.bookUnread(seenDay: Int?, fresh: Boolean): Boolean =
    fresh || book.values.any { it.firstFoundOn > (seenDay ?: 0) }
