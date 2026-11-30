package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.castCost
import com.creativegrpcx.cutetownlife.core.sim.castRefusal
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.trapRefusal
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.ui.itemName
import kotlin.math.abs
import kotlin.math.roundToInt

/** An interactable's `use` for a fishing spot (D-1101); its `spot` property names the engine's [FishingSpot]. */
internal const val FISH = "fish"

/** An interactable's `use` for the crab traps on the river bank (D-1101, Fishing 5). */
internal const val TRAPS = "traps"

/** The fishing spot this map object is, or null when it isn't one the engine knows. */
val Interactable.fishingSpot: FishingSpot?
    get() = if (kind == FISH) FishingSpot.entries.firstOrNull { it.name == properties["spot"] } else null

/** "The pond", "The river". */
internal fun FishingSpot.label(): String = when (this) {
    FishingSpot.POND -> "The pond"
    FishingSpot.RIVER -> "The river"
    FishingSpot.COAST -> "The coast"
    FishingSpot.DEEP_SEA -> "The deep sea"
}

/**
 * The water tile of [spot] the player at [tile] fishes (D-1101: the D-603 target is the tile in front): the one in
 * front when it is the spot's, else the spot's tile nearest the player. The cursor outlines it, not the whole pond.
 */
internal fun TiledMap.waterTile(spot: Interactable, tile: Tile, facing: Facing): Interactable {
    val first = tileAt(PixelPoint(spot.rect.x, spot.rect.y))
    val last = tileAt(PixelPoint(spot.rect.right - 1, spot.rect.bottom - 1))
    val front = Tile(tile.x + facing.dx, tile.y + facing.dy)
    val water = if (front.x in first.x..last.x && front.y in first.y..last.y) {
        front
    } else {
        Tile(tile.x.coerceIn(first.x, last.x), tile.y.coerceIn(first.y, last.y))
    }
    return spot.copy(rect = rectOf(water))
}

/**
 * The context button at a fishing spot (D-1101, D-603): Fish, with the cast's time and stamina (and the bait it
 * uses), or Disabled with the engine's refusal (no rod or license, the level, the bangka, the hours), then Too late
 * and Too tired from the cast's cost.
 */
fun GameState.fishVerb(player: Player, spot: FishingSpot): InReach {
    val cost = tunables.castCost(player)
    val blocked = castRefusal(player, spot)?.let { fishingBlocked(it) } ?: when {
        player.clock.minutes + cost.minutes > Clock.DAY_LENGTH ->
            Blocked("Too late", "It's too late to fish. Go to bed.")

        cost.stamina > player.stamina ->
            Blocked("Too tired", "Casting needs ${cost.stamina} stamina, you have ${player.stamina}.")

        else -> null
    }
    val bait = if (player.holdsBait) " · 1 bait" else ""
    return InReach(Verb.Fish, blocked = blocked, cost = costLabel(cost) + bait)
}

/** The crab traps on the river bank (D-1101): Traps, or Disabled with the engine's refusal (Fishing 5, the hours). */
fun GameState.trapsVerb(player: Player): InReach =
    InReach(Verb.Traps, blocked = trapRefusal(player)?.let { fishingBlocked(it) })

/** A cast uses one bait while the bag holds some (+15 points of bite chance, the cooperative sells it). */
internal val Player.holdsBait: Boolean get() = inventory.count(ItemIds.BAIT) > 0

/** A fishing refusal on the context button (D-603): the short [Blocked.label] and the line a tap toasts. */
internal fun GameState.fishingBlocked(rejection: Rejection): Blocked = when (rejection) {
    is Rejection.NoRod -> Blocked("No rod", "You need a fishing rod. Fishers start with a bamboo rod.")

    is Rejection.NoFishingLicense -> Blocked("No license", "Fishing here needs a fishing license.")

    is Rejection.SkillTooLow -> Blocked(
        "${rejection.skill.label()} ${rejection.needed}",
        "That needs ${rejection.skill.label()} ${rejection.needed}.",
    )

    is Rejection.NoBangka -> Blocked("No bangka", "The river is fished from a small bangka.")

    is Rejection.SpotClosed -> Blocked("Closed", spotClosedLine(rejection.spot))

    else -> Blocked("Can't", "You can't fish here now.")
}

/** Why [spot] is shut: the coast before its pier, else its hours ("The river is open 05:00–19:00."). */
internal fun GameState.spotClosedLine(spot: FishingSpot): String {
    if (spot == FishingSpot.COAST && TownProject.FISHING_PIER !in projects) {
        return "The coast opens once the fishing pier is built."
    }
    val rules = tunables.fishing.spots.getValue(spot)
    return "${spot.label()} is open ${rules.opens}–${rules.closes}."
}

/**
 * A cast under way (D-1101): at [spot], with [bait] when the bag holds some ([baitHeld] pieces). The screen plays the wait, the bite and
 * the timing bar, whose gold zone is [perfectScore] and up; then Reel in sends the score, or Auto. [serial] makes
 * each cast new (Cast again restarts the bar).
 */
data class CastingUi(
    val spot: FishingSpot,
    val place: String,
    val bait: Boolean,
    val baitHeld: Long,
    val perfectScore: Int,
    val serial: Int,
) {
    /** The panel's bait line (CTL-707): "Baited · 5 bait in the bag" (the pieces held as the cast starts). */
    val baitLine: String get() = "Baited · $baitHeld bait in the bag"
}

/**
 * The timing bar's score for the marker at [position] (0 the left end, 1 the right): 100 in the middle, falling to 0
 * at either end; [relaxed] (D-902) doubles the zones. The engine counts [CastingUi.perfectScore] and up as perfect.
 */
fun timingScore(position: Float, relaxed: Boolean = false): Int {
    val off = abs(position.coerceIn(0f, 1f) - 0.5f) * if (relaxed) 100f else 200f
    return (100f - off).roundToInt().coerceIn(0, 100)
}

/**
 * The catch card (D-1101): [title] ("Perfect catch!" when the timing was), the fish with its [quality], its [kg],
 * [qualityLine], the Fishing [xp], what is in the [bag] now, and how long it [keeps]. Cast again or a tap closes it.
 */
data class CatchCard(
    val title: String,
    val itemId: String,
    val name: String,
    val quality: Quality,
    val kg: String,
    val qualityLine: String,
    val xp: String,
    val bag: String,
    val keeps: String,
)

/**
 * The card for the cast that made [after] from [before], or null when nothing bit. [perfect] when the timing score
 * reached the engine's perfect one.
 */
fun GameState.catchCard(before: Player, after: Player, perfect: Boolean): CatchCard? {
    val cast = after.fishing.lastCast ?: return null
    val itemId = cast.itemId ?: return null
    val name = itemName(itemId)
    val piece = Catalog.item(itemId).unit == ItemUnit.PIECE
    val held = after.inventory.count(itemId)
    val creel = after.fishing.creel.filter { it.itemId == itemId }.sumOf { it.grams }
    val bag = when {
        piece -> "In your bag: $held"
        creel > 0 -> "In your bag: $held kg (+${kgLabel(creel)} in the creel)"
        else -> "In your bag: $held kg"
    }
    return CatchCard(
        title = if (perfect) "Perfect catch!" else "You caught a ${name.lowercase()}!",
        itemId = itemId,
        name = name,
        quality = cast.quality,
        kg = kgLabel(cast.grams),
        qualityLine = "${cast.quality.name.lowercase().replaceFirstChar { it.uppercase() }} quality",
        xp = "+${after.xp(Skill.FISHING) - before.xp(Skill.FISHING)} Fishing XP",
        bag = bag,
        keeps = keepsLine(after, itemId),
    )
}

/** "Nothing bit. +1 XP" (D-1101), with the Fishing XP the cast gave. */
internal fun nothingBit(before: Player, after: Player): String =
    "Nothing bit. +${after.xp(Skill.FISHING) - before.xp(Skill.FISHING)} XP"

/** "1.2 kg": grams to a tenth of a kilo. */
internal fun kgLabel(grams: Long): String {
    val tenths = (grams + 50) / 100
    return "${tenths / 10}.${tenths % 10} kg"
}

/**
 * How long [itemId] caught today keeps for [player] (D-1101's freshness line): its shelf days, longer with the ice
 * box and the house upgrade, as the night spoils it.
 */
internal fun GameState.keepsLine(player: Player, itemId: String): String {
    val shelf = Catalog.item(itemId).shelfDays ?: return "Keeps"
    val days = shelf + (if (player.iceBox) tunables.iceBoxExtraDays else 0) +
        if (player.houseUpgrade1) tunables.houseUpgrade1ExtraDays else 0
    return when {
        days <= 1 -> "Sell it today: it spoils tonight."
        days == 2 -> "Keeps 2 days: sell it by tomorrow."
        else -> "Keeps $days days."
    }
}

/**
 * The crab traps' sheet (D-1101): the [lines] (owned and set today, what is waiting, where to buy more), **Set trap**
 * ([setLabel], while [canSet]) and **Collect** (while [canCollect]), each [cost].
 */
data class TrapsSheet(
    val lines: List<String>,
    val setLabel: String,
    val canSet: Boolean,
    val canCollect: Boolean,
    val cost: String,
)

/** The traps' sheet for [player]: the engine's counts; set traps are rolled tonight, collected the next morning. */
fun GameState.trapsSheet(player: Player): TrapsSheet {
    val f = tunables.fishing
    val gear = player.fishing
    val left = gear.traps - gear.trapsSet
    val lines = buildList {
        add("Traps: ${gear.traps} of ${f.maxTraps} · ${gear.trapsSet} set today")
        add(
            if (gear.trapGrams > 0) {
                "Something is in your traps!"
            } else {
                "Nothing to collect. A set trap holds a crab by morning ${f.trapCrabPercent}% of the time."
            },
        )
        if (gear.traps < f.maxTraps) add("Buy traps at the Hardware Store.")
    }
    return TrapsSheet(
        lines = lines,
        setLabel = if (left > 0) "Set trap ($left left)" else "Set trap",
        canSet = left > 0,
        canCollect = gear.trapGrams > 0,
        cost = "${costLabel(f.trapCost)} each",
    )
}
