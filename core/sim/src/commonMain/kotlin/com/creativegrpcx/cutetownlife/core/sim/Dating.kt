package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * A player's partner (CTL-899, [Player.partner]): the romance candidate [villagerId] they date, the day they said yes
 * ([since]) and the day of their last date ([lastDate], null before the first).
 */
@Serializable
data class Partner(val villagerId: String, val since: GameDate, val lastDate: GameDate? = null)

/** Where a date goes (CTL-899, D-1302). */
@Serializable
enum class DatePlace {
    /** The riverside at sunset: free (the design doc's beach until the coast map). */
    RIVERSIDE_SUNSET,

    /** Dinner at Mel's eatery: [RelationshipTunables.dinnerPesos] after inflation, a meal, in the eatery's hours. */
    EATERY_DINNER,

    /** A stroll on the plaza: free. */
    PLAZA_STROLL,
}

/** The beats of every date scene: two, as a heart event's. */
const val DATE_BEATS = 2

/** True for jewelry ([ItemCategory.JEWELRY], CTL-899): the friendship bracelet for now. */
fun isJewelry(itemId: String): Boolean = Catalog.all.any { it.id == itemId && it.category == ItemCategory.JEWELRY }

/** True for a romance candidate ([Villagers.ROMANCE]). */
fun isRomanceCandidate(villagerId: String): Boolean = Villagers.ROMANCE.any { it.id == villagerId }

/**
 * Until when each romance candidate keeps their post (CTL-899): the end of the last work stop of their day in
 * feature:world's schedules (CTL-897; a test there holds the two together). Absent (Mika): no post, always free.
 */
val ROMANCE_POST_UNTIL: Map<String, Clock> = mapOf(
    "dante" to Clock.at(16, 0),
    "ivy" to Clock.at(17, 0),
    "paolo" to Clock.at(15, 0),
    "celine" to Clock.at(12, 0),
    "raf" to Clock.at(18, 0),
)

/** True when [villagerId] is free of their post at [clock] (CTL-899): after [ROMANCE_POST_UNTIL], or without one. */
fun freeForDate(villagerId: String, clock: Clock): Boolean = ROMANCE_POST_UNTIL[villagerId]?.let { clock >= it } ?: true

/** The player (other than [except]) who dates [villagerId], or null. */
fun GameState.datedBy(villagerId: String, except: String? = null): Player? =
    players.firstOrNull { it.id != except && it.partner?.villagerId == villagerId }

/** Today's price of [DatePlace.EATERY_DINNER]: [RelationshipTunables.dinnerPesos] after inflation. */
fun GameState.dinnerPrice(): Long = inflated(tunables.relationships.dinnerPesos)

/** Ramon's friendship bracelet today: [RelationshipTunables.braceletPesos] after inflation. */
fun GameState.braceletPrice(): Long = inflated(tunables.relationships.braceletPesos)

/** The thread for a bracelet made at the forge today: [RelationshipTunables.braceletThreadPesos] after inflation. */
fun GameState.braceletThreadPrice(): Long = inflated(tunables.relationships.braceletThreadPesos)

/** The date's first possible start today ([RelationshipTunables.dateStartHour]). */
val RelationshipTunables.dateStarts: Clock get() = Clock.at(dateStartHour, 0)

/** The date's last possible start today ([RelationshipTunables.dateEndHour]): a date starts before it. */
val RelationshipTunables.dateEnds: Clock get() = Clock.at(dateEndHour, 0)

/**
 * The better reply (0 or 1) of each of a date's [DATE_BEATS] beats (CTL-899): rolled from the world seed, [day],
 * [playerId], [villagerId] and [place] only, on a stream of its own, so it never moves the game's rolls and another
 * player's dates never move it.
 */
fun dateBetter(worldSeed: Int, day: Int, playerId: String, villagerId: String, place: DatePlace): List<Int> {
    val seed = mix(mix(mix(mix(mix(worldSeed, DATE_STREAM), day), salt(playerId)), salt(villagerId)), place.ordinal)
    val random = SeededRandom(seed)
    return List(DATE_BEATS) { random.nextInt(0, 2) }
}

/** [dateBetter] for [actor]'s date today. */
fun GameState.dateBetter(actor: String, villagerId: String, place: DatePlace): List<Int> =
    dateBetter(worldSeed, date.day, actor, villagerId, place)

/**
 * What a date did (CTL-899, [Outcome.date]): with [villagerId] at [place], the points it changed by ([pointsChange],
 * after the cap), whole hearts [heartsBefore] and [heartsAfter], the [betterReplies] picked and the pesos [paid].
 */
@Serializable
data class DateResult(
    val villagerId: String,
    val place: DatePlace,
    val pointsChange: Int,
    val heartsBefore: Int,
    val heartsAfter: Int,
    val betterReplies: Int,
    val paid: Long,
)

/** [Action.BuyBracelet]: Ramon's ready-made bracelet at the forge ([braceletPrice], [MoneyFlow.JEWELRY]), an errand. */
internal fun GameState.buyBracelet(actor: String): Outcome {
    val player = player(actor)
    val price = braceletPrice()
    return when {
        !tunables.blacksmithOpen(player.clock) -> reject(Rejection.BlacksmithClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, inventory = it.inventory.add(ItemIds.FRIENDSHIP_BRACELET, 1, date))
                .flow(MoneyFlow.JEWELRY, -price)
        }
    }
}

/**
 * [Action.MakeBracelet]: at the forge with Mining [RelationshipTunables.braceletMiningLevel], one quartz (the oldest)
 * and [braceletThreadPrice] ([MoneyFlow.JEWELRY]) make a bracelet in [RelationshipTunables.braceletMinutes], no
 * stamina; the visit ends by the forge's closing.
 */
internal fun GameState.makeBracelet(actor: String): Outcome {
    val player = player(actor)
    val t = tunables.relationships
    val price = braceletThreadPrice()
    val quartz = player.inventory.count(ItemIds.QUARTZ)
    val m = tunables.mining
    return when {
        player.clock < m.blacksmithOpens || player.clock.minutes + t.braceletMinutes > m.blacksmithCloses.minutes ->
            reject(Rejection.BlacksmithClosed)

        player.level(Skill.MINING) < t.braceletMiningLevel ->
            reject(Rejection.SkillTooLow(Skill.MINING, t.braceletMiningLevel))

        quartz < 1 -> reject(Rejection.NotEnoughGoods(ItemIds.QUARTZ, quartz))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(Cost(t.braceletMinutes, 0), actor) {
            val bag = it.inventory.take(ItemIds.QUARTZ, 1).first.add(ItemIds.FRIENDSHIP_BRACELET, 1, date)
            it.copy(cash = it.cash - price, inventory = bag).flow(MoneyFlow.JEWELRY, -price)
        }
    }
}

/**
 * Whether one jewelry gift from [actor] to [villagerId] asks them out (CTL-899): a human who isn't an AI neighbour,
 * jewelry, a romance candidate not yet their partner, at [RelationshipTunables.askOutHearts] hearts or more.
 */
internal fun GameState.isAskingOut(actor: String, villagerId: String, itemId: String): Boolean {
    val player = player(actor)
    return player.human && isJewelry(itemId) && isRomanceCandidate(villagerId) &&
        player.partner?.villagerId != villagerId && player.spouse?.villagerId != villagerId &&
        player.friendshipWith(villagerId).hearts(tunables) >= tunables.relationships.askOutHearts
}

/**
 * Why an ask ([isAskingOut]) gets a kind no, or null for a yes: the player dates or married another villager, or the
 * villager dates or married another player (CTL-902).
 */
internal fun GameState.askOutRefusal(actor: String, villagerId: String): Rejection? {
    val mine = player(actor).partner ?: player(actor).spouse?.let { Partner(it.villagerId, it.since) }
    return when {
        mine != null -> Rejection.DatingSomeoneElse(villagerId, playerDates = mine.villagerId)

        datedBy(villagerId, except = actor) != null -> Rejection.DatingSomeoneElse(villagerId, playerDates = null)

        players.any { it.id != actor && it.spouse?.villagerId == villagerId } ->
            Rejection.DatingSomeoneElse(villagerId, playerDates = null)

        else -> null
    }
}

/**
 * [Action.GoOnDate]: a date with the partner [villagerId] at [place], the scene's [replies] (one 0/1 a beat), once a
 * day; it starts from [RelationshipTunables.dateStarts] and before [RelationshipTunables.dateEnds] while the partner
 * is free of their post ([freeForDate]); [RelationshipTunables.dateMinutes] on the clock, no stamina;
 * [RelationshipTunables.datePoints] + [RelationshipTunables.goodReplyPoints] a better reply ([dateBetter]), capped.
 * Dinner costs [dinnerPrice] ([MoneyFlow.MEALS]) in the eatery's hours and is one more meal today.
 */
internal fun GameState.goOnDate(actor: String, villagerId: String, place: DatePlace, replies: List<Int>): Outcome {
    val player = player(actor)
    val t = tunables.relationships
    val partner = player.partner?.takeIf { it.villagerId == villagerId }
    val dinner = place == DatePlace.EATERY_DINNER
    val price = if (dinner) dinnerPrice() else 0L
    return when {
        partner == null -> reject(Rejection.NotDating(villagerId))

        partner.lastDate == date -> reject(Rejection.DateToday)

        player.clock < t.dateStarts -> reject(Rejection.TooEarlyForDate(t.dateStarts))

        player.clock >= t.dateEnds -> reject(Rejection.TooLateForDate(t.dateEnds))

        !freeForDate(villagerId, player.clock) ->
            reject(Rejection.NotFree(villagerId, ROMANCE_POST_UNTIL.getValue(villagerId)))

        dinner && !tunables.eateryOpen(player.clock) -> reject(Rejection.EateryClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        replies.size != DATE_BEATS || replies.any { it != 0 && it != 1 } ->
            reject(Rejection.InvalidReplies(DATE_BEATS))

        else -> {
            val better = dateBetter(actor, villagerId, place)
            val betterReplies = replies.indices.count { replies[it] == better[it] }
            val before = player.friendshipWith(villagerId)
            val after = before.copy(
                points = (before.points + t.datePoints + t.goodReplyPoints * betterReplies)
                    .coerceIn(0, tunables.friendship.maxPoints),
                met = true,
            )
            val today = date
            val outcome = spend(Cost(t.dateMinutes, 0), actor) {
                val dated = it.copy(
                    friendship = it.friendship + (villagerId to after),
                    partner = partner.copy(lastDate = today),
                )
                if (dinner) {
                    dated.copy(cash = dated.cash - price, mealsToday = dated.mealsToday + 1)
                        .flow(MoneyFlow.MEALS, -price)
                } else {
                    dated
                }
            }
            if (!outcome.accepted) return outcome
            outcome.copy(
                date = DateResult(
                    villagerId = villagerId,
                    place = place,
                    pointsChange = after.points - before.points,
                    heartsBefore = before.hearts(tunables),
                    heartsAfter = after.hearts(tunables),
                    betterReplies = betterReplies,
                    paid = price,
                ),
            )
        }
    }
}

private fun salt(id: String): Int = id.fold(DATE_SALT) { h, c -> h * 31 + c.code }

/** Salts for the dates' own stream (CTL-899). */
private const val DATE_STREAM = 0x0DA7_E899
private const val DATE_SALT = 0x0B2A_CE1E
