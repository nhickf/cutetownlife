package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/** Where a wedding is held (CTL-902, D-1303): no chapel on the map yet, so the plaza stands in, or the Village Hall. */
@Serializable
enum class WeddingPlace {
    /** The plaza: the chapel's stand-in, as Sunday's gathering. */
    PLAZA,

    /** The Village Hall. */
    VILLAGE_HALL,
}

/**
 * A player's spouse (CTL-902, [Player.spouse]): the villager [villagerId] they married on [since] with a [ring] of that
 * tier; [movedIn] from the morning after the wedding (the spouse's plant in the furniture box, the player's bed shared).
 * [chore] is what the spouse does each morning at [RelationshipTunables.choreTime] (CTL-905, [Action.SetChore]), every
 * day while [choreEveryDay], else once; [choreDoneOn] the last day they did one (one a day).
 */
@Serializable
data class Spouse(
    val villagerId: String,
    val since: GameDate,
    val ring: RingTier,
    val movedIn: Boolean = false,
    val chore: Chore? = null,
    val choreEveryDay: Boolean = false,
    val choreDoneOn: GameDate? = null,
)

/** A wedding set for a day (CTL-902): [playerId] marries [villagerId] with a [ring] at [place] on [day]. */
data class Wedding(
    val playerId: String,
    val villagerId: String,
    val ring: RingTier,
    val place: WeddingPlace,
    val day: GameDate,
)

/**
 * What a held wedding did (CTL-902, [Outcome.wedding]): the player married [villagerId] with a [ring] of that tier, in
 * front of [guests] guests, and gained [reputation].
 */
@Serializable
data class WeddingResult(val villagerId: String, val ring: RingTier, val guests: Int, val reputation: Int)

/** When a wedding may start: [RelationshipTunables.weddingStartHour]. */
val RelationshipTunables.weddingStarts: Clock get() = Clock.at(weddingStartHour, 0)

/** A wedding starts before this: [RelationshipTunables.weddingEndHour]. */
val RelationshipTunables.weddingEnds: Clock get() = Clock.at(weddingEndHour, 0)

/** The reputation a wedding with a [ring] of that tier gives. */
fun RelationshipTunables.weddingReputation(ring: RingTier): Int = when (ring) {
    RingTier.SIMPLE -> simpleWeddingReputation
    RingTier.FINE -> fineWeddingReputation
}

/** The guests at a wedding with a [ring] of that tier. */
fun RelationshipTunables.weddingGuests(ring: RingTier): Int = when (ring) {
    RingTier.SIMPLE -> simpleWeddingGuests
    RingTier.FINE -> fineWeddingGuests
}

/** Every wedding set in the world, by day: the engaged players' [Engagement.day]. */
fun GameState.weddings(): List<Wedding> = players.mapNotNull { player ->
    val engaged = player.engaged ?: return@mapNotNull null
    val day = engaged.day ?: return@mapNotNull null
    Wedding(player.id, engaged.villagerId, engaged.ring, engaged.place ?: WeddingPlace.PLAZA, day)
}.sortedBy { it.day.day }

/** [playerId]'s wedding when it is set for today, else null. */
fun GameState.weddingToday(playerId: String): Wedding? = weddings().firstOrNull {
    it.playerId == playerId &&
        it.day == date
}

/**
 * True on a fine ring's wedding day (CTL-902): a wedding with a fine ring set for today, or held today. The village's
 * demand multiplier takes [RelationshipTunables.fineWeddingDemandPercent] then ([demandMultiplierPercent]).
 */
fun GameState.fineWeddingToday(): Boolean = players.any { player ->
    val engaged = player.engaged
    val spouse = player.spouse
    (engaged?.day == date && engaged.ring == RingTier.FINE) || (spouse?.since == date && spouse.ring == RingTier.FINE)
}

/**
 * Why [actor]'s wedding to [villagerId] can't be on [day] by the calendar (CTL-902), or null when it can: a festival
 * day ([Calendar.festivalOn]), [villagerId]'s birthday (the player has none yet), or another player's wedding that day
 * (one a world a day). The lead and the bands are [setWeddingDay]'s.
 */
fun GameState.weddingDayRefusal(actor: String, villagerId: String, day: GameDate): Rejection? {
    val festival = Calendar.festivalOn(day)
    val birthday = Villagers.ALL.firstOrNull { it.id == villagerId }?.birthday?.matches(day) == true
    val taken = players.any { other ->
        other.id != actor && (other.engaged?.day == day || other.spouse?.since == day)
    }
    return when {
        festival != null -> Rejection.FestivalDay(festival.name)
        birthday -> Rejection.BirthdayDay(villagerId)
        taken -> Rejection.DayTaken(day)
        else -> null
    }
}

/**
 * [Action.SetWeddingDay]: an engaged player sets (or moves) the wedding to [day] at [place] (CTL-902): at least
 * [RelationshipTunables.weddingLeadDays] days out, a day [weddingDayRefusal] allows, the wedding bands in the bag. No
 * clock.
 */
internal fun GameState.setWeddingDay(actor: String, day: GameDate, place: WeddingPlace): Outcome {
    val player = player(actor)
    val engaged = player.engaged ?: return reject(Rejection.NotEngaged)
    val earliest = GameDate(date.day + tunables.relationships.weddingLeadDays)
    if (day < earliest) return reject(Rejection.TooSoon(earliest))
    weddingDayRefusal(actor, engaged.villagerId, day)?.let { return reject(it) }
    if (player.inventory.count(ItemIds.WEDDING_BANDS) < 1) return reject(Rejection.NeedBands)
    return Outcome(updatePlayer(actor) { it.copy(engaged = engaged.copy(day = day, place = place)) })
}

/**
 * [Action.HoldWedding]: the wedding on its day at its [place], starting from [RelationshipTunables.weddingStarts] and
 * before [RelationshipTunables.weddingEnds] (CTL-902): [RelationshipTunables.weddingMinutes] on the clock, no stamina;
 * the bands are taken, the partner becomes the [Player.spouse] (partner and engagement cleared), reputation by the
 * ring ([weddingReputation]) and the villager's friendship marked [Friendship.married].
 */
internal fun GameState.holdWedding(actor: String, place: WeddingPlace): Outcome {
    val player = player(actor)
    val t = tunables.relationships
    val engaged = player.engaged ?: return reject(Rejection.NotEngaged)
    val wedding = weddingToday(actor)
    return when {
        wedding == null -> reject(Rejection.NotWeddingDay(engaged.day))

        wedding.place != place -> reject(Rejection.NotHere(wedding.place.name))

        player.clock < t.weddingStarts -> reject(Rejection.TooEarlyForWedding(t.weddingStarts))

        player.clock >= t.weddingEnds -> reject(Rejection.TooLateForWedding(t.weddingEnds))

        player.inventory.count(ItemIds.WEDDING_BANDS) < 1 -> reject(Rejection.NeedBands)

        else -> {
            val reputation = t.weddingReputation(engaged.ring)
            val today = date
            val outcome = spend(Cost(t.weddingMinutes, 0), actor) {
                val friendship = it.friendshipWith(engaged.villagerId).copy(met = true, married = true)
                it.copy(
                    inventory = it.inventory.take(ItemIds.WEDDING_BANDS, 1).first,
                    spouse = Spouse(engaged.villagerId, since = today, ring = engaged.ring),
                    partner = null,
                    engaged = null,
                    reputation = it.reputation + reputation,
                    friendship = it.friendship + (engaged.villagerId to friendship),
                )
            }
            if (!outcome.accepted) return outcome
            outcome.copy(
                wedding = WeddingResult(engaged.villagerId, engaged.ring, t.weddingGuests(engaged.ring), reputation),
            )
        }
    }
}

/**
 * The night of a missed wedding (CTL-902): a wedding set for tonight's [date] that wasn't held moves to the first day
 * at least [RelationshipTunables.weddingMissedDays] on that [weddingDayRefusal] allows; nothing is lost. The players
 * whose wedding moved are returned with the new day, for the WEDDING_MOVED notice.
 */
internal fun GameState.missedWeddingsMoved(): Pair<GameState, List<Pair<Player, GameDate>>> {
    var state = this
    val moved = mutableListOf<Pair<Player, GameDate>>()
    weddings().filter { it.day == date }.forEach { wedding ->
        var day = GameDate(date.day + tunables.relationships.weddingMissedDays)
        while (state.weddingDayRefusal(wedding.playerId, wedding.villagerId, day) != null) day = day.next()
        state = state.updatePlayer(wedding.playerId) { it.copy(engaged = it.engaged?.copy(day = day)) }
        moved += state.player(wedding.playerId) to day
    }
    return state to moved
}

/**
 * The night after the wedding (CTL-902, [NightStep.OVERNIGHT_JOBS]): the spouse moves in, their piece (a
 * [FurnitureKind.PLANT]) into the furniture box. True as the second value when they moved in tonight.
 */
internal fun Player.spouseMovesIn(): Pair<Player, Boolean> {
    val spouse = spouse ?: return this to false
    if (spouse.movedIn) return this to false
    val box = furniture.box + (FurnitureKind.PLANT to (furniture.box[FurnitureKind.PLANT] ?: 0) + 1)
    return copy(spouse = spouse.copy(movedIn = true), furniture = furniture.copy(box = box)) to true
}
