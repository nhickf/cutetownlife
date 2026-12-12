package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/** The kind of work a [RepairThing] needs (CTL-1018, the design doc's Trades: repairs, wiring and plumbing). */
@Serializable
enum class RepairTrade { WIRING, CARPENTRY, PLUMBING }

/**
 * Something a villager wants repaired (CTL-1018): a [RequestKind.REPAIR]'s [Request.itemId] is its [id] (data, not a
 * catalog item; core:ui names it). [trade] is the kind of work, [level] the Trades level it needs.
 */
@Serializable
data class RepairThing(val id: String, val trade: RepairTrade, val level: Int)

/** What villagers ask to have repaired (CTL-1018), in the order the roll picks from. */
val REPAIR_THINGS: List<RepairThing> = listOf(
    RepairThing("radio", RepairTrade.WIRING, 1),
    RepairThing("electric_fan", RepairTrade.WIRING, 1),
    RepairThing("door_hinge", RepairTrade.CARPENTRY, 1),
    RepairThing("water_pump", RepairTrade.PLUMBING, 2),
    RepairThing("roof_gutter", RepairTrade.CARPENTRY, 2),
    RepairThing("wiring", RepairTrade.WIRING, 3),
)

/** The [RepairThing] with [id], or null. */
fun repairThing(id: String): RepairThing? = REPAIR_THINGS.firstOrNull { it.id == id }

/**
 * The Trades level a REPAIR needs (CTL-1018, CTL-1021): its [RepairThing]'s, or for a player's vehicle
 * [RequestTunables.vehicleRepairMotorLevel] for a motor one ([isMotor]) and 1 for a bicycle or kariton.
 */
fun Tunables.repairLevel(request: Request): Int {
    val vehicle = vehicleOfRepair(request.itemId)
    return when {
        vehicle != null -> if (isMotor(vehicle)) requests.vehicleRepairMotorLevel else 1
        else -> repairThing(request.itemId)?.level ?: 1
    }
}

/** Salt for the repair requests' rolls inside the request stream (CTL-1018), so they never move another kind's. */
private const val REPAIR_STREAM = 0x0E9A_1018

/**
 * A repair's pay (CTL-1018): [pesos] (rolled in [RequestTunables.repairPayMin]..[RequestTunables.repairPayMax], whole
 * ₱10) plus [RequestTunables.repairPayPerLevel] for each Trades level [thing] needs past 1. Not inflated.
 */
fun Tunables.repairPay(thing: RepairThing, pesos: Long): Long = pesos + requests.repairPayPerLevel * (thing.level - 1)

/**
 * This morning's repair requests (CTL-1018), from their own stream inside [requestSeed], only while some human in the
 * world [isTradesCertified]: one at [RequestTunables.repairChancePercent], plus [RequestTunables.repairAfterLandfall]
 * the morning after a typhoon or super typhoon landed ([typhoonLanded]); at most one REPAIR a [RepairThing] on the board,
 * up to [RequestTunables.maxOpen]. Each: a present villager, a free thing, a place of [RIDE_PLACES], [repairPay], due in
 * [RequestTunables.repairDueDaysMin]..[RequestTunables.repairDueDaysMax] days (the posting day counted).
 */
internal fun GameState.withRepairRequestsRolled(typhoonLanded: Boolean): GameState {
    if (players.none { it.human && it.isTradesCertified }) return this
    val t = tunables.requests
    val random = SeededRandom(mix(requestSeed(date), REPAIR_STREAM))
    val rolled = (if (random.nextInt(0, 100) < t.repairChancePercent) 1 else 0) +
        if (typhoonLanded) t.repairAfterLandfall else 0
    val onBoard = requests.filter { it.kind == RequestKind.REPAIR }.map { it.itemId }.toSet()
    val free = REPAIR_THINGS.filter { it.id !in onBoard }.toMutableList()
    val count = minOf(rolled, free.size, (t.maxOpen - requests.size).coerceAtLeast(0))
    if (count <= 0) return this
    val villagers = Villagers.ALL.filter { it.present }
    val posted = List(count) { i ->
        val thing = free.removeAt(random.nextInt(0, free.size))
        val requester = villagers[random.nextInt(0, villagers.size)].id
        val place = RIDE_PLACES[random.nextInt(0, RIDE_PLACES.size)]
        val pesos = random.nextInt((t.repairPayMin / 10).toInt(), (t.repairPayMax / 10).toInt() + 1) * 10L
        val days = random.nextInt(t.repairDueDaysMin, t.repairDueDaysMax + 1)
        Request(
            id = nextRequestId + i,
            kind = RequestKind.REPAIR,
            requester = requester,
            itemId = thing.id,
            count = 0,
            pay = tunables.repairPay(thing, pesos),
            postedOn = date.day,
            dueDay = date.day + days - 1,
            place = place,
        )
    }
    return copy(requests = requests + posted, nextRequestId = nextRequestId + count)
}

/**
 * Why [player] can't finish the repair [request] at [spot] now (CTL-1018), or null when they can. In order:
 * [Rejection.NotCertified], [Rejection.SkillTooLow] (the thing's Trades level), [Rejection.NotHere] (its place),
 * [Rejection.NotEnoughGoods] (1 spare part), [Rejection.TooTired] (Refreshed counted), [Rejection.TooLate] past 02:00.
 */
fun Tunables.repairRefusal(player: Player, request: Request, spot: String?): Rejection? {
    val level = repairLevel(request)
    val parts = player.inventory.count(ItemIds.SPARE_PARTS)
    val stamina = boostedStamina(player, requests.repairStamina)
    val endsAt = player.clock.minutes + requests.repairMinutes
    return when {
        !player.isTradesCertified -> Rejection.NotCertified
        player.level(Skill.TRADES) < level -> Rejection.SkillTooLow(Skill.TRADES, level)
        spot != request.place -> Rejection.NotHere(request.place.orEmpty())
        parts < 1 -> Rejection.NotEnoughGoods(ItemIds.SPARE_PARTS, parts)
        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)
        endsAt > Clock.DAY_LENGTH -> Rejection.TooLate(endsAt)
        else -> null
    }
}

/**
 * [Action.FinishRequest] of a REPAIR (CTL-1018) at its place ([repairRefusal]): one spare part taken (oldest first),
 * [RequestTunables.repairMinutes] and [RequestTunables.repairStamina], the BRING's pay, points and reputation
 * ([rewarded]), [RequestTunables.repairXp] Trades XP (plain). The request leaves the board.
 */
internal fun GameState.finishRepair(actor: String, request: Request, spot: String?): Outcome {
    val t = tunables
    t.repairRefusal(player(actor), request, spot)?.let { return reject(it) }
    val left = copy(requests = requests.filter { it.id != request.id })
    return left.spend(Cost(t.requests.repairMinutes, t.requests.repairStamina), actor) { player ->
        player.copy(inventory = player.inventory.take(ItemIds.SPARE_PARTS, 1).first)
            .rewarded(t, request)
            .gainPlainXp(Skill.TRADES, t.requests.repairXp)
    }
}
