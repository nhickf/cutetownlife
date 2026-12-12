package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/**
 * A category of the regional fair (CTL-998, D-1504): best crop, best dish, and (CTL-1028) the prize animal and best
 * stall (the basketball finals come later; DECISIONS 2026-12-11). [itemCategory] is the catalog category it takes from
 * the bag ([Action.EnterRegionalFair]); null for the two that take no item ([Action.EnterRegionalFairAnimal],
 * [Action.EnterRegionalFairStall]).
 */
@Serializable
enum class FairCategory(val itemCategory: ItemCategory?) {
    CROP(ItemCategory.CROP),
    DISH(ItemCategory.DISH),
    ANIMAL(null),
    STALL(null),
}

/**
 * The villages at the regional fair (CTL-998): this world's own ([HOME]) and three AI villages, whose names are the
 * screens' (core:ui).
 */
@Serializable
enum class FairVillage { HOME, SAN_ISIDRO, MALAYA, BAGUMBAYAN }

/** The three AI villages, in the fair's order. */
val AI_FAIR_VILLAGES: List<FairVillage> = FairVillage.entries.filter { it != FairVillage.HOME }

/**
 * One entry in this year's regional fair (CTL-998, [Action.EnterRegionalFair]): [playerId]'s [itemId] of [quality] in
 * [category], scored [score] by [judgedScore] when entered on [day] at [at] (the judges keep the unit). CTL-1028: a
 * prize animal's entry has [itemId] "" and its [animalId] and [animalKind] (scored by [animalFairScore]); a stall's
 * [itemId] "" (scored by [stallFairScore]).
 */
@Serializable
data class FairEntry(
    val playerId: String,
    val category: FairCategory,
    val itemId: String,
    val quality: Quality,
    val score: Int,
    val day: Int,
    val at: Clock,
    val animalId: Int? = null,
    val animalKind: AnimalKind? = null,
)

/**
 * One village's place in a category (CTL-998): [village], its [score] and [place] (1 = first). For [FairVillage.HOME]
 * the entrant: [playerId] (null when the village sent a villager's entry, [villagerId]) and the entry's [itemId] and
 * [quality] (null for the villager's, and for an animal or a stall), and a prize animal's [animalKind] (CTL-1028).
 */
@Serializable
data class FairPlace(
    val village: FairVillage,
    val score: Int,
    val place: Int,
    val playerId: String? = null,
    val villagerId: String? = null,
    val itemId: String? = null,
    val quality: Quality? = null,
    val animalKind: AnimalKind? = null,
)

/** A category's ranking (CTL-998), best first, and the prize the Village Fund took when the village won it. */
@Serializable
data class FairCategoryResult(val category: FairCategory, val ranking: List<FairPlace>, val prize: Long = 0) {
    /** The village's own place. */
    val home: FairPlace get() = ranking.first { it.village == FairVillage.HOME }

    /** True when the village won this category. */
    val won: Boolean get() = ranking.first().village == FairVillage.HOME

    /** The player whose entry won this category for the village, or null (lost, or a villager's entry). */
    val winningPlayer: String? get() = if (won) home.playerId else null
}

/** The regional fair's results (CTL-998, [NightSummary.fair]): a ranking a category. */
@Serializable
data class FairResult(val categories: List<FairCategoryResult>) {
    /** True when the village won any category: more visitors for a year ([fairDemandPercent]). */
    val wonAny: Boolean get() = categories.any { it.won }

    /** The players whose entries won a category tonight. */
    val winners: Set<String> get() = categories.mapNotNull { it.winningPlayer }.toSet()

    /** [category]'s result, or null. */
    fun of(category: FairCategory): FairCategoryResult? = categories.firstOrNull { it.category == category }
}

/** Salt for the AI villages' fair scores (CTL-998), so rolling them never moves any other roll. */
private const val FAIR_STREAM = 0x0FA1_2998

/** True when [GameState.date] is the regional fair's day ([TownTunables.regionalFairDay] of Cool). */
fun GameState.regionalFairToday(): Boolean =
    date.season == Season.COOL && date.dayOfSeason == tunables.government.town.regionalFairDay

/** True on the days entries are taken (CTL-998): Cool 1 up to the day before the fair. */
fun GameState.fairEntriesOpen(): Boolean =
    date.season == Season.COOL && date.dayOfSeason < tunables.government.town.regionalFairDay

/** [playerId]'s entry in [category] this year, or null. */
fun GameState.fairEntryOf(playerId: String, category: FairCategory): FairEntry? =
    fairEntries.firstOrNull { it.playerId == playerId && it.category == category }

/** The village's entry in [category] so far: the best score, ties to the earlier entry; null when nobody entered. */
fun GameState.villageFairEntry(category: FairCategory): FairEntry? = fairEntries.withIndex()
    .filter { it.value.category == category }
    .sortedWith(compareBy({ -it.value.score }, { it.value.day }, { it.value.at.minutes }, { it.index }))
    .firstOrNull()?.value

/**
 * Why [actor] can't enter the fair now, whatever the entry, or null: [Rejection.NotTown] below Town,
 * [Rejection.NotHere] at the quarry, [Rejection.HallClosed] outside the Village Hall's hours, [Rejection.FairClosed]
 * outside Cool 1..19.
 */
private fun GameState.fairDeskRefusal(actor: String): Rejection? {
    val player = player(actor)
    val g = tunables.government
    return when {
        townLevel < TownLevel.TOWN -> Rejection.NotTown
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        !fairEntriesOpen() -> Rejection.FairClosed
        else -> null
    }
}

/**
 * Why [actor] can't enter [itemId] of [quality] in [category] now, or null ([Action.EnterRegionalFair]'s refusals in
 * order): [fairDeskRefusal]'s, then [Rejection.NotAnEntry] for an item not of the category (any item for the prize
 * animal and best stall), [Rejection.NotInBag], [Rejection.AlreadyEntered] (one a category a player).
 */
fun GameState.fairEntryRefusal(actor: String, category: FairCategory, itemId: String, quality: Quality): Rejection? {
    fairDeskRefusal(actor)?.let { return it }
    val item = Catalog.all.firstOrNull { it.id == itemId }
    return when {
        item == null || category.itemCategory == null || item.category != category.itemCategory ->
            Rejection.NotAnEntry(itemId)

        judgedScore(actor, itemId, quality) == null -> Rejection.NotInBag(itemId, quality)

        fairEntryOf(actor, category) != null -> Rejection.AlreadyEntered

        else -> null
    }
}

/**
 * [Action.EnterRegionalFair]: the freshest unit of [itemId] of [quality] leaves the bag (the judges keep it), scored by
 * the festival contests' [judgedScore]; no clock or stamina.
 */
internal fun GameState.enterRegionalFair(
    actor: String,
    category: FairCategory,
    itemId: String,
    quality: Quality,
): Outcome {
    fairEntryRefusal(actor, category, itemId, quality)?.let { return reject(it) }
    val player = player(actor)
    val score = judgedScore(actor, itemId, quality)!!
    val entry = FairEntry(actor, category, itemId, quality, score, date.day, player.clock)
    return Outcome(
        copy(fairEntries = fairEntries + entry)
            .updatePlayer(actor) { it.copy(inventory = it.inventory.takeFreshest(itemId, quality)) },
    )
}

/**
 * [animal]'s prize-animal score (CTL-1028): [TownTunables.fairAnimalBase] + happiness (clamped 0..100) ×
 * [TownTunables.fairHappinessPermille] ÷ 1,000 rounded down (30..90 at the defaults), + [TownTunables.fairFedBonus]
 * when it ate yesterday and today.
 */
fun Tunables.animalFairScore(animal: Animal): Int {
    val town = government.town
    val happiness = animal.happiness.coerceIn(0, Balance.MAX_HAPPINESS)
    val fed = if (animal.fedYesterday && animal.fedToday) town.fairFedBonus else 0
    return town.fairAnimalBase + happiness * town.fairHappinessPermille / 1_000 + fed
}

/**
 * [player]'s best-stall score (CTL-1028): [TownTunables.fairStallBase] + [TownTunables.fairRegularPoints] a regular +
 * the units the stall sold yesterday ([Player.soldYesterday]) ÷ [TownTunables.fairUnitsPerPoint] rounded down, at most
 * [TownTunables.fairStallMax].
 */
fun Tunables.stallFairScore(player: Player): Int {
    val town = government.town
    val units = player.soldYesterday.values.sum()
    val score = town.fairStallBase.toLong() + town.fairRegularPoints.toLong() * player.regulars +
        units / town.fairUnitsPerPoint
    return score.coerceAtMost(town.fairStallMax.toLong()).toInt()
}

/** True while [playerId]'s animal [animalId] is entered in this year's fair (CTL-1028): no butchering or selling it. */
fun GameState.animalAtTheFair(playerId: String, animalId: Int): Boolean =
    fairEntries.any { it.playerId == playerId && it.category == FairCategory.ANIMAL && it.animalId == animalId }

/**
 * Why [actor] can't enter animal [animalId] as the prize animal now, or null ([Action.EnterRegionalFairAnimal]'s
 * refusals in order): [fairDeskRefusal]'s, then [Rejection.NoSuchAnimal], [Rejection.NotGrown],
 * [Rejection.AlreadyEntered].
 */
fun GameState.fairAnimalRefusal(actor: String, animalId: Int): Rejection? {
    fairDeskRefusal(actor)?.let { return it }
    val animal = player(actor).animals.firstOrNull { it.id == animalId }
    return when {
        animal == null -> Rejection.NoSuchAnimal(animalId)
        !animal.grown(tunables) -> Rejection.NotGrown(animalId)
        fairEntryOf(actor, FairCategory.ANIMAL) != null -> Rejection.AlreadyEntered
        else -> null
    }
}

/**
 * [Action.EnterRegionalFairAnimal]: [animalId] is the player's prize animal, scored by [animalFairScore]; it stays home
 * (fed and laying as ever) but [animalAtTheFair] until the fair's night. No clock or stamina.
 */
internal fun GameState.enterRegionalFairAnimal(actor: String, animalId: Int): Outcome {
    fairAnimalRefusal(actor, animalId)?.let { return reject(it) }
    val player = player(actor)
    val animal = player.animals.first { it.id == animalId }
    val entry = FairEntry(
        actor, FairCategory.ANIMAL, "", Quality.NORMAL, tunables.animalFairScore(animal), date.day, player.clock,
        animalId = animalId, animalKind = animal.kind,
    )
    return Outcome(copy(fairEntries = fairEntries + entry))
}

/**
 * Why [actor] can't enter the best stall now, or null ([Action.EnterRegionalFairStall]'s refusals in order):
 * [fairDeskRefusal]'s, then [Rejection.NoStall], [Rejection.AlreadyEntered].
 */
fun GameState.fairStallRefusal(actor: String): Rejection? {
    fairDeskRefusal(actor)?.let { return it }
    return when {
        player(actor).stall == null -> Rejection.NoStall
        fairEntryOf(actor, FairCategory.STALL) != null -> Rejection.AlreadyEntered
        else -> null
    }
}

/** [Action.EnterRegionalFairStall]: the player's stall, scored by [stallFairScore] now. No clock or stamina. */
internal fun GameState.enterRegionalFairStall(actor: String): Outcome {
    fairStallRefusal(actor)?.let { return reject(it) }
    val player = player(actor)
    val entry = FairEntry(
        actor,
        FairCategory.STALL,
        "",
        Quality.NORMAL,
        tunables.stallFairScore(player),
        date.day,
        player.clock,
    )
    return Outcome(copy(fairEntries = fairEntries + entry))
}

/** AI village [village]'s score in [category] at this year's fair: world seed, year, village and category only. */
fun GameState.aiFairScore(village: FairVillage, category: FairCategory): Int {
    val town = tunables.government.town
    val seed = mix(mix(mix(mix(worldSeed, FAIR_STREAM), date.year), village.ordinal), category.ordinal)
    return SeededRandom(seed).nextInt(town.fairAiScoreMin, town.fairAiScoreMax + 1)
}

/**
 * Tonight's regional fair ([NightStep.CONTESTS], after the photo contest; CTL-998): on [TownTunables.regionalFairDay] of
 * Cool from Town. Each category ranks the village's entry ([villageFairEntry], else a villager's at
 * [TownTunables.fairVillagerScore]) against the AI villages' ([aiFairScore]), best first; a tie keeps the village ahead
 * (it is listed first). A win pays [TownTunables.fairPrizePesos] into the Village Fund ([FundLine.FAIR_PRIZE]) and the
 * winning player entrant [TownTunables.fairReputation] (their [Plaque.REGIONAL_FAIR] comes in [plaquesEarned]); any win
 * sets [GameState.fairWonOn]. Entries clear on the fair's night either way. Returns the state and the result (null: no
 * fair tonight).
 */
internal fun GameState.regionalFair(): Pair<GameState, FairResult?> {
    if (!regionalFairToday()) return this to null
    val cleared = copy(fairEntries = emptyList())
    if (townLevel < TownLevel.TOWN) return cleared to null
    val town = tunables.government.town
    val categories = FairCategory.entries.map { category ->
        val entry = villageFairEntry(category)
        val home = if (entry != null) {
            val item = entry.itemId.takeIf { category.itemCategory != null }
            FairPlace(
                FairVillage.HOME,
                entry.score,
                0,
                entry.playerId,
                null,
                item,
                entry.quality.takeIf { item != null },
                entry.animalKind,
            )
        } else {
            FairPlace(FairVillage.HOME, town.fairVillagerScore, 0, villagerId = town.fairVillagers[category])
        }
        val ranked = (listOf(home) + AI_FAIR_VILLAGES.map { FairPlace(it, aiFairScore(it, category), 0) })
            .withIndex()
            .sortedWith(compareBy({ -it.value.score }, { it.index }))
            .mapIndexed { i, place -> place.value.copy(place = i + 1) }
        val won = ranked.first().village == FairVillage.HOME
        FairCategoryResult(category, ranked, if (won) town.fairPrizePesos else 0)
    }
    val result = FairResult(categories)
    var state = cleared
    result.categories.filter { it.won }.forEach { won ->
        state = state.fundMoved(FundLine.FAIR_PRIZE, won.prize, won.home.playerId ?: FundBook.VILLAGE)
        won.winningPlayer?.let { id ->
            state = state.updatePlayer(id) { it.copy(reputation = it.reputation + town.fairReputation) }
        }
    }
    if (result.wonAny) state = state.copy(fairWonOn = date.day)
    return state to result
}

/**
 * The fair's demand bonus (CTL-998): 100 + [TownTunables.fairDemandPercent] on the [TownTunables.fairDemandDays] days
 * after a win ([GameState.fairWonOn]), else null.
 */
fun GameState.fairDemandPercent(): Int? {
    val won = fairWonOn ?: return null
    val town = tunables.government.town
    return if (date.day > won && date.day <= won + town.fairDemandDays) 100 + town.fairDemandPercent else null
}
