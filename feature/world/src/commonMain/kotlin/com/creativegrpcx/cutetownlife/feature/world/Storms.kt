package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.insurancePayout
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.vehicleDamageLine

/**
 * The landfall card (D-206, CTL-813): on the morning a storm lands, before the morning card. [title] names the
 * storm; [field] is each crop still in the field and what the storm took ("Nothing was in the field" when none),
 * then what crop insurance pays tonight for it (CTL-843);
 * [animals] what it does to the player's animals (empty without animals); [village] what changes in the village;
 * [vehicles] each vehicle it damaged, "Tricycle −20% condition" (CTL-1007; empty under a carport or with none).
 */
data class LandfallCard(
    val title: String,
    val field: List<String>,
    val animals: List<String>,
    val village: String,
    val vehicles: List<String> = emptyList(),
)

/**
 * The landfall card for [storm], from the morning it left ([morning]: the crops already hit). A crop's line counts
 * its plots and says the storm's `cropLossPercent`; the animals' lines follow the engine's rules (no eggs on a typhoon
 * or super typhoon night; the storm's happiness change) and the village line its numbers.
 */
internal fun landfallCard(
    storm: Storm,
    morning: RunningGame,
    vehicleDamage: Map<VehicleKind, Int> = emptyMap(),
): LandfallCard {
    val player = morning.player
    val t = morning.state.tunables
    val strength = storm.strength
    val crops = player.plots.mapNotNull {
        when (it) {
            is Plot.Growing -> it.cropId
            is Plot.Ready -> it.cropId
            Plot.Empty -> null
        }
    }
    val hit = if (crops.isEmpty()) {
        listOf("Nothing was in the field")
    } else {
        crops.groupingBy { it }.eachCount().map { (cropId, plots) ->
            val count = if (plots == 1) "1 plot" else "$plots plots"
            "${itemName(cropId)} · $count · yield −${storm.cropLossPercent}%"
        }
    }
    // Crop insurance (CTL-843): the engine pays the claim tonight, at tonight's middles (this morning's shown).
    val claim = if (player.insuranceClaim.isEmpty()) null else morning.state.insurancePayout(player)
    val field = hit + listOfNotNull(claim?.let { "Insurance pays ${pesos(it)} tonight" })
    val animals = buildList {
        if (player.animals.isEmpty()) return@buildList
        if (!layOn(strength) && player.animals.any { it.kind == AnimalKind.CHICKEN }) add("Hens won't lay tonight")
        if ((t.stormHappiness[strength] ?: 0) < 0) add("Your animals are unhappy")
    }
    val village = when (strength) {
        StormStrength.STORM -> "Fewer shoppers today"

        StormStrength.TYPHOON ->
            "The wholesale market has ${100 - t.typhoonVegetableStockPercent}% fewer vegetables today"

        StormStrength.SUPER_TYPHOON -> "The market and the stalls are closed today"
    }
    return LandfallCard(
        title = "The ${strength.label().lowercase()} is here",
        field = field,
        animals = animals,
        village = village,
        vehicles = vehicleDamage.filterValues { it > 0 }.map { (kind, points) -> vehicleDamageLine(kind, points) },
    )
}

/** Whether hens lay on a [strength] day: not on a typhoon or super typhoon (the engine's PRODUCTION step). */
private fun layOn(strength: StormStrength): Boolean =
    strength != StormStrength.TYPHOON && strength != StormStrength.SUPER_TYPHOON

/**
 * The night summary's advice under a storm warning (D-206), with the engine's early-harvest numbers: the floor is
 * [Tunables.superEarlyHarvestMinGrowthPercent] when a [superTyphoon] is on the way (CTL-837).
 */
internal fun stormAdvice(t: Tunables, superTyphoon: Boolean = false): String {
    val floor = if (superTyphoon) t.superEarlyHarvestMinGrowthPercent else t.earlyHarvestMinGrowthPercent
    // CTL-1036: at most 70 characters (was "pick early (half grown or more)", 76).
    return "Harvest ripe crops; pick early from ${growthWords(floor)} for ${t.earlyHarvestYieldPercent}% of the yield."
}

/** "half grown" at 50%, else "N% grown". */
private fun growthWords(percent: Int): String = if (percent == 50) "half grown" else "$percent% grown"

/** A tileable weather sprite drawn over the whole view (our art since v1). */
enum class FxLayer(val sprite: String) {
    RainLight("FX/Rain light"),
    RainHeavy("FX/Rain heavy"),
    Wind("FX/Wind"),
}

/**
 * The weather over the world (D-206, CTL-813), above the actors and below the HUD: the tiled [layers], whether the
 * world is [tinted] dark (typhoon and super typhoon days), and on storm days the [scattered] leaves, splashes and
 * puddles, placed from [seed] (the day). Only outdoors; none indoors or in the cave.
 */
data class WeatherFx(
    val layers: List<FxLayer>,
    val tinted: Boolean = false,
    val scattered: Boolean = false,
    val seed: Int = 0,
)

/**
 * The weather FX for map [mapId] on a day with [rain] and [storm] (the storm landed today), or null when there is
 * none to draw: indoors, [inCave], or a clear day without a storm.
 */
internal fun weatherFx(mapId: String, rain: Boolean, storm: StormStrength?, day: Int, inCave: Boolean): WeatherFx? {
    if (mapId !in OUTDOOR_MAPS || inCave) return null
    return when {
        storm != null -> WeatherFx(
            layers = listOf(FxLayer.RainHeavy, FxLayer.Wind),
            tinted = storm != StormStrength.STORM,
            scattered = true,
            seed = day,
        )

        rain -> WeatherFx(listOf(FxLayer.RainLight), seed = day)

        else -> null
    }
}

/** The maps under the sky: the village and the quarry (every other map is a room). */
internal val OUTDOOR_MAPS = setOf(WorldViewModel.VILLAGE, QUARRY_MAP)

/** Where a storm day's leaves, splashes and puddles (with their ripples) are, as tiles on open ground. */
data class FxSpots(val leaves: List<Tile>, val splashes: List<Tile>, val puddles: List<Tile>)

/**
 * The storm's spots on [map] for [seed] (the day): open ground only (walkable, no door, nothing to use there),
 * picked by a small hash of the seed, so a day always looks the same and no `kotlin.random` is involved.
 */
internal fun fxSpots(map: TiledMap, grid: CollisionGrid, seed: Int): FxSpots {
    val open = buildList {
        for (y in 0 until map.height) {
            for (x in 0 until map.width) {
                val tile = Tile(x, y)
                if (grid.isWalkable(tile) && grid.doorAt(tile) == null && grid.interactableAt(tile) == null) add(tile)
            }
        }
    }
    if (open.isEmpty()) return FxSpots(emptyList(), emptyList(), emptyList())
    val hash = SplitMix(seed.toLong() * 0x9E3779B97F4A7C15uL.toLong() + map.id.hashCode())
    fun pick(n: Int): List<Tile> = List(n) { open[hash.nextIndex(open.size)] }.distinct()
    return FxSpots(leaves = pick(FX_LEAVES), splashes = pick(FX_SPLASHES), puddles = pick(FX_PUDDLES))
}

/**
 * A small splitmix64 hash stream (CTL-879 shares it with the ambient life): enough to scatter a few sprites, the
 * same for the same [state] to start with. No `kotlin.random`, no clock.
 */
internal class SplitMix(private var state: Long) {
    /** The next 63 bits. */
    fun nextBits(): Long {
        state += 0x9E3779B97F4A7C15uL.toLong()
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        return z ushr 1
    }

    /** The next index in `0 until size`. */
    fun nextIndex(size: Int): Int = (nextBits() % size).toInt()
}

/** How many of each a storm day scatters. */
internal const val FX_LEAVES = 6
internal const val FX_SPLASHES = 8
internal const val FX_PUDDLES = 5
