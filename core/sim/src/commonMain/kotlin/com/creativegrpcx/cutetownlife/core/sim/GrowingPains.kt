package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * Growing pains at City level (CTL-1024, D-1504, the design doc's Town levels): success brings problems for the elected
 * government to manage. They act only while [GameState.painsActive]: the settlement is a [TownLevel.CITY] and [enabled]
 * (the host's switch, [Action.SetGrowingPains]). Rising costs ([risingCostsPercent]) come with CTL-1024; traffic
 * ([trafficThreshold], [trafficPercent], [franchiseCap]) with CTL-1025; pollution and the clean-up drive (the rest) with
 * CTL-1026. Numbers: DECISIONS 2026-12-12, sprint 29.
 */
@Serializable
data class GrowingPainsTunables(
    /** The host's switch: growing pains on (the default) or off. */
    val enabled: Boolean = true,
    /** Rents and the land tax's property value while costs rise (until affordable housing is built). */
    val risingCostsPercent: Int = 115,
    /** Traffic (CTL-1025): this many motor vehicles in the world bring it. */
    val trafficThreshold: Int = 4,
    /** Traffic (CTL-1025): trips take this percent of their minutes. */
    val trafficPercent: Int = 125,
    /** Pollution (CTL-1026): the kg mined by every player over [pollutionDays] that bring it. */
    val pollutionKg: Long = 2_000,
    val pollutionDays: Int = 28,
    /** Pollution (CTL-1026): the pond's and the river's bite chance falls by this many points. */
    val pollutionBitePercent: Int = 10,
    /** Pollution (CTL-1026): a cold's chance rises by this many points. */
    val pollutionSickPercent: Int = 2,
    /** The clean-up drive (CTL-1026): players who join it, the days it clears pollution for, and a turn's costs. */
    val cleanUpJoins: Int = 5,
    val cleanUpDays: Int = 28,
    val cleanUpMinutes: Int = 60,
    val cleanUpStamina: Int = 10,
    val cleanUpXp: Int = 20,
    /** The clean-up drive (CTL-1026): a turn starts from [cleanUpOpens] and ends by [cleanUpCloses]. */
    val cleanUpOpens: Clock = Clock.at(6, 0),
    val cleanUpCloses: Clock = Clock.at(17, 0),
    /** Pollution (CTL-1026): this many legacy projects built ("new businesses") pollute while the quota is off. */
    val pollutionLegacyProjects: Int = 2,
    /** The council's quarry quota (CTL-1026): each player's kg a day at the quarry. */
    val quarryQuotaKg: Int = 60,
    /** The council's franchise cap (CTL-1025): franchises (tricycle and jeepney route) in the world. */
    val franchiseCap: Int = 3,
    /** Traffic (CTL-1025): the nights it runs before the AI Chief puts the franchise cap to a council with a player. */
    val trafficCapNights: Int = 7,
)

/** A growing pain (CTL-1024); [key] is its word in the [NoticeKind.GROWING_PAIN] notice. */
@Serializable
enum class GrowingPain(val key: String) {
    COSTS("costs"),
    TRAFFIC("traffic"),
    POLLUTION("pollution"),
}

/**
 * Tonight's growing pains (CTL-1024, [NightSummary.pains]): which run from the morning, and which [started] or [ended]
 * tonight. Written in [NightStep.TOWN_PROJECT], after the town level and the projects.
 */
@Serializable
data class PainsNight(
    val risingCosts: Boolean = false,
    val traffic: Boolean = false,
    val polluted: Boolean = false,
    val started: List<GrowingPain> = emptyList(),
    val ended: List<GrowingPain> = emptyList(),
)

/** True when growing pains act (CTL-1024): a City with the switch on. */
fun GameState.painsActive(): Boolean = townLevel == TownLevel.CITY && tunables.government.town.pains.enabled

/** True while costs rise (CTL-1024): [painsActive] and affordable housing not built. */
fun GameState.risingCosts(): Boolean = painsActive() && !buildingOpen(TownProject.AFFORDABLE_HOUSING)

/**
 * [pesos] × [GrowingPainsTunables.risingCostsPercent], rounded half up, while [risingCosts]; else [pesos] (CTL-1024).
 * Applied after the council's rate and before inflation.
 */
fun GameState.risenCost(pesos: Long): Long =
    if (risingCosts()) roundDiv(pesos * tunables.government.town.pains.risingCostsPercent, 100) else pesos

/**
 * Traffic's count (CTL-1025): tricycle franchises and jeepney route franchises held, and the motor vehicles players own
 * ([isMotor]: at hand, a spare of the fleet, or leased from another player; not one leased from Raf, nor one on order).
 * A tricycle leased to another player counts once, with the lessee.
 */
fun GameState.trafficCount(): Int = players.sumOf { p ->
    (if (p.franchise != null) 1 else 0) +
        (if (p.routeFranchise != null) 1 else 0) +
        p.vehicles.values.count { !it.fromShop && tunables.isMotor(it.kind) } +
        p.fleet.count { tunables.isMotor(it.kind) }
}

/**
 * True when traffic would run without the council's cap (CTL-1025): [painsActive], the new terminal not built and
 * [trafficCount] at least [GrowingPainsTunables.trafficThreshold].
 */
fun GameState.trafficWithoutCap(): Boolean = painsActive() &&
    !buildingOpen(TownProject.NEW_TERMINAL) &&
    trafficCount() >= tunables.government.town.pains.trafficThreshold

/** True while traffic runs (CTL-1025): [trafficWithoutCap] and no franchise cap ([GameState.franchiseCap]). */
fun GameState.traffic(): Boolean = !franchiseCap && trafficWithoutCap()

/**
 * [minutes] of a motor trip today (CTL-1025): × [GrowingPainsTunables.trafficPercent] rounded up while [traffic], else
 * unchanged. Walking, bicycles and karitons go around it: callers pass only motor vehicles' minutes.
 */
fun GameState.trafficMinutes(minutes: Int): Int =
    if (traffic()) (minutes * tunables.government.town.pains.trafficPercent + 99) / 100 else minutes

/** A tricycle ride's minutes today (CTL-1025): [TransportTunables.rideMinutes], slowed by [traffic]. */
fun GameState.rideMinutes(): Int = trafficMinutes(tunables.transport.rideMinutes)

/** A jeepney round trip's minutes today (CTL-1025): [JeepneyTunables.jeepneyTripMinutes], slowed by [traffic]. */
fun GameState.jeepneyTripMinutes(): Int = trafficMinutes(tunables.jeepney.jeepneyTripMinutes)

/** True when the franchise cap refuses a new franchise (CTL-1025): it is on, pains act, and the franchises are full. */
fun GameState.franchisesCapped(): Boolean = franchiseCap &&
    painsActive() &&
    players.sumOf { (if (it.franchise != null) 1 else 0) + (if (it.routeFranchise != null) 1 else 0) } >=
    tunables.government.town.pains.franchiseCap

/** The growing pains running now (CTL-1024; traffic with CTL-1025, pollution with CTL-1026). */
fun GameState.painsNow(): Set<GrowingPain> = buildSet {
    if (risingCosts()) add(GrowingPain.COSTS)
    if (traffic()) add(GrowingPain.TRAFFIC)
    if (polluted()) add(GrowingPain.POLLUTION)
}

/** Where the clean-up drive meets (CTL-1026): the village `places` name of the river. */
const val CLEAN_UP_PLACE = "River"

/** A turn at the clean-up drive (CTL-1026, [GameState.cleanUpJoins]): [playerId] joined on [day] ([GameDate.day]). */
@Serializable
data class CleanUpJoin(val playerId: String, val day: Int)

/** The kg mined by every player over the last [GrowingPainsTunables.pollutionDays] days (CTL-1026). */
fun GameState.minedKgTotal(): Long = minedKg.sum()

/** True while the clean-up drive holds pollution off (CTL-1026): until [GameState.cleanUntil]. */
fun GameState.cleanHolding(): Boolean = cleanUntil?.let { date.day < it } == true

/**
 * True when pollution would run without a clean-up holding it off (CTL-1026): [painsActive], the waste facility not
 * built, and either [minedKgTotal] at least [GrowingPainsTunables.pollutionKg], or the quarry quota off with at least
 * [GrowingPainsTunables.pollutionLegacyProjects] legacy projects built (the new businesses).
 */
fun GameState.pollutionWithoutCleanUp(): Boolean {
    if (!painsActive() || buildingOpen(TownProject.WASTE_FACILITY)) return false
    val pains = tunables.government.town.pains
    return minedKgTotal() >= pains.pollutionKg ||
        (!quarryQuota && legacyProjectsBuilt() >= pains.pollutionLegacyProjects)
}

/**
 * True while the river is polluted (CTL-1026): [pollutionWithoutCleanUp] and no clean-up drive holding it off. The pond
 * and the river bite less and keep their rare fish ([pollutedWater]); humans catch colds more ([incidentsNight]).
 */
fun GameState.polluted(): Boolean = !cleanHolding() && pollutionWithoutCleanUp()

/**
 * Today's kg mined join [GameState.minedKg] (CTL-1026, at night before the growing pains): every player's
 * [MiningGear.minedGramsToday], rounded half up to kg; the oldest days past [GrowingPainsTunables.pollutionDays] go.
 */
internal fun GameState.withMinedKgLogged(): GameState {
    val today = roundDiv(players.sumOf { it.mining.minedGramsToday }, GRAMS_PER_KG)
    val days = tunables.government.town.pains.pollutionDays
    return copy(minedKg = (minedKg + today).takeLast(days))
}

/** This season's turns at the clean-up drive (CTL-1026): [GameState.cleanUpJoins] from the season's first day. */
fun GameState.cleanUpJoinsThisSeason(): List<CleanUpJoin> {
    val seasonStart = date.day - date.dayOfSeason + 1
    return cleanUpJoins.filter { it.day >= seasonStart }
}

/**
 * Why [player] can't join the clean-up drive at [place] now (CTL-1026, [Action.JoinCleanUp]), or null, in order: not
 * [polluted] ([Rejection.NotPolluted]), not at the river or at the quarry ([Rejection.NotHere]), joined today
 * ([Rejection.CleanedToday]), outside [GrowingPainsTunables.cleanUpOpens]..[GrowingPainsTunables.cleanUpCloses]
 * ([Rejection.CleanUpClosed]), too tired ([Rejection.TooTired]).
 */
fun GameState.cleanUpRefusal(player: Player, place: String?): Rejection? {
    val pains = tunables.government.town.pains
    val stamina = tunables.boostedStamina(player, pains.cleanUpStamina)
    val endsAt = player.clock.minutes + pains.cleanUpMinutes
    return when {
        !polluted() -> Rejection.NotPolluted

        place != CLEAN_UP_PLACE || player.mining.atQuarry -> Rejection.NotHere(CLEAN_UP_PLACE)

        cleanUpJoins.any { it.playerId == player.id && it.day == date.day } -> Rejection.CleanedToday

        player.clock < pains.cleanUpOpens || endsAt > pains.cleanUpCloses.minutes ->
            Rejection.CleanUpClosed(pains.cleanUpOpens, pains.cleanUpCloses)

        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)

        else -> null
    }
}

/**
 * [Action.JoinCleanUp] (CTL-1026): a turn at the river ([cleanUpRefusal]): [GrowingPainsTunables.cleanUpMinutes] and
 * [GrowingPainsTunables.cleanUpStamina], [GrowingPainsTunables.cleanUpXp] Public Service XP ([gainBonusXp]) and +1
 * reputation. The season's [GrowingPainsTunables.cleanUpJoins]-th turn cleans the river: [GameState.cleanUntil] =
 * tonight + [GrowingPainsTunables.cleanUpDays], so pollution ends now and doesn't come back before then; the turns reset.
 */
internal fun GameState.joinCleanUp(actor: String, place: String): Outcome {
    cleanUpRefusal(player(actor), place)?.let { return reject(it) }
    val pains = tunables.government.town.pains
    val joins = cleanUpJoinsThisSeason() + CleanUpJoin(actor, date.day)
    val cleaned = joins.size >= pains.cleanUpJoins
    val joined = copy(
        cleanUpJoins = if (cleaned) emptyList() else joins,
        cleanUntil = if (cleaned) date.day + pains.cleanUpDays else cleanUntil,
    )
    return joined.spend(Cost(pains.cleanUpMinutes, pains.cleanUpStamina), actor) {
        it.gainBonusXp(tunables, Skill.PUBLIC_SERVICE, pains.cleanUpXp.toLong()).copy(reputation = it.reputation + 1)
    }
}

/**
 * Why [player] can't mine now under the council's quarry quota (CTL-1026), or null: while [GameState.quarryQuota] and
 * [painsActive], once [MiningGear.minedGramsToday] reaches [GrowingPainsTunables.quarryQuotaKg] (the find that crosses
 * it lands whole).
 */
fun GameState.quotaRefusal(player: Player): Rejection? {
    if (!quarryQuota || !painsActive()) return null
    val kg = tunables.government.town.pains.quarryQuotaKg
    return if (player.mining.minedGramsToday >= kg * GRAMS_PER_KG) Rejection.QuotaReached(kg) else null
}

/**
 * Tonight's growing pains (CTL-1024): what runs now against [GameState.painsRunning] (what ran after last night), so a
 * pain starts or ends once; the state keeps the new set. Null when none runs, starts or ends.
 */
internal fun GameState.painsOvernight(): Pair<GameState, PainsNight?> {
    val now = painsNow()
    val started = GrowingPain.entries.filter { it in now && it !in painsRunning }
    val ended = GrowingPain.entries.filter { it !in now && it in painsRunning }
    val since = if (GrowingPain.TRAFFIC in now) trafficSince ?: date.day else null
    val state = if (now == painsRunning &&
        since == trafficSince
    ) {
        this
    } else {
        copy(painsRunning = now, trafficSince = since)
    }
    if (now.isEmpty() && started.isEmpty() && ended.isEmpty()) return state to null
    return state to PainsNight(
        risingCosts = GrowingPain.COSTS in now,
        traffic = GrowingPain.TRAFFIC in now,
        polluted = GrowingPain.POLLUTION in now,
        started = started,
        ended = ended,
    )
}

/**
 * The AI Chief puts the franchise cap to the council (CTL-1025) once traffic has run
 * [GrowingPainsTunables.trafficCapNights] nights, with a player on the council (as it asks for projects, CTL-938) and no
 * proposal open; the council votes tomorrow night. Else [this] (it asks again on a later night).
 */
internal fun GameState.aiChiefCapProposal(): GameState {
    val since = trafficSince ?: return this
    val chief = offices.chief as? Holder.Villager ?: return this
    if (proposal != null || offices.council.none { it is Holder.Player } || !traffic()) return this
    if (date.day - since < tunables.government.town.pains.trafficCapNights) return this
    val open = Proposal(nextProposalId, Change.CapFranchises(on = true), by = chief.id, day = date.day + 1)
    return copy(proposal = open, nextProposalId = nextProposalId + 1)
}

/**
 * Why [actor] can't switch growing pains (CTL-1024, [Action.SetGrowingPains]), or null: humans only, and on a server
 * (a [GameState.hostDeviceId] set) the host's player only.
 */
fun GameState.setGrowingPainsRefusal(actor: String): Rejection? = when {
    players.none { it.id == actor } -> Rejection.UnknownPlayer(actor)
    !player(actor).human -> Rejection.HumansOnly
    hostDeviceId != null && !isHost(actor) -> Rejection.NotHost
    else -> null
}

/** [Action.SetGrowingPains]: the world's [GrowingPainsTunables.enabled], no clock (CTL-1024). */
internal fun GameState.setGrowingPains(actor: String, on: Boolean): Outcome {
    setGrowingPainsRefusal(actor)?.let { return reject(it) }
    val g = tunables.government
    val pains = g.town.pains.copy(enabled = on)
    return Outcome(copy(tunables = tunables.copy(government = g.copy(town = g.town.copy(pains = pains)))))
}

private const val GRAMS_PER_KG = 1_000L
