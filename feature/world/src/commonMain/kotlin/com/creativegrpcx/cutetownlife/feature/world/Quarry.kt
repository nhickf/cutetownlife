package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.carriedGrams
import com.creativegrpcx.cutetownlife.core.sim.carryGrams
import com.creativegrpcx.cutetownlife.core.sim.deliveryPrice
import com.creativegrpcx.cutetownlife.core.sim.fuelPrice
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.isMotor
import com.creativegrpcx.cutetownlife.core.sim.quarryPassPrice
import com.creativegrpcx.cutetownlife.core.sim.quarryTripMinutes
import com.creativegrpcx.cutetownlife.core.sim.ridden
import com.creativegrpcx.cutetownlife.core.sim.swingCost
import com.creativegrpcx.cutetownlife.core.sim.trafficMinutes
import com.creativegrpcx.cutetownlife.core.sim.vehicleSpec
import com.creativegrpcx.cutetownlife.core.sim.vehicleWorn
import com.creativegrpcx.cutetownlife.core.sim.wetToday
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.tripVehicleLine

/** An interactable's `use` for the jeep stop (in the village) and the exit (at the quarry): where the trips start. */
internal const val STOP = "stop"

/** An interactable's `use` for one of the open quarry's rock nodes; its `node` property numbers it from 0. */
internal const val ROCK = "rock"

/** An interactable's `use` for the mine cart by the quarry's exit: quarry storage. */
internal const val CART = "cart"

/** The Village Hall's desk where the quarry pass is sold (village-hall.tmj's Chief's desk). */
internal const val CHIEF_DESK = "chief-desk"

/** The quarry's map id, and where the player stands when the trip arrives. */
internal const val QUARRY_MAP = "quarry"
internal const val QUARRY_SPAWN = "arrive"

/** Where the player lands back in the village from the quarry (the stop's spawn). */
internal const val STOP_SPAWN = "stop-door"

/** The art the quarry's rocks and cart draw with until the atlas has them (D-1102: `Map/Rock node A`). */
internal const val ROCK_SPRITE = "quarry/rock"

/** The rock node [Interactable.rockNode] this map object is (0..9), or null. */
internal val Interactable.rockNode: Int? get() = if (kind == ROCK) properties["node"]?.toIntOrNull() else null

/** True when this rock was mined today: the first `nodesToday` rocks are the ones gone, as the engine counts them. */
internal fun Interactable.minedOut(player: Player): Boolean = rockNode?.let { it < player.mining.nodesToday } == true

/** The rocks still standing for [player] on [map] (D-1102: ten a day, back each morning), drawn as sprites. */
internal fun rockSprites(map: TiledMap, player: Player): List<MapSprite> = map.interactables
    .filter { it.kind == ROCK && !it.minedOut(player) }
    .map { MapSprite(-600 - (it.rockNode ?: 0), "rock", ROCK_SPRITE, it.rect) }

/** Which of the quarry's sheets is open (CTL-804). */
enum class QuarrySheet { Travel, Pass, Cart, Cave }

/** The effect strip a swing plays on the rock (D-602's pop stands in for D-1102's stone chips until the atlas has them). */
internal const val SWING_FX = "FX/Pop"

/** The two HUD chips while at the quarry (D-1102): "Rocks today 7 of 10" and "Carry 12 / 20 kg". */
data class QuarryChips(val rocks: String, val carry: String, val floor: String? = null)

/** The chips for [player], or null when they aren't at the quarry. Read from the engine's counts, never counted here. */
fun GameState.quarryChips(player: Player): QuarryChips? {
    if (!player.mining.atQuarry) return null
    val m = tunables.mining
    val left = (m.nodesPerDay - player.mining.nodesToday).coerceAtLeast(0)
    return QuarryChips(
        rocks = "Rocks today $left of ${m.nodesPerDay}",
        carry = "Carry ${kgOf(player.carriedGrams)} / ${tunables.carryGrams(player) / GRAMS} kg",
        floor = caveUi(player)?.chip,
    )
}

/** Whole kilos with a tenth when there is one: 12, 12.5. */
internal fun kgOf(grams: Long): String {
    val tenths = grams / (GRAMS / 10)
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}

private const val GRAMS = 1_000L

/**
 * The stop's context button (D-1102): **Travel** to the quarry, or Disabled with why: the quarry road isn't built, no
 * pass, hurt. At the quarry it is **Travel** back (always allowed: walking is free).
 */
fun GameState.stopVerb(player: Player): InReach {
    val blocked = when {
        player.mining.atQuarry -> null

        TownProject.QUARRY_ROAD !in projects -> Blocked(
            "No road",
            "The quarry road isn't built yet. It is a town project, and the Village Hall tells how it is going." +
                // CTL-933: how the road is going, when it is the project running.
                (projectBarLine()?.takeIf { townProject?.project == TownProject.QUARRY_ROAD }?.let { " $it." } ?: ""),
        )

        !player.mining.pass -> Blocked(
            "No pass",
            "You need a quarry pass: ${pesos(quarryPassPrice())}, at the Village Hall.",
        )

        player.mining.injured -> Blocked("Hurt", "You're hurt. Rest a day or see the healer before you mine again.")

        else -> null
    }
    return InReach(Verb.Travel, blocked = blocked)
}

/**
 * A rock node's context button (D-1102, D-603): **Break** with its time and stamina (the pickaxe's swing), or
 * Disabled: all of today's rocks are mined, hurt, too late, too tired.
 */
fun GameState.rockVerb(player: Player): InReach {
    val m = tunables.mining
    val cost = tunables.swingCost(0)
    val blocked = when {
        player.mining.injured -> Blocked("Hurt", "You're hurt: no mining until you've rested.")

        player.mining.nodesToday >= m.nodesPerDay ->
            Blocked("No rocks", "All ${m.nodesPerDay} rocks are mined today. New ones show up tomorrow.")

        player.clock.minutes + cost.minutes > Clock.DAY_LENGTH ->
            Blocked("Too late", "It's too late to mine. Head home.")

        cost.stamina > player.stamina ->
            Blocked("Too tired", "A swing takes ${cost.stamina} stamina, you have ${player.stamina}.")

        else -> null
    }
    return InReach(Verb.Break, blocked = blocked, cost = costLabel(cost))
}

/** The mine cart's context button: **Storage**, Disabled when the cart isn't at the quarry's end of a trip. */
fun GameState.cartVerb(player: Player): InReach = InReach(
    Verb.Cart,
    blocked = Blocked("Not here", "The mine cart is at the quarry.").takeIf {
        !player.mining.atQuarry
    },
)

/** The Village Hall desk's context button: **Permits** (the quarry pass). */
fun passDeskVerb(): InReach = InReach(Verb.Pass)

/**
 * The trip sheet (D-1102): going or [leaving], by **Jeep or tricycle** ([jeep]: fare and time) or **Walk** ([walk]);
 * the jeep is [canJeep] only while the cash covers the fare.
 */
data class TravelSheet(
    val leaving: Boolean,
    val jeep: String,
    val walk: String,
    val canJeep: Boolean,
    /**
     * The vehicle row (CTL-1001, CTL-1006): the ridden vehicle's, else the bicycle's: "Motorcycle · 15 min · ₱20 fuel",
     * "Bicycle · 60 min · free · worn"; null without either.
     */
    val vehicle: String? = null,
    /** The kind [vehicle] goes by (its button's name and Travel's `by`). */
    val vehicleKind: VehicleKind? = null,
) {
    /** The sheet's title. */
    val title: String get() = if (leaving) "Back to the village" else "To the quarry"
}

/** The trip sheet for [player]: the fare after inflation and the minutes, both from the tunables. */
fun GameState.travelSheet(player: Player): TravelSheet {
    val m = tunables.mining
    val fare = inflated(m.tripFare)
    return TravelSheet(
        leaving = player.mining.atQuarry,
        jeep = "Jeep or tricycle · ${pesos(fare)} · ${m.tripMinutes} min",
        walk = "Walk · free · ${m.walkMinutes} min",
        canJeep = player.cash >= fare,
        vehicle = tripVehicle(player)?.let { v ->
            val worn = tunables.vehicleWorn(v)
            // CTL-1022: a rain-slowed vehicle's minutes on a wet day.
            val ridden = if (worn) m.walkMinutes else tunables.quarryTripMinutes(v.kind, wetToday) ?: m.walkMinutes
            // CTL-1025: traffic slows a motor vehicle that isn't worn.
            val minutes = if (!worn && tunables.isMotor(v.kind)) trafficMinutes(ridden) else ridden
            val rain = !worn && wetToday && tunables.vehicleSpec(v.kind)?.rainSlowed == true
            tripVehicleLine(v.kind, minutes, fuelPrice(v.kind), worn, rain)
        },
        vehicleKind = tripVehicle(player)?.kind,
    )
}

/** The vehicle the trip sheet offers (CTL-1006): the one ridden, else the bicycle; null without either. */
private fun tripVehicle(player: Player): Vehicle? = player.ridden ?: player.vehicles[VehicleKind.BICYCLE]

/**
 * The quarry pass sheet (D-1102): the [price] and what it is, the [note] on being a side income, and **Buy** while
 * [canBuy] (not yet owned, cash covers it); [status] says why not, or that it is yours.
 */
data class PassSheet(val price: String, val note: String, val status: String?, val canBuy: Boolean)

/** The pass sheet for [player]. */
fun GameState.passSheet(player: Player): PassSheet {
    val price = quarryPassPrice()
    val status = when {
        player.mining.pass -> "Yours for good."
        player.cash < price -> "You need ${pesos(price)}; you have ${pesos(player.cash)}."
        TownProject.QUARRY_ROAD !in projects -> "The quarry road isn't built yet, but the pass is yours to buy."
        else -> null
    }
    return PassSheet(
        price = pesos(price),
        note = "Mining is a side income: it fits a Worker or a Farmer.",
        status = status,
        canBuy = !player.mining.pass && player.cash >= price,
    )
}

/**
 * Quarry storage at the mine cart (D-1102): what it [holds] (kg a good), the [carry] line, **Take** ([canTake]: some
 * of it fits what you can still carry) and **Deliver** ([deliver] says the price; [canDeliver] while the cash covers
 * it and the storage isn't empty).
 */
data class CartSheet(
    val holds: List<String>,
    val carry: String,
    val canTake: Boolean,
    val deliver: String,
    val canDeliver: Boolean,
)

/** The cart's sheet for [player]; delivery is ₱20 per 50 kg started and arrives to the bag at once (the engine's). */
fun GameState.cartSheet(player: Player): CartSheet {
    val storage = player.mining.storage
    val room = tunables.carryGrams(player) - player.carriedGrams
    val price = deliveryPrice(player)
    return CartSheet(
        holds = storage.map { (id, units) -> "${itemName(id)} · $units kg" }.ifEmpty { listOf("Nothing in storage.") },
        carry = "Carry ${kgOf(player.carriedGrams)} / ${tunables.carryGrams(player) / GRAMS} kg",
        canTake = storage.isNotEmpty() && room > 0,
        deliver = if (storage.isEmpty()) "Deliver" else "Deliver · ${pesos(price)}",
        canDeliver = storage.isNotEmpty() && player.cash >= price,
    )
}
