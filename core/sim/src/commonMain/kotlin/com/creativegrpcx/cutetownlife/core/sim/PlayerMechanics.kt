package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds

/** The [Request.itemId] of a player's [kind] of vehicle asked for repair (CTL-1021): "vehicle:<KIND>". */
fun vehicleRepairId(kind: VehicleKind): String = "$VEHICLE_REPAIR_PREFIX${kind.name}"

/** The vehicle kind a REPAIR's [itemId] names (CTL-1021), or null for a villager's [RepairThing]. */
fun vehicleOfRepair(itemId: String): VehicleKind? = if (itemId.startsWith(VEHICLE_REPAIR_PREFIX)) {
    VehicleKind.entries.firstOrNull { it.name == itemId.removePrefix(VEHICLE_REPAIR_PREFIX) }
} else {
    null
}

private const val VEHICLE_REPAIR_PREFIX = "vehicle:"

/** The open request [playerId] posted for their [kind] of vehicle (CTL-1021), or null. */
fun GameState.mechanicAsked(playerId: String, kind: VehicleKind): Request? =
    requests.firstOrNull { it.fromPlayer == playerId && it.itemId == vehicleRepairId(kind) }

/** True when a human other than [playerId] holds the Trades certificate (CTL-1021): someone could fix it. */
fun GameState.hasOtherMechanic(playerId: String): Boolean =
    players.any { it.id != playerId && it.human && it.isTradesCertified }

/**
 * What a player mechanic is paid for [kind] (CTL-1021): the call-out's [mechanicPrice] less the parts (inflated), which
 * the mechanic brings as a spare part. ₱250 before inflation for every kind.
 */
fun GameState.playerMechanicPay(kind: VehicleKind): Long =
    mechanicPrice(kind) - inflated(tunables.vehiclePartsPesos(kind))

/**
 * Why [Action.AskForMechanic] of [kind] would be refused for [playerId], or null (CTL-1021): [Rejection.NoVehicle],
 * [Rejection.NotBroken], [Rejection.MechanicAsked] (one on the board already), [Rejection.NoMechanic] (no other human is
 * Trades-certified).
 */
fun GameState.askForMechanicRefusal(playerId: String, kind: VehicleKind): Rejection? {
    val vehicle = player(playerId).vehicles[kind]
    return when {
        vehicle == null -> Rejection.NoVehicle
        !vehicle.broken -> Rejection.NotBroken(kind)
        mechanicAsked(playerId, kind) != null -> Rejection.MechanicAsked(kind)
        !hasOtherMechanic(playerId) -> Rejection.NoMechanic
        else -> null
    }
}

/**
 * [Action.AskForMechanic] (CTL-1021): a REPAIR request on the board, open to anyone but the owner ([Rejection.OwnRequest]):
 * [Request.fromPlayer] and [Request.requester] the owner, [vehicleRepairId], at the jeep stop ([TERMINAL_PLACE]: the
 * vehicle is pushed there), [playerMechanicPay], due in [RequestTunables.vehicleRepairDueDays] days (today counted). No
 * clock, stamina or money now. The request comes down when the owner repairs the vehicle another way ([mechanicAskDown]).
 */
internal fun GameState.askForMechanic(actor: String, kind: VehicleKind): Outcome {
    askForMechanicRefusal(actor, kind)?.let { return reject(it) }
    val request = Request(
        id = nextRequestId,
        kind = RequestKind.REPAIR,
        requester = actor,
        itemId = vehicleRepairId(kind),
        count = 0,
        pay = playerMechanicPay(kind),
        postedOn = date.day,
        dueDay = date.day + tunables.requests.vehicleRepairDueDays - 1,
        place = TERMINAL_PLACE,
        fromPlayer = actor,
    )
    return Outcome(copy(requests = requests + request, nextRequestId = nextRequestId + 1))
}

/**
 * After [actor]'s own repair of [kind] ([Action.RepairVehicle], [Action.CallMechanic]) was accepted, their request for a
 * player mechanic comes down (CTL-1021); a refused outcome stays as it is.
 */
internal fun Outcome.mechanicAskDown(actor: String, kind: VehicleKind): Outcome {
    if (rejection != null) return this
    val asked = state.mechanicAsked(actor, kind) ?: return this
    return copy(state = state.copy(requests = state.requests.filter { it.id != asked.id }))
}

/**
 * [Action.FinishRequest] of a player's vehicle (CTL-1021) at the jeep stop ([repairRefusal]: certified, Trades
 * [repairLevel], at [TERMINAL_PLACE], a spare part, stamina, time): [Rejection.RequestGone] when the owner's vehicle
 * isn't broken any more. The mechanic spends [RequestTunables.repairMinutes] and [RequestTunables.repairStamina] and one
 * spare part, earns [Request.pay] ([MoneyFlow.PLAYER_TO_PLAYER]) and [RequestTunables.repairXp] Trades XP (plain); the
 * owner pays it at once ([MoneyFlow.BOARD_PURCHASES]; debt when short), the vehicle is back to 100 and not broken, and
 * the owner gets [NoticeKind.VEHICLE_FIXED].
 */
internal fun GameState.finishVehicleRepair(actor: String, request: Request, spot: String?): Outcome {
    val ownerId = request.fromPlayer ?: return reject(Rejection.RequestGone(request.id))
    val kind = vehicleOfRepair(request.itemId) ?: return reject(Rejection.RequestGone(request.id))
    val owner = players.firstOrNull { it.id == ownerId } ?: return reject(Rejection.RequestGone(request.id))
    val vehicle = owner.vehicles[kind]
    if (vehicle == null || !vehicle.broken) return reject(Rejection.RequestGone(request.id))
    val t = tunables
    t.repairRefusal(player(actor), request, spot)?.let { return reject(it) }
    val left = copy(requests = requests.filter { it.id != request.id })
    val outcome = left.spend(Cost(t.requests.repairMinutes, t.requests.repairStamina), actor) { player ->
        player.copy(inventory = player.inventory.take(ItemIds.SPARE_PARTS, 1).first)
            .earn(request.pay)
            .flow(MoneyFlow.PLAYER_TO_PLAYER, request.pay)
            .gainPlainXp(Skill.TRADES, t.requests.repairXp)
    }
    if (outcome.rejection != null) return outcome
    val notice = Notice(
        day = date.day,
        from = NoticeFrom.VILLAGE_HALL,
        kind = NoticeKind.VEHICLE_FIXED,
        args = listOf(kind.name, actor, request.pay.toString()),
    )
    val fixed = outcome.state.updatePlayer(ownerId) {
        it.charge(request.pay, unpaidRent = false)
            .flow(MoneyFlow.BOARD_PURCHASES, -request.pay)
            .copy(
                vehicles = it.vehicles + (kind to vehicle.copy(condition = 100, broken = false)),
                inbox = (it.inbox + notice).takeLast(MAX_NOTICES_KEPT),
            )
    }
    return outcome.copy(state = fixed)
}
