package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.AI_FAIR_VILLAGES
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairCategoryResult
import com.creativegrpcx.cutetownlife.core.sim.FairPlace
import com.creativegrpcx.cutetownlife.core.sim.FairResult
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.fairEntriesOpen
import com.creativegrpcx.cutetownlife.core.sim.fairEntryOf
import com.creativegrpcx.cutetownlife.core.sim.fairEntryRefusal
import com.creativegrpcx.cutetownlife.core.sim.judgedScore
import com.creativegrpcx.cutetownlife.core.sim.regionalFairToday
import com.creativegrpcx.cutetownlife.core.sim.villageFairEntry
import com.creativegrpcx.cutetownlife.core.ui.FAIR_ENTER
import com.creativegrpcx.cutetownlife.core.ui.FAIR_ENTRY_NOTE
import com.creativegrpcx.cutetownlife.core.ui.FAIR_VILLAGER_ENTRY
import com.creativegrpcx.cutetownlife.core.ui.REGIONAL_FAIR_TITLE
import com.creativegrpcx.cutetownlife.core.ui.fairEntriesLine
import com.creativegrpcx.cutetownlife.core.ui.fairEntryLine
import com.creativegrpcx.cutetownlife.core.ui.fairEntryTitle
import com.creativegrpcx.cutetownlife.core.ui.fairItemLine
import com.creativegrpcx.cutetownlife.core.ui.fairLostLine
import com.creativegrpcx.cutetownlife.core.ui.fairNothingLine
import com.creativegrpcx.cutetownlife.core.ui.fairTomorrowLine
import com.creativegrpcx.cutetownlife.core.ui.fairVillagerEntryLine
import com.creativegrpcx.cutetownlife.core.ui.fairWhenLine
import com.creativegrpcx.cutetownlife.core.ui.fairWonLine
import com.creativegrpcx.cutetownlife.core.ui.fairYoursLine
import com.creativegrpcx.cutetownlife.core.ui.heading
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.plaqueMorningLine
import com.creativegrpcx.cutetownlife.core.ui.short
import com.creativegrpcx.cutetownlife.core.ui.title

// The regional fair on screen (CTL-999, D-1504): the town board's fair row from Town, the entry sheet, and the results
// card after the fair's night. Scores are the engine's own (judgedScore); nothing here rolls or decides.

/** One category on the fair row: its [title] ("Best crop"), the village's [entry] so far, the player's [yours]. */
data class FairCategoryRowUi(
    val category: FairCategory,
    val title: String,
    val entry: String,
    val yours: String? = null,
    val enter: String = FAIR_ENTER,
)

/** The town board's Regional fair row (from Town): [title], [whenLine], the [status] of entries, a row a category. */
data class FairRowUi(
    val title: String,
    val whenLine: String,
    val status: String,
    val categories: List<FairCategoryRowUi>,
)

/**
 * The entry sheet for [category] (inside the town board): [title], the [rule] and [note], the bag's [rows] as the
 * contest sheet's judged rows (the best preselected), or [emptyLine]; [status] the engine's refusal in words (Enter
 * Disabled with it), [entered] once the player has an entry in the category.
 */
data class FairEntrySheetUi(
    val category: FairCategory,
    val title: String,
    val rule: String,
    val note: String,
    val rows: List<ContestRow>,
    val emptyLine: String?,
    val status: String?,
    val entered: String?,
    val enter: String = FAIR_ENTER,
) {
    /** The row Enter would send, or null. */
    val choice: ContestRow? get() = rows.firstOrNull { it.selected }

    /** True when Enter sends. */
    val canEnter: Boolean get() = choice != null && status == null && entered == null
}

/** "Gold tomato" for an entry of [itemId] at [quality] (silver and gold named). */
internal fun fairItem(itemId: String, quality: Quality?): String =
    fairItemLine(quality?.takeIf { it != Quality.NORMAL }?.title(), itemName(itemId))

/** The Regional fair row for [viewer], or null below Town. */
internal fun GameState.fairRow(viewer: Player): FairRowUi? {
    if (townLevel < TownLevel.TOWN) return null
    val town = tunables.government.town
    // The item categories only: the prize animal and best stall come on screen with CTL-1029.
    val categories = FairCategory.entries.filter { it.itemCategory != null }.map { category ->
        val best = villageFairEntry(category)
        val mine = fairEntryOf(viewer.id, category)
        val entry = best?.let {
            val who = if (it.playerId == viewer.id) YOU else players.firstOrNull { p -> p.id == it.playerId }?.name
            fairEntryLine(fairItem(it.itemId, it.quality), who ?: it.playerId, it.score)
        } ?: FAIR_VILLAGER_ENTRY
        val yours = mine?.takeIf { it != best }?.let { fairYoursLine(fairItem(it.itemId, it.quality), it.score) }
        FairCategoryRowUi(category, category.heading(), entry, yours)
    }
    return FairRowUi(
        title = REGIONAL_FAIR_TITLE,
        whenLine = fairWhenLine(town.regionalFairDay, AI_FAIR_VILLAGES.size),
        status = fairEntriesLine(
            town.regionalFairDay,
            fairEntriesOpen(),
            regionalFairToday(),
            tunables.government.hallCloses.short(),
        ),
        categories = categories,
    )
}

/** The entry sheet's refusal in words (D-1504): every [fairEntryRefusal] the sheet can meet. */
internal fun GameState.fairRefusalLine(refusal: Rejection): String = when (refusal) {
    Rejection.NotTown -> "The fair opens at Town level"
    is Rejection.NotHere -> "Enter at the Village Hall"
    is Rejection.HallClosed -> "Hall open ${refusal.opens.short()} to ${refusal.closes.short()}"
    Rejection.FairClosed -> "Entries open Cool 1 to ${tunables.government.town.regionalFairDay - 1}"
    is Rejection.NotAnEntry -> "Not an entry for this category"
    is Rejection.NotInBag -> "Not in your bag"
    Rejection.AlreadyEntered -> "You've entered already"
    else -> "Can't enter now"
}

/** The entry sheet for [viewer] in [category]; [chosen] the row picked (the best otherwise). */
internal fun GameState.fairEntrySheet(
    viewer: Player,
    category: FairCategory,
    chosen: ContestChoice? = null,
): FairEntrySheetUi {
    val candidates = Catalog.all.filter { it.category == category.itemCategory }.flatMap { item ->
        val batches = viewer.inventory.batches[item.id].orEmpty()
        Quality.entries.mapNotNull { quality ->
            val quantity = batches.filter { it.quality == quality }.sumOf { it.quantity }
            if (quantity <= 0) return@mapNotNull null
            val score = judgedScore(viewer.id, item.id, quality) ?: return@mapNotNull null
            ContestRow(item.id, quality, itemName(item.id), quantity, score, selected = false)
        }
    }
    val pick = candidates.firstOrNull { chosen != null && it.itemId == chosen.itemId && it.quality == chosen.quality }
        ?: candidates.maxByOrNull { it.score }
    val rows = candidates.map { it.copy(selected = it === pick) }
    val mine = fairEntryOf(viewer.id, category)
    // The refusal for the picked row; with nothing to pick, only the refusals that don't name an item.
    val probe = pick ?: Catalog.all.firstOrNull { it.category == category.itemCategory }
        ?.let { ContestRow(it.id, Quality.NORMAL, "", 0, 0, false) }
    val refusal = probe?.let { fairEntryRefusal(viewer.id, category, it.itemId, it.quality) }
        ?.takeIf { pick != null || (it !is Rejection.NotInBag && it !is Rejection.NotAnEntry) }
    return FairEntrySheetUi(
        category = category,
        title = fairEntryTitle(category),
        rule = tunables.judgedRule(),
        note = FAIR_ENTRY_NOTE,
        rows = rows,
        emptyLine = fairNothingLine(category).takeIf { rows.isEmpty() },
        status = refusal?.takeIf { mine == null }?.let { fairRefusalLine(it) },
        entered = mine?.let { fairYoursLine(fairItem(it.itemId, it.quality), it.score) },
    )
}

/** Today in the village on the day before the fair (from Town): "Regional fair tomorrow: enter at the ... 17:00." */
internal fun GameState.fairTomorrow(): String? {
    if (townLevel < TownLevel.TOWN) return null
    val town = tunables.government.town
    if (date.season != Season.COOL) return null
    if (date.dayOfSeason != town.regionalFairDay - 1) return null
    return fairTomorrowLine(tunables.government.hallCloses.short())
}

// The results card.

/** One village on a category's ranking: [place], [name], [score], the entry's [detail], [home] the village's own. */
data class FairResultRowUi(
    val place: Int,
    val name: String,
    val score: Int,
    val detail: String? = null,
    val home: Boolean = false,
)

/** A category on the results card: [title], the [rows] best first, and the [line] (won or lost). */
data class FairResultCategoryUi(
    val category: FairCategory,
    val title: String,
    val rows: List<FairResultRowUi>,
    val line: String,
    val won: Boolean,
)

/** The results card (CTL-999) after the fair's night: a category each, the [plaque] line for a winning entrant. */
data class FairResultsCardUi(
    val title: String,
    val categories: List<FairResultCategoryUi>,
    val reputation: String? = null,
    val plaque: String? = null,
)

/**
 * The results card for [viewer] from [result]; [village] is the village's name, [plaqueTonight] true when the night
 * gave the viewer [Plaque.REGIONAL_FAIR].
 */
internal fun GameState.fairResultsCard(
    result: FairResult,
    viewer: Player,
    village: String,
    plaqueTonight: Boolean,
): FairResultsCardUi {
    val home = village.ifBlank { FairVillage.HOME.title() }
    val categories = result.categories.map { toUi(it, viewer, home) }
    val winner = viewer.id in result.winners
    return FairResultsCardUi(
        title = REGIONAL_FAIR_TITLE,
        categories = categories,
        reputation = if (winner) "+${tunables.government.town.fairReputation} reputation" else null,
        plaque = if (winner && plaqueTonight) plaqueMorningLine(Plaque.REGIONAL_FAIR) else null,
    )
}

private fun GameState.toUi(result: FairCategoryResult, viewer: Player, home: String): FairResultCategoryUi {
    val rows = result.ranking.map { place -> row(place, viewer, home) }
    val winner = result.ranking.first().village
    return FairResultCategoryUi(
        category = result.category,
        title = result.category.heading(),
        rows = rows,
        line = if (result.won) fairWonLine(result.category, home) else fairLostLine(result.category, winner),
        won = result.won,
    )
}

private fun GameState.row(place: FairPlace, viewer: Player, home: String): FairResultRowUi {
    if (place.village != FairVillage.HOME) return FairResultRowUi(place.place, place.village.title(), place.score)
    val playerId = place.playerId
    val itemId = place.itemId
    val villagerId = place.villagerId
    val detail = when {
        playerId != null && itemId != null -> {
            val who = if (playerId == viewer.id) YOU else players.firstOrNull { it.id == playerId }?.name ?: playerId
            "${fairItem(itemId, place.quality)} · $who"
        }

        villagerId != null -> fairVillagerEntryLine(Roster.byId(villagerId)?.name ?: villagerId)

        else -> null
    }
    return FairResultRowUi(place.place, home, place.score, detail, home = true)
}

private const val YOU = "You"
