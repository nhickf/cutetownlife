package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog

/** A haul's from place at the quarry (CTL-1014): [Request.place] and the [Action.PickUpHaul] spot there. */
const val HAUL_QUARRY = "quarry"

/** Where a haul goes (CTL-1014): the village `places` names the tricycle's passengers ride to ([RIDE_PLACES]). */
val HAUL_TO: List<String> = RIDE_PLACES

/** Where a haul waits (CTL-1014): a village place of [HAUL_TO], or the quarry ([HAUL_QUARRY]). */
val HAUL_FROM: List<String> = HAUL_TO + HAUL_QUARRY

/** Salt for the hauls' rolls inside the request stream (CTL-1014), so they never move a FIX's, FIND's or BRING's. */
private const val HAUL_STREAM = 0x0A11_1014

/**
 * A haul's pay (CTL-1014): [kg] × [RequestTunables.haulCentavosPerKg] (from the quarry
 * [RequestTunables.haulAreaCentavosPerKg]), rounded half up to ₱10, at least [RequestTunables.haulMinPesos].
 * Not inflated (as a BRING's or a FIX's pay).
 */
fun Tunables.haulPay(from: String, kg: Long): Long {
    val t = requests
    val centavos = if (from == HAUL_QUARRY) t.haulAreaCentavosPerKg else t.haulCentavosPerKg
    return maxOf(roundDiv(kg * centavos, 1_000) * 10, t.haulMinPesos)
}

/**
 * This morning's haul (CTL-1014, D-1503), from its own stream inside [requestSeed]: at
 * [RequestTunables.haulChancePercent], while no HAUL is on the board and [RequestTunables.maxOpen] leaves room, one
 * HAUL: a present villager, a good by the kg the wholesale market trades, [RequestTunables.haulKgMin]..
 * [RequestTunables.haulKgMax] kg in 10s, a from place of [HAUL_FROM] and another place of [HAUL_TO], [haulPay], due in
 * [RequestTunables.haulDueDaysMin]..[RequestTunables.haulDueDaysMax] days (the posting day counted).
 */
internal fun GameState.withHaulRequestRolled(): GameState {
    val t = tunables.requests
    if (requests.any { it.kind == RequestKind.HAUL } || requests.size >= t.maxOpen) return this
    val random = SeededRandom(mix(requestSeed(date), HAUL_STREAM))
    if (random.nextInt(0, 100) >= t.haulChancePercent) return this
    val villagers = Villagers.ALL.filter { it.present }
    val requester = villagers[random.nextInt(0, villagers.size)].id
    val goods = Wholesale.goods(tunables).filter { Catalog.item(it).unit == ItemUnit.KG }.sorted()
    val itemId = goods[random.nextInt(0, goods.size)]
    val kg = random.nextInt(t.haulKgMin / 10, t.haulKgMax / 10 + 1) * 10L
    val from = HAUL_FROM[random.nextInt(0, HAUL_FROM.size)]
    val destinations = HAUL_TO.filter { it != from }
    val to = destinations[random.nextInt(0, destinations.size)]
    val days = random.nextInt(t.haulDueDaysMin, t.haulDueDaysMax + 1)
    val request = Request(
        id = nextRequestId,
        kind = RequestKind.HAUL,
        requester = requester,
        itemId = itemId,
        count = kg,
        pay = tunables.haulPay(from, kg),
        postedOn = date.day,
        dueDay = date.day + days - 1,
        place = from,
        to = to,
    )
    return copy(requests = requests + request, nextRequestId = nextRequestId + 1)
}

/** True when [player] stands at the haul place [place] by the screen's [spot]: the quarry's only while at the quarry. */
private fun atHaulPlace(player: Player, place: String, spot: String?): Boolean =
    spot == place && player.mining.atQuarry == (place == HAUL_QUARRY)

/**
 * Why [player] can't carry the haul [request] now (CTL-1014): [Rejection.NotRiding] on foot,
 * [Rejection.CargoTooSmall] when the ridden vehicle's [VehicleSpec.cargoKg] holds less than its kg; else null.
 */
fun Tunables.haulCargoRefusal(player: Player, request: Request): Rejection? {
    val kind = player.ridden?.kind ?: return Rejection.NotRiding
    val cargo = vehicleSpec(kind)?.cargoKg ?: 0
    return if (cargo < request.count) Rejection.CargoTooSmall(request.count, cargo) else null
}

/**
 * Why [player] can't load the haul [request] at [spot] now (CTL-1014), or null: [Rejection.NotAHaul],
 * [Rejection.HaulLoaded], [Rejection.NotHere] (the from place; at the quarry only while there), then
 * [haulCargoRefusal], then [Rejection.TooLate].
 */
fun Tunables.pickUpRefusal(player: Player, request: Request, spot: String?): Rejection? {
    val from = request.place.orEmpty()
    val endsAt = player.clock.minutes + requests.haulLoadMinutes
    return when {
        request.kind != RequestKind.HAUL -> Rejection.NotAHaul(request.id)
        request.pickedUp -> Rejection.HaulLoaded(request.id)
        !atHaulPlace(player, from, spot) -> Rejection.NotHere(from)
        else -> haulCargoRefusal(player, request) ?: Rejection.TooLate(endsAt).takeIf { endsAt > Clock.DAY_LENGTH }
    }
}

/**
 * The minutes a haul's delivery takes on [player]'s ridden vehicle (CTL-1014): half its [VehicleSpec.minutesAcross]
 * (half of [VehicleTunables.footCrossMinutes] while it is worn, as a worn vehicle goes at walking pace), at least 1.
 * 0 on foot. A pick-up at the quarry came by today's [Action.GoToQuarry] trip, so nothing more is added for it.
 */
fun Tunables.haulMinutes(player: Player): Int {
    val vehicle = player.ridden ?: return 0
    val v = government.town.vehicles
    val across = if (vehicleWorn(vehicle)) v.footCrossMinutes else vehicleSpec(vehicle.kind)?.minutesAcross ?: 0
    return maxOf(1, across / 2)
}

/**
 * A haul's delivery minutes today (CTL-1025): [haulMinutes], × the traffic ([trafficMinutes]) on a motor vehicle that
 * isn't worn; a bicycle, a kariton or a worn vehicle (walking pace) goes around it.
 */
fun GameState.haulTripMinutes(player: Player): Int {
    val minutes = tunables.haulMinutes(player)
    val vehicle = player.ridden ?: return minutes
    return if (tunables.isMotor(vehicle.kind) && !tunables.vehicleWorn(vehicle)) trafficMinutes(minutes) else minutes
}

/** [Tunables.deliverRefusal] at today's [haulTripMinutes] (CTL-1025). */
fun GameState.deliverRefusal(player: Player, request: Request, spot: String?): Rejection? =
    tunables.deliverRefusal(player, request, spot, haulTripMinutes(player))

/**
 * Why [player] can't deliver the haul [request] at [spot] now (CTL-1014), or null: [Rejection.HaulNotLoaded],
 * [Rejection.NotHere] (its [Request.to]; never from the quarry), [haulCargoRefusal], [Rejection.TooLate].
 */
fun Tunables.deliverRefusal(
    player: Player,
    request: Request,
    spot: String?,
    minutes: Int = haulMinutes(player),
): Rejection? {
    val to = request.to.orEmpty()
    val endsAt = player.clock.minutes + minutes
    return when {
        !request.pickedUp -> Rejection.HaulNotLoaded(request.id)
        !atHaulPlace(player, to, spot) -> Rejection.NotHere(to)
        else -> haulCargoRefusal(player, request) ?: Rejection.TooLate(endsAt).takeIf { endsAt > Clock.DAY_LENGTH }
    }
}

/**
 * [Action.PickUpHaul] (CTL-1014): [actor]'s haul is loaded on the vehicle they ride ([Request.pickedUp]); the goods
 * never enter the bag. [RequestTunables.haulLoadMinutes], no stamina.
 */
internal fun GameState.pickUpHaul(actor: String, requestId: Int, spot: String?): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    if (request.takenBy != actor) return reject(Rejection.NotYourRequest(requestId))
    tunables.pickUpRefusal(player(actor), request, spot)?.let { return reject(it) }
    val loaded = copy(requests = requests.map { if (it.id == requestId) it.copy(pickedUp = true) else it })
    return loaded.spend(Cost(tunables.requests.haulLoadMinutes, 0), actor)
}

/**
 * [Action.FinishRequest] for a HAUL (CTL-1014): delivered at its [Request.to] riding a vehicle that holds it, in
 * [haulMinutes], no stamina; the BRING's pay, points and reputation, and [RequestTunables.haulXp] Labor XP (the
 * core-skill bonus via [gainBonusXp]).
 */
internal fun GameState.finishHaul(actor: String, request: Request, spot: String?): Outcome {
    val t = tunables
    val player = player(actor)
    deliverRefusal(player, request, spot)?.let { return reject(it) }
    val minutes = haulTripMinutes(player)
    val left = copy(requests = requests.filter { it.id != request.id })
    return left.spend(Cost(minutes, 0), actor) {
        it.rewarded(t, request).gainBonusXp(t, Skill.LABOR, t.requests.haulXp)
    }
}
