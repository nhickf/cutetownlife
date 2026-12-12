package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MiningDanger
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.caveFloor
import com.creativegrpcx.cutetownlife.core.sim.healerFee
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.sim.swingCost
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** An interactable's `use` for the cave mouth under the quarry's rock face (CTL-805, D-1103). */
internal const val CAVE = "cave"

/** One rock of the floor on screen: [broken] once mined, [ore] when it holds more than stone, [ladder] once shown. */
data class CaveRockUi(val broken: Boolean, val ore: Boolean, val ladder: Boolean)

/**
 * The cave floor the player is on (D-1103), read from the engine's floor ([caveFloor]), never rolled here: the
 * [rocks] (the ladder only under a rock already broken), the HUD [chip] ("Floor 7 · 9 rocks left"), the floor's
 * [band] of finds, whether the [lamp] is worn, an [elevator] floor, the [ladderFound] and whether it is the
 * [deepest]. [safe] says a support beam holds the floor today.
 */
data class CaveUi(
    val floor: Int,
    val rocks: List<CaveRockUi>,
    val chip: String,
    val band: String,
    val lamp: Boolean,
    val elevator: Boolean,
    val ladderFound: Boolean,
    val deepest: Boolean,
    val safe: Boolean,
    val leave: String,
    /** CTL-964: floors [DEEP_FLOOR] and down draw `Cave/Deep rock` and the darker tint. */
    val deep: Boolean = false,
)

/** The first deep floor (CTL-962, M13): jade, gold, ruby and fossils lie from here to the bottom. */
internal const val DEEP_FLOOR = 21

/** The deep floors' rock (our art v33), drawn while the atlas has no deep cave tiles. */
internal const val DEEP_ROCK_SPRITE = "Cave/Deep rock"

/** The cave floor for [player], or null when they are not in the cave. */
fun GameState.caveUi(player: Player): CaveUi? {
    val floor = player.mining.floor ?: return null
    val m = tunables.mining
    val rocks = caveFloor(player.id, floor)
    val broken = player.mining.rocksBroken[floor] ?: 0
    val left = (rocks.size - broken).coerceAtLeast(0)
    val safe = floor in player.mining.shored
    val deepest = floor >= m.floors
    val band = m.floorBands.last { it.fromFloor <= floor }.finds.joinToString(", ") { itemName(it.itemId) }
    return CaveUi(
        floor = floor,
        rocks = rocks.mapIndexed { i, r ->
            val done = i < broken
            // The bottom floor has no ladder down (CTL-962: DescendLadder refuses there), whatever its rocks rolled.
            CaveRockUi(done, ore = r.itemId != ItemIds.STONE, ladder = done && r.ladder && !deepest)
        },
        chip = "Floor $floor · $left ${if (left == 1) "rock" else "rocks"} left" +
            (if (deepest) " · Bottom" else "") + if (safe) " · safe today" else "",
        band = band,
        lamp = player.inventory.count(ItemIds.LAMP) > 0,
        elevator = floor % m.elevatorEvery == 0,
        ladderFound = !deepest && rocks.take(broken).any { it.ladder },
        deepest = deepest,
        safe = safe,
        leave = "Back up · ${m.caveMoveCost.minutes} min",
        deep = floor >= DEEP_FLOOR,
    )
}

/**
 * The context button inside the cave (D-1103): **Down** once a broken rock showed the ladder, else **Break** the
 * floor's next rock (its time and stamina by depth), Disabled with the reason when there is none left, hurt, too
 * late or too tired. While a warning is pending nothing is offered (the prompt has the screen).
 */
fun GameState.caveVerb(player: Player): InReach? {
    val cave = caveUi(player) ?: return null
    if (player.mining.warning) return null
    val m = tunables.mining
    if (cave.ladderFound && !cave.deepest) {
        val blocked = if (player.clock.minutes + m.caveMoveCost.minutes > Clock.DAY_LENGTH) {
            Blocked("Too late", "It's too late to go down. Head home.")
        } else {
            null
        }
        return InReach(Verb.Down, blocked = blocked, cost = "${m.caveMoveCost.minutes} min")
    }
    val cost = tunables.swingCost(cave.floor)
    val blocked = when {
        cave.rocks.all { it.broken } -> Blocked(
            "No rocks",
            if (cave.deepest) {
                "This floor is done, and it is the deepest."
            } else {
                "This floor is done and no ladder showed. Head back up."
            },
        )

        player.clock.minutes + cost.minutes > Clock.DAY_LENGTH -> Blocked(
            "Too late",
            "It's too late to mine. Head home.",
        )

        cost.stamina > player.stamina -> Blocked(
            "Too tired",
            "A swing takes ${cost.stamina} stamina, you have ${player.stamina}.",
        )

        else -> null
    }
    return InReach(Verb.Break, blocked = blocked, cost = costLabel(cost))
}

/** The cave mouth's context button: **Enter**, Disabled when the cave is closed (typhoon) or the player is hurt. */
fun GameState.caveMouthVerb(player: Player): InReach {
    val blocked = when {
        player.mining.injured -> Blocked("Hurt", "You're hurt: no mining until you've rested.")

        stormToday?.strength.let { it == StormStrength.TYPHOON || it == StormStrength.SUPER_TYPHOON } ->
            Blocked("Closed", "The cave is closed on typhoon days.")

        else -> null
    }
    return InReach(Verb.Cave, blocked = blocked)
}

/**
 * The cave mouth's sheet (D-1103): the [floors] to start at (floor 1, and each elevator floor reached), the gear
 * [worn], the world's [danger] in words and the closed-on-typhoon line. **Go down** starts at the chosen floor.
 */
data class CaveMouthSheet(val floors: List<Int>, val worn: String, val danger: String, val note: String)

/** The cave mouth's sheet for [player]: the danger line is the world's own (Mild offline). */
fun GameState.caveMouthSheet(player: Player): CaveMouthSheet {
    val m = tunables.mining
    val elevators = (m.elevatorEvery..minOf(player.mining.elevator, m.floors) step m.elevatorEvery).toList()
    val gear = buildList {
        add(if (player.inventory.count(ItemIds.HARD_HAT) > 0) "Hard hat" else "No hard hat")
        add(if (player.inventory.count(ItemIds.LAMP) > 0) "Lamp" else "No lamp")
        add("${player.inventory.count(ItemIds.SUPPORT_BEAM)} support beams")
    }
    return CaveMouthSheet(
        floors = listOf(1) + elevators,
        worn = "You have: ${gear.joinToString(", ")}",
        danger = when (m.danger) {
            MiningDanger.REAL -> "Danger: Real (a cave-in can hurt you)"
            MiningDanger.MILD -> "Danger: Mild (warnings, no injuries)"
            MiningDanger.OFF -> "Danger: Off (no cave-ins)"
        },
        note = "Floors 1–${m.floors}. Closed on typhoon days.",
    )
}

/**
 * The cave mouth's start chips in rows of at most [perRow] (CTL-964: floor 1 and the elevators to 40 make two rows of
 * five on a phone).
 */
internal fun caveFloorRows(floors: List<Int>, perRow: Int = CAVE_CHIPS_PER_ROW): List<List<Int>> =
    floors.chunked(perRow)

/** The line over the start chips once they wrap (CTL-964). */
internal const val CAVE_START_LINE = "Start at floor:"

/** Start chips a row on the cave mouth's sheet. */
internal const val CAVE_CHIPS_PER_ROW = 5

/**
 * True once [player] has been down to floor [DEEP_FLOOR] (CTL-964): in the cave there now, an elevator past it, a rock
 * broken there today, or a find in the book that only the deep floors give (gold ore, jade, the fossils).
 */
fun GameState.reachedDeepFloors(player: Player): Boolean {
    val g = player.mining
    if ((g.floor ?: 0) >= DEEP_FLOOR || g.elevator > DEEP_FLOOR || g.rocksBroken.keys.any { it >= DEEP_FLOOR }) {
        return true
    }
    val bands = tunables.mining.floorBands
    val shallow = bands.filter { it.fromFloor < DEEP_FLOOR }.flatMap { b -> b.finds.map { it.itemId } }.toSet()
    val deepOnly = bands.filter { it.fromFloor >= DEEP_FLOOR }.flatMap { b -> b.finds.map { it.itemId } } - shallow
    return deepOnly.any { it in player.book }
}

/**
 * The cave-in prompt (D-1103, M12): [text] and [danger] (the Real line, or null), **Shore up** with its beams
 * ([canShore]; [shoreNote] says why not), the "Clock waits" chip is the screen's, the caption is [caption].
 */
data class CaveInUi(
    val caption: String,
    val text: String,
    val danger: String?,
    val shore: String,
    val canShore: Boolean,
    val shoreNote: String?,
)

/** The warning for [player] while one is pending, else null. */
fun GameState.caveInUi(player: Player): CaveInUi? {
    if (!player.mining.warning) return null
    val beams = player.inventory.count(ItemIds.SUPPORT_BEAM)
    return CaveInUi(
        caption = "[The rock creaks]",
        text = "The rock creaks. Dust is falling. A cave-in may come on your next swing.",
        danger = "Keep swinging and you could be hurt.".takeIf { tunables.mining.danger == MiningDanger.REAL },
        shore = "Shore up (${tunables.mining.shoreUpCost.stamina} stamina, 1 beam)",
        canShore = beams >= 1,
        shoreNote = "No support beams".takeIf { beams < 1 },
    )
}

/**
 * The card after a cave-in hurt the player (D-1103): carried out at [stamina], the [dropped] ore ("2 Copper ore")
 * and the treatment: **Health Worker** for [fee] ([canPay]), or **Rest a day**.
 */
data class InjuryCard(val stamina: Int, val dropped: List<String>, val fee: String, val canPay: Boolean)

/** The injury card from the player before and after the swing that hurt them; the numbers are the engine's. */
fun GameState.injuryCard(before: Player, after: Player): InjuryCard {
    val dropped = before.mining.trip.keys.mapNotNull { id ->
        val lost = before.inventory.count(id) - after.inventory.count(id)
        if (lost > 0) "$lost ${itemName(id)}" else null
    }
    val fee = tunables.healerFee(after, netWorth(after.id))
    return InjuryCard(after.stamina, dropped, pesos(fee), canPay = after.cash >= fee)
}

/** True when this swing hurt the player: the engine set [com.creativegrpcx.cutetownlife.core.sim.MiningGear.injured]. */
internal fun hurtBetween(before: Player, after: Player): Boolean = !before.mining.injured && after.mining.injured
