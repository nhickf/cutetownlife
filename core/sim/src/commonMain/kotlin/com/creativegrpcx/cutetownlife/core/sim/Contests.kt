package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Contest
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.Serializable

/**
 * The festival contests' numbers ([Tunables.contest], CTL-867, D-901, D-902). Entries are taken from [opens] until
 * [closes]; the top three get [prizes] (× [fiestaPrizePercent] at the Village Fiesta) and [reputation]. A judged entry
 * takes [judgedMinutes]; a played one [playedMinutes] and [playedStamina], its score clamped to 0..[maxPlayedScore],
 * Auto scoring [autoScore]. AI neighbours score [neighborScoreMin]..[neighborScoreMax]. A judged entry scores its
 * [qualityPoints] + max(0, [freshnessMax] − [freshnessPerDay] × days since it arrived) + [care].
 */
@Serializable
data class ContestTunables(
    val opens: Clock = Clock.at(12, 0),
    val closes: Clock = Clock.at(18, 0),
    val prizes: List<Long> = listOf(800, 400, 200),
    val fiestaPrizePercent: Int = 200,
    val reputation: List<Int> = listOf(3, 2, 1),
    val judgedMinutes: Int = 10,
    val playedMinutes: Int = 60,
    val playedStamina: Int = 10,
    val autoScore: Int = 60,
    val maxPlayedScore: Int = 104,
    val neighborScoreMin: Int = 35,
    val neighborScoreMax: Int = 85,
    val qualityPoints: Map<Quality, Int> = mapOf(Quality.GOLD to 60, Quality.SILVER to 40, Quality.NORMAL to 20),
    val freshnessMax: Int = 16,
    val freshnessPerDay: Int = 2,
    val care: Int = 10,
)

/**
 * One entry in today's contest (CTL-867): [playerId]'s [score], entered at [at] on their clock (AI neighbours at
 * [ContestTunables.closes]); a judged entry's [itemId] and [quality] (the judges keep the unit).
 */
@Serializable
data class ContestEntry(
    val playerId: String,
    val score: Int,
    val at: Clock,
    val itemId: String? = null,
    val quality: Quality? = null,
)

/**
 * A contest ribbon (CTL-867) a player won: [place] 1..3 at the [festival] (its name) of [year]; [photo] for the photo
 * contest's (CTL-951).
 */
@Serializable
data class Ribbon(val festival: String, val year: Int, val place: Int, val photo: Boolean = false)

/**
 * One entrant's result (CTL-867): [place] (1 = first), [playerId] and [name], [score]; the [prize] paid out of the
 * Village Fund and the [reputation] gained (0 below the top three).
 */
@Serializable
data class ContestPlace(
    val playerId: String,
    val name: String,
    val score: Int,
    val place: Int,
    val prize: Long = 0,
    val reputation: Int = 0,
)

/**
 * A night's contest results (CTL-867, [NightSummary.contest]): the [festival]'s [contest], its [organiser] (a villager
 * id) and every entrant ranked ([ranking], best first).
 */
@Serializable
data class ContestResult(
    val festival: String,
    val contest: String,
    val organiser: String,
    val ranking: List<ContestPlace>,
) {
    /** The first three places. */
    val top: List<ContestPlace> get() = ranking.take(PLACES)

    /** [playerId]'s place, or null when they didn't enter. */
    fun placeOf(playerId: String): ContestPlace? = ranking.firstOrNull { it.playerId == playerId }
}

/** The places that win a prize, reputation and a ribbon. */
private const val PLACES = 3

/** Salt for the AI neighbours' contest scores (CTL-867), so rolling them never moves any other roll. */
private const val CONTEST_STREAM = 0x0C0A_7E57

/** Today's contest (CTL-867): its festival's, or null on a day without a festival. */
fun GameState.contestToday(): Contest? = Calendar.contestOn(date)

/** True when a typhoon or a super typhoon landed today: the day's contest is cancelled (CTL-867, no move yet). */
fun GameState.contestCancelled(): Boolean =
    stormToday?.strength == StormStrength.TYPHOON || stormToday?.strength == StormStrength.SUPER_TYPHOON

/** [playerId]'s entry in today's contest, or null. */
fun GameState.contestEntryOf(playerId: String): ContestEntry? = contestEntries.firstOrNull { it.playerId == playerId }

/**
 * A judged entry's score (D-902): [quality]'s points + max(0, [ContestTunables.freshnessMax] −
 * [ContestTunables.freshnessPerDay] × [daysOld]) + [ContestTunables.care] (10 for every entry until items carry care).
 */
fun Tunables.judgedScore(quality: Quality, daysOld: Int): Int {
    val c = contest
    return (c.qualityPoints[quality] ?: 0) + (c.freshnessMax - c.freshnessPerDay * daysOld).coerceAtLeast(0) + c.care
}

/**
 * What entering [itemId] of [quality] from [playerId]'s bag would score today (the freshest unit of that quality, the
 * one [Action.EnterContest] hands over), or null when the bag holds none.
 */
fun GameState.judgedScore(playerId: String, itemId: String, quality: Quality): Int? {
    val freshest = player(playerId).inventory.batches[itemId].orEmpty().filter { it.quality == quality }
        .maxByOrNull { it.acquiredOn.day } ?: return null
    return tunables.judgedScore(quality, date.day - freshest.acquiredOn.day)
}

/** A played entry's score: [score] clamped to 0..[ContestTunables.maxPlayedScore]; Auto (null) scores autoScore. */
fun Tunables.playedScore(score: Int?): Int = (score ?: contest.autoScore).coerceIn(0, contest.maxPlayedScore)

/**
 * [Action.EnterContest]: one entry a player in today's contest, while it is open and not cancelled. Judged: the
 * freshest unit of [Action.EnterContest.itemId] of its quality leaves the bag (the judges keep it), scored by
 * [judgedScore], [ContestTunables.judgedMinutes] on the clock. Played: the score clamped ([playedScore]),
 * [ContestTunables.playedMinutes] and [ContestTunables.playedStamina].
 */
internal fun GameState.enterContest(actor: String, action: Action.EnterContest): Outcome {
    val contest = contestToday() ?: return reject(Rejection.NoContestToday)
    val c = tunables.contest
    val player = player(actor)
    return when {
        contestCancelled() -> reject(Rejection.ContestCancelled)

        player.clock < c.opens || player.clock >= c.closes -> reject(Rejection.ContestClosed(c.opens, c.closes))

        contestEntryOf(actor) != null -> reject(Rejection.AlreadyEntered)

        contest.kind == ContestKind.PLAYED -> {
            val stamina = tunables.boostedStamina(player, c.playedStamina)
            if (player.stamina < stamina) return reject(Rejection.TooTired(stamina, player.stamina))
            val entry = ContestEntry(actor, tunables.playedScore(action.score), player.clock)
            copy(contestEntries = contestEntries + entry).spend(Cost(c.playedMinutes, c.playedStamina), actor)
        }

        else -> {
            val itemId = action.itemId ?: return reject(Rejection.NotAnEntry(""))
            val item = Catalog.all.firstOrNull { it.id == itemId }
            if (item == null || !contest.accepts(item)) return reject(Rejection.NotAnEntry(itemId))
            val score = judgedScore(actor, itemId, action.quality)
                ?: return reject(Rejection.NotInBag(itemId, action.quality))
            val entry = ContestEntry(actor, score, player.clock, itemId, action.quality)
            copy(contestEntries = contestEntries + entry).spend(Cost(c.judgedMinutes, 0), actor) {
                it.copy(inventory = it.inventory.takeFreshest(itemId, action.quality))
            }
        }
    }
}

/** Takes one unit of [itemId] of [quality], the freshest batch's; callers checked one is held. */
internal fun Inventory.takeFreshest(itemId: String, quality: Quality): Inventory {
    val list = batches[itemId].orEmpty()
    val freshest = list.withIndex().filter { it.value.quality == quality }.maxBy { it.value.acquiredOn.day }
    val left = list.mapIndexedNotNull { i, batch ->
        if (i != freshest.index) batch else batch.copy(quantity = batch.quantity - 1).takeIf { it.quantity > 0 }
    }
    return Inventory(batches - itemId).addAll(itemId, left)
}

/** The seed of AI neighbour [playerId]'s score in the contest of [GameState.date]: world seed, day and player only. */
private fun GameState.contestSeed(playerId: String): Int =
    mix(mix(mix(worldSeed, CONTEST_STREAM), date.day), playerId.fold(CONTEST_STREAM) { h, ch -> h * 31 + ch.code })

/**
 * Tonight's contest ([NightStep.CONTESTS], CTL-867), judged only when a human entered it (brains never enter, so the
 * sim-bots worlds never hold one): every AI neighbour enters with a score rolled from [contestSeed]
 * ([ContestTunables.neighborScoreMin]..[ContestTunables.neighborScoreMax], at [ContestTunables.closes]); entries are
 * ranked by score, ties to the earlier entry. The top three get their prize (× [ContestTunables.fiestaPrizePercent]
 * at the Fiesta; what the Village Fund holds, best place first; paid in [NightStep.CASH_FLOWS] by [contestPrizesPaid]),
 * reputation and a [Ribbon]; every human entrant gets [FriendshipTunables.contest] points with the organiser. The
 * day's entries are cleared either way. Returns the state and the result (null: no contest held).
 */
internal fun GameState.contestResults(): Pair<GameState, ContestResult?> {
    val festival = Calendar.festivalOn(date)
    val humans = players.filter { it.human }.map { it.id }.toSet()
    val cleared = copy(contestEntries = emptyList())
    if (festival == null || contestCancelled() || contestEntries.none { it.playerId in humans }) return cleared to null
    val c = tunables.contest
    val neighbours = players.filter { it.isNeighbor && contestEntryOf(it.id) == null }.map { neighbour ->
        val score = SeededRandom(contestSeed(neighbour.id)).nextInt(c.neighborScoreMin, c.neighborScoreMax + 1)
        ContestEntry(neighbour.id, score, c.closes)
    }
    val entries = (contestEntries + neighbours).withIndex()
        .sortedWith(compareBy({ -it.value.score }, { it.value.at.minutes }, { it.index }))
        .map { it.value }
    val percent = if (festival.contest.fiesta) c.fiestaPrizePercent else 100
    var fund = villageFund
    val ranking = entries.mapIndexed { i, entry ->
        val prize = minOf((c.prizes.getOrNull(i) ?: 0L) * percent / 100, fund.coerceAtLeast(0))
        fund -= prize
        ContestPlace(
            playerId = entry.playerId,
            name = player(entry.playerId).name,
            score = entry.score,
            place = i + 1,
            prize = prize,
            reputation = c.reputation.getOrNull(i) ?: 0,
        )
    }
    val organiser = festival.contest.organiser
    val year = date.year
    val state = cleared.copy(
        players = players.map { player ->
            val place = ranking.firstOrNull { it.playerId == player.id } ?: return@map player
            val ribboned = if (place.place <= PLACES) {
                player.copy(
                    reputation = player.reputation + place.reputation,
                    ribbons = player.ribbons + Ribbon(festival.name, year, place.place),
                )
            } else {
                player
            }
            if (!player.human) return@map ribboned
            val before = ribboned.friendshipWith(organiser)
            val after = before.copy(
                points = (before.points + tunables.friendship.contest).coerceIn(0, tunables.friendship.maxPoints),
                met = true,
            )
            ribboned.copy(friendship = ribboned.friendship + (organiser to after))
        },
    )
    return state to ContestResult(festival.name, festival.contest.name, organiser, ranking)
}

/**
 * The contest's prizes ([ContestPlace.prize]) out of the Village Fund into the winners' cash, debt first
 * ([MoneyFlow.CONTEST_PRIZE], a transfer).
 */
internal fun GameState.contestPrizesPaid(result: ContestResult): GameState {
    val paid = result.ranking.filter { it.prize > 0 }
    if (paid.isEmpty()) return this
    val booked = paid.fold(this) { s, place -> s.fundMoved(FundLine.CONTEST_PRIZES, place.prize, place.playerId) }
    return booked.copy(
        players = players.map { player ->
            val prize = paid.firstOrNull { it.playerId == player.id }?.prize ?: return@map player
            player.earn(prize).flow(MoneyFlow.CONTEST_PRIZE, prize)
        },
    )
}
