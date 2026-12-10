package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * Stall haggling's numbers ([Tunables.haggling]; the ticket's names in brackets): the [chancePercent] that a unit sold
 * goes to a haggler (haggleChancePercent), who offers [offerMinPercent]..[offerMaxPercent] of the tier price
 * (haggleOfferMin/MaxPercent); at most [promptsPerDay] prompts a day (hagglePromptsPerDay); a counter succeeds at
 * [counterBasePercent] + [counterPerLevelPercent] per Business level, at most [counterMaxPercent]; [freeDeclines]
 * declines a day cost nothing; tending looks for a haggler [tendStepMinutes] at a time.
 */
@Serializable
data class HaggleTunables(
    val chancePercent: Int = 10,
    val offerMinPercent: Int = 85,
    val offerMaxPercent: Int = 95,
    val promptsPerDay: Int = 3,
    val counterBasePercent: Int = 50,
    val counterPerLevelPercent: Int = 5,
    val counterMaxPercent: Int = 90,
    val freeDeclines: Int = 2,
    val tendStepMinutes: Int = 10,
)

/** How the player answers a haggler at the stall (Design Review N2). */
@Serializable
enum class HaggleAnswer {
    /** Sell at the offer; the shopper becomes a regular. */
    ACCEPT,

    /** Ask for the midpoint once: it sells there when the counter succeeds, else the shopper leaves. */
    COUNTER,

    /** The shopper leaves; past [HaggleTunables.freeDeclines] a day each decline costs a regular. */
    DECLINE,
}

/**
 * A haggling shopper (Design Review N2): the [unit]th unit sold today of the stall's listing number [listing]
 * ([itemId] at [tier]), for which they offer [offerPercent] of the tier price.
 */
@Serializable
data class Haggle(val listing: Int, val unit: Long, val itemId: String, val tier: Tier, val offerPercent: Int)

/** How a prompted [haggle] ended: sold at [pricePercent] of the tier price, or (null) the shopper left without it. */
@Serializable
data class HaggleDeal(val haggle: Haggle, val answer: HaggleAnswer, val pricePercent: Int?)

/**
 * Stall haggling (Design Review N2, CTL-604). About [HaggleTunables.chancePercent] of the units a stall sells go to
 * a haggler offering [HaggleTunables.offerMinPercent]..[HaggleTunables.offerMaxPercent] of the tier price. Each unit's
 * roll comes from the stall's own stream (the world seed, the day, the player and the listing), so the same world
 * haggles the same way whatever else happens. While the player tends the stall ([Action.TendStall]) up to
 * [HaggleTunables.promptsPerDay] haggles a day become a prompt; every other one settles at night: sold at the offer
 * when it lies inside the listing's tier band ([band]), else at the tier price. Each haggle pays [XpAction.HAGGLE].
 */
object Haggling {
    /**
     * [tier]'s band in percent of the reference price: from halfway to the tier below to halfway to the tier above.
     * Cheap has no tier below, so its lower edge lies as far under its price as its upper edge lies over it, and
     * Premium's upper edge mirrors its lower one. Defaults: Cheap 82..94, Fair 94..107.5, Premium 107.5..122.5.
     */
    fun band(t: Tunables, tier: Tier): ClosedFloatingPointRange<Double> {
        val cheap = t.cheapPricePercent.toDouble()
        val premium = t.premiumPricePercent.toDouble()
        val low = (cheap + FAIR) / 2
        val high = (FAIR + premium) / 2
        return when (tier) {
            Tier.CHEAP -> cheap - (low - cheap)..low
            Tier.FAIR -> low..high
            Tier.PREMIUM -> high..premium + (premium - high)
        }
    }

    /** Whether an offer of [offerPercent] of [tier]'s price lies inside its band: settled alone, it is accepted. */
    fun inBand(t: Tunables, tier: Tier, offerPercent: Int): Boolean =
        tier.priceFactor(t) * offerPercent in band(t, tier)

    /** The counter's price: halfway between the offer and the tier price, in percent of it, rounded half up. */
    fun counterPercent(offerPercent: Int): Int = (offerPercent + FAIR.toInt() + 1) / 2

    /** A counter's chance in percent for a player at [businessLevel]: 50% + 5% a level, at most 90%. */
    fun counterChancePercent(t: Tunables, businessLevel: Int): Int =
        (t.haggling.counterBasePercent + t.haggling.counterPerLevelPercent * businessLevel).coerceAtMost(
            t.haggling.counterMaxPercent,
        )

    /** The offer, in percent of the tier price, of the haggler buying unit [unit] of listing [listing]; null: none. */
    fun offer(state: GameState, playerId: String, listing: Int, unit: Long): Int? {
        val t = state.tunables
        val random = SeededRandom(unitSeed(state, playerId, listing, unit))
        if (random.nextDouble() * 100 >= t.haggling.chancePercent) return null
        return random.nextInt(t.haggling.offerMinPercent, t.haggling.offerMaxPercent + 1)
    }

    /** Whether [player]'s counter to [haggle] succeeds: a roll of its own, so answering never moves other rolls. */
    internal fun counterSucceeds(state: GameState, player: Player, haggle: Haggle): Boolean {
        val seed = mix(unitSeed(state, player.id, haggle.listing, haggle.unit), COUNTER_SALT)
        val chance = counterChancePercent(state.tunables, player.level(Skill.BUSINESS))
        return SeededRandom(seed).nextDouble() * 100 < chance
    }

    /**
     * The haggles among units ([after]..[upTo]] of each of [player]'s listings, listing by listing, those already
     * answered left out.
     */
    internal fun between(state: GameState, player: Player, after: List<Long>, upTo: List<Long>): List<Haggle> {
        val listings = player.stall?.listings.orEmpty()
        val answered = player.haggleDeals.map { it.haggle.listing to it.haggle.unit }.toSet()
        return listings.indices.flatMap { index ->
            val listing = listings[index]
            val from = after.getOrElse(index) { 0L } + 1
            (from..upTo.getOrElse(index) { 0L }).mapNotNull { unit ->
                if (index to unit in answered) return@mapNotNull null
                offer(state, player.id, index, unit)?.let { Haggle(index, unit, listing.itemId, listing.tier, it) }
            }
        }
    }

    /**
     * The night's [sale] of [player]'s listing number [index] with its haggles settled: a prompt as it was answered
     * (a shopper who left takes no unit: it goes back with the unsold ones), any other at its offer when inside the
     * tier band and at the tier price when not. The income's units keep their own value; a haggled one sells for
     * its share of the listing's average unit.
     */
    internal fun settle(
        state: GameState,
        player: Player,
        index: Int,
        listing: StallListing,
        sale: StallSale,
    ): StallSale {
        if (sale.sold == 0L) return sale
        val t = state.tunables
        val deals = player.haggleDeals.filter { it.haggle.listing == index }.associateBy { it.haggle.unit }
        var haggles = 0
        var lost = 0L
        val discounts = mutableListOf<Int>()
        for (unit in 1..sale.sold) {
            val deal = deals[unit]
            val offer = deal?.haggle?.offerPercent ?: offer(state, player.id, index, unit) ?: continue
            haggles++
            val price = when {
                deal != null -> deal.pricePercent
                inBand(t, listing.tier, offer) -> offer
                else -> FAIR.toInt()
            }
            if (price == null) {
                lost++
            } else if (price < FAIR) {
                discounts += price
            }
        }
        if (haggles == 0) return sale
        val sold = sale.sold - lost
        val full = if (lost == 0L) sale.income else roundDiv(sale.income * sold, sale.sold)
        val off = discounts.sumOf { FAIR.toLong() - it }
        val discount = if (sold == 0L) 0L else roundDiv(full * off, sold * 100)
        val income = full - discount
        return sale.copy(
            sold = sold,
            income = income,
            tax = t.salesTax(income, state.ratePercent(Rate.SALES_TAX)),
            haggles = haggles,
        )
    }

    /** The regulars [player]'s answered prompts win or lose tonight: +1 an accept, −1 a decline past the free ones. */
    internal fun regularsChange(t: Tunables, player: Player): Int {
        val accepted = player.haggleDeals.count { it.answer == HaggleAnswer.ACCEPT }
        val declined = player.haggleDeals.count { it.answer == HaggleAnswer.DECLINE }
        return accepted - (declined - t.haggling.freeDeclines).coerceAtLeast(0)
    }

    private fun unitSeed(state: GameState, playerId: String, listing: Int, unit: Long): Int {
        val player = playerId.fold(STALL_SALT) { h, c -> h * 31 + c.code }
        val day = mix(mix(state.worldSeed, state.date.day), player)
        return mix(mix(day, listing + 1), unit.toInt())
    }

    private const val FAIR = 100.0
    private const val STALL_SALT = 0x5741_4C4C
    private const val COUNTER_SALT = 0x434F_554E
}

/**
 * [Action.TendStall]: the player stands at their stall for up to [minutes], [HaggleTunables.tendStepMinutes] at a
 * time; the first haggler among the units sold meanwhile becomes the prompt ([Player.haggle]) and the tending stops
 * there. With the day's prompts used up, or nobody haggling, the whole time passes. Not active time, like a wait.
 */
internal fun GameState.tendStall(actor: String, minutes: Int): Outcome {
    if (minutes < 1) return reject(Rejection.InvalidMinutes)
    val player = player(actor)
    val stall = player.stall ?: return reject(Rejection.NoStall)
    if (stall.listings.isEmpty()) return reject(Rejection.NothingOnStall)
    if (player.haggle != null) return reject(Rejection.HagglePending)
    if (player.clock.minutes + minutes > Clock.DAY_LENGTH) {
        return reject(Rejection.TooLate(player.clock.minutes + minutes))
    }
    var spent = 0
    var found: Haggle? = null
    if (player.hagglePromptsToday < tunables.haggling.promptsPerDay) {
        var before = StallSales.soldByListing(this, actor, player.clock)
        while (spent < minutes && found == null) {
            spent += minOf(tunables.haggling.tendStepMinutes, minutes - spent)
            val after = StallSales.soldByListing(this, actor, player.clock + spent)
            found = Haggling.between(this, player, before, after).firstOrNull()
            before = after
        }
    } else {
        spent = minutes
    }
    return spend(Cost(spent, 0), actor, active = false) {
        if (found == null) it else it.copy(haggle = found, hagglePromptsToday = it.hagglePromptsToday + 1)
    }
}

/** [Action.AnswerHaggle]: settles the prompt as the player answers it; it pays out with the night's sales. */
internal fun GameState.answerHaggle(actor: String, answer: HaggleAnswer): Outcome {
    val player = player(actor)
    val haggle = player.haggle ?: return reject(Rejection.NoHagglePending)
    val price = when (answer) {
        HaggleAnswer.ACCEPT -> haggle.offerPercent

        HaggleAnswer.COUNTER ->
            if (Haggling.counterSucceeds(this, player, haggle)) Haggling.counterPercent(haggle.offerPercent) else null

        HaggleAnswer.DECLINE -> null
    }
    val deal = HaggleDeal(haggle, answer, price)
    return Outcome(updatePlayer(actor) { it.copy(haggle = null, haggleDeals = it.haggleDeals + deal) })
}
