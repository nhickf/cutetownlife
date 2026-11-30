package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.holdsRod
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.seedPrice
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.withTool
import com.creativegrpcx.cutetownlife.core.sim.worn
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.abs

/** An interactable's `use` for a farm plot; its `plot` property is the index into the player's plots. */
internal const val PLOT = "plot"

/** The way the player faces: the direction of their last step (D-603's tile in front). */
enum class Facing(val dx: Int, val dy: Int) {
    Up(0, -1),
    Down(0, 1),
    Left(-1, 0),
    Right(1, 0),
    ;

    companion object {
        /** The direction of a step from [from] to [to] (a diagonal counts as its longer side, sideways on a tie). */
        fun of(from: Tile, to: Tile): Facing? {
            val dx = to.x - from.x
            val dy = to.y - from.y
            return when {
                dx == 0 && dy == 0 -> null
                abs(dx) >= abs(dy) -> if (dx > 0) Right else Left
                else -> if (dy > 0) Down else Up
            }
        }
    }
}

/** The player plot this map object stands for, or null when it isn't one. */
val Interactable.plotIndex: Int? get() = if (kind == PLOT) properties["plot"]?.toIntOrNull() else null

/** A plot as the map draws it: its [tile], what grows there ([cropId]) and how far ([grownPercent] of its days). */
data class PlotUi(
    val index: Int,
    val tile: Tile,
    val stage: PlotStage,
    val cropId: String? = null,
    val grownPercent: Int = 0,
) {
    /** Planted tiles block walking (D-1003's note). */
    val planted: Boolean get() = stage != PlotStage.Empty
}

/** How a plot looks: empty soil, a dry or watered crop on its way, or a ripe one. */
enum class PlotStage { Empty, Dry, Watered, Ready }

/** The map's plot tiles for [player]'s leased plots (the map has room for more than a player leases). */
fun plotsOn(map: TiledMap, player: Player): List<PlotUi> = map.interactables.mapNotNull { thing ->
    val index = thing.plotIndex ?: return@mapNotNull null
    val plot = player.plots.getOrNull(index) ?: return@mapNotNull null
    val tile = map.tileAt(PixelPoint(thing.rect.x, thing.rect.y))
    when (plot) {
        Plot.Empty -> PlotUi(index, tile, PlotStage.Empty)

        is Plot.Growing -> PlotUi(
            index,
            tile,
            if (plot.wateredToday) PlotStage.Watered else PlotStage.Dry,
            plot.cropId,
            plot.daysGrown * 100 / plot.daysNeeded.coerceAtLeast(1),
        )

        is Plot.Ready -> PlotUi(index, tile, PlotStage.Ready, plot.cropId, 100)
    }
}

/**
 * The plot the player works from [tile] (D-603): of the first [leased] plots, the one on the tile in front
 * ([facing]), else one of the 8 tiles around (never the one underfoot), the sides before the corners, then the lower
 * index. Null when none is in reach.
 */
fun plotInReach(map: TiledMap, tile: Tile, facing: Facing, leased: Int): Interactable? {
    val plots = map.interactables.filter { (it.plotIndex ?: Int.MAX_VALUE) < leased }
    fun at(t: Tile) = map.rectOf(t).let { r -> plots.firstOrNull { it.rect.intersects(r) } }
    at(Tile(tile.x + facing.dx, tile.y + facing.dy))?.let { return it }
    return AROUND.mapNotNull { (dx, dy) -> at(Tile(tile.x + dx, tile.y + dy)) }
        .minWithOrNull(compareBy({ it.distanceFrom(map, tile) }, { it.plotIndex }))
}

private val AROUND = (-1..1).flatMap { dx -> (-1..1).map { dy -> dx to dy } }.filter { it != 0 to 0 }

private fun Interactable.distanceFrom(map: TiledMap, tile: Tile): Int {
    val t = map.tileAt(PixelPoint(rect.x, rect.y))
    return abs(t.x - tile.x) + abs(t.y - tile.y)
}

/**
 * What the context button does on [player]'s plot [index] holding [held] (D-603, first match wins): a ripe crop is
 * Harvest whatever is held; a growing one is Pick early with the hoe while a typhoon is announced, else Water with
 * the can (Watered once done today, Needs can with another tool); an empty plot is Plant (the seed picker), No seeds
 * when no seed pack is unlocked and affordable. Too tired and Too late come from the engine's own costs.
 */
fun plotVerb(state: GameState, player: Player, index: Int, held: Tool?): InReach {
    val t = state.tunables
    fun tooled(verb: Verb, base: Cost, tool: Tool, doing: String): InReach {
        val cost = t.withTool(base, player.tool(tool))
        val blocked = when {
            player.clock.minutes + cost.minutes > Clock.DAY_LENGTH ->
                Blocked("Too late", "It's too late to work. Go to bed.")

            cost.stamina > player.stamina ->
                Blocked("Too tired", "$doing needs ${cost.stamina} stamina, you have ${player.stamina}.")

            else -> null
        }
        return InReach(verb, plot = index, blocked = blocked, cost = costLabel(cost))
    }
    return when (val plot = player.plots[index]) {
        is Plot.Ready -> tooled(Verb.Harvest, t.harvestCost, Tool.HOE, "Harvesting")

        is Plot.Growing -> when {
            held == Tool.HOE && earlyHarvestAllowed(state, plot) ->
                tooled(Verb.PickEarly, t.harvestCost, Tool.HOE, "Picking early")

            plot.wateredToday -> InReach(
                Verb.Water,
                plot = index,
                blocked = Blocked("Watered", "Watered today. ${readyIn(plot)}"),
            )

            held != Tool.WATERING_CAN -> InReach(
                Verb.Water,
                plot = index,
                blocked = Blocked("Needs can", "Hold the watering can to water this plot."),
            )

            else -> tooled(Verb.Water, t.waterCost, Tool.WATERING_CAN, "Watering")
        }

        Plot.Empty -> {
            val unlocked = Catalog.crops.filter { player.level(Skill.FARMING) >= checkNotNull(it.crop).farmingLevel }
            val cheapest = unlocked.minOfOrNull { state.seedPrice(it.id) }
            if (cheapest == null || cheapest > player.cash) {
                val from = cheapest?.let { "Seed packs cost from ${pesos(it)}; you have ${pesos(player.cash)}." }
                InReach(Verb.Plant, plot = index, blocked = Blocked("No seeds", from ?: "No seeds are unlocked yet."))
            } else {
                tooled(Verb.Plant, t.plantCost, Tool.HOE, "Planting")
            }
        }
    }
}

/** "5 min · 3 stamina". */
internal fun costLabel(cost: Cost): String = "${cost.minutes} min · ${cost.stamina} stamina"

/** How long a crop still needs, watered each day: "Ready tomorrow", "Ready in 3 days". */
private fun readyIn(plot: Plot.Growing): String {
    val nights = plot.daysNeeded - plot.daysGrown
    return if (nights <= 1) "Ready tomorrow." else "Ready in $nights days."
}

/** The engine's early-harvest rule (Design Review B8): a typhoon announced and enough of the crop's days grown. */
private fun earlyHarvestAllowed(state: GameState, plot: Plot.Growing): Boolean {
    val warned = state.stormWarnings.any {
        it.strength == StormStrength.TYPHOON || it.strength == StormStrength.SUPER_TYPHOON
    }
    return warned && plot.daysGrown * 100 / plot.daysNeeded >= state.tunables.earlyHarvestMinGrowthPercent
}

/**
 * One seed in the picker (D-104): its days and yield on this plot today ([meta]), "best now" or "off-season", the
 * seed pack's [price], and why it can't be planted ([locked]: the Farming level, or the money).
 */
data class SeedRow(
    val cropId: String,
    val name: String,
    val meta: String,
    val bestNow: Boolean,
    val price: String,
    val locked: String? = null,
) {
    val season: String get() = if (bestNow) "best now" else "off-season"
}

/** The plot sheet for an empty plot (D-104): "Plot N · Empty", the seeds and the planting cost. */
data class SeedPicker(val plot: Int, val title: String, val rows: List<SeedRow>, val cost: String)

/**
 * The seed picker for [player]'s empty plot [index]: every crop, in season first, with the days after the season and
 * the farmer perk and the yield after the off-season cut, as the engine will plant it. The seed pack is paid on
 * planting (the engine keeps no seeds in the bag).
 */
fun seedPicker(state: GameState, player: Player, index: Int): SeedPicker {
    val t = state.tunables
    val season = state.date.season
    val rows = Catalog.crops.map { crop ->
        val info = checkNotNull(crop.crop)
        val units = t.yieldUnits(crop, season)
        val unit = if (crop.unit == ItemUnit.KG) "kg" else "pc"
        val regrows = if (info.regrows > 0) " x${info.regrows + 1}" else ""
        val price = state.seedPrice(crop.id)
        SeedRow(
            cropId = crop.id,
            name = itemName(crop.id),
            meta = "${t.growDays(crop, season, player.role)} days · $units $unit$regrows",
            bestNow = info.bestSeason == season,
            price = pesos(price),
            locked = when {
                player.level(Skill.FARMING) < info.farmingLevel -> "Unlocks at Farming ${info.farmingLevel}"
                price > player.cash -> "Need ${pesos(price - player.cash)} more"
                else -> null
            },
        )
    }.sortedBy { !it.bestNow }
    val cost = t.withTool(t.plantCost, player.tool(Tool.HOE))
    return SeedPicker(index, "Plot ${index + 1} · Empty", rows, costLabel(cost))
}

/**
 * A hotbar slot (D-103 addendum, D-401): [label] is read aloud; a [tool] slot shows its [condition] (0..100) as a
 * bar, amber and "+20% stamina" when [worn].
 */
data class HotbarSlot(
    val label: String,
    val short: String,
    val tool: Tool? = null,
    val condition: Int? = null,
    val worn: Boolean = false,
)

/**
 * The hotbar for [player]: the hoe and the watering can with their condition, the rod when they hold one (CTL-705),
 * then empty slots up to five.
 */
fun hotbarOf(state: GameState, player: Player): List<HotbarSlot> {
    fun slot(tool: Tool, name: String, short: String): HotbarSlot {
        val held = player.tool(tool)
        val worn = state.tunables.worn(held)
        val label = if (worn) "$name, worn: ${wornExtra(state)}" else "$name, condition ${held.condition}"
        return HotbarSlot(label, short, tool, held.condition, worn)
    }
    val tools = listOfNotNull(
        slot(Tool.HOE, "Hoe", "Hoe"),
        slot(Tool.WATERING_CAN, "Watering can", "Can"),
        if (player.holdsRod) slot(Tool.ROD, "Rod", "Rod") else null,
    )
    return tools + List(HOTBAR_SLOTS - tools.size) { HotbarSlot("Empty slot", "") }
}

/** The hotbar's tool slots (D-103 addendum). */
private const val HOTBAR_SLOTS = 5

/** What a worn tool adds (D-401): "+20% stamina". */
internal fun wornExtra(state: GameState): String = "+${state.tunables.wornToolStaminaPercent - 100}% stamina"

/** The tool an action on a plot wears: the can for watering, the hoe for the rest. */
internal fun Verb.tool(): Tool? = when (this) {
    Verb.Water -> Tool.WATERING_CAN
    Verb.Plant, Verb.Harvest, Verb.PickEarly -> Tool.HOE
    else -> null
}

/** Tool names in the worn-tool toast. */
internal fun Tool.label(): String = when (this) {
    Tool.HOE -> "hoe"
    Tool.WATERING_CAN -> "watering can"
    Tool.ROD -> "rod"
}
