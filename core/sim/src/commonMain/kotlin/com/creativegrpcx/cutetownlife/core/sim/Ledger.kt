package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * What a peso changed hands for. Every change to a player's [money] is tagged with one kind, signed: income is
 * positive, costs are negative. Moving cash into or out of savings isn't a flow (the money stays the player's).
 */
@Serializable
enum class MoneyFlow {
    /** Stall sales to the village's residents, before tax. */
    TOWN_BUYERS,

    /** Goods sold to the wholesale market. */
    WHOLESALE_SELL,

    /** Pay for side-job shifts. */
    SALARY,

    /** A cooperative loan's principal, paid out to cash. */
    LOAN_OUT,

    /** Interest paid into savings on the season's last night. */
    SAVINGS_INTEREST,

    /** Goods bought at the wholesale market. */
    WHOLESALE_BUY,

    /** The sales tax taken from stall income. */
    SALES_TAX,

    /** Stall rent, charged every night a stall is leased. */
    RENT,

    /** The livestock permit and its renewal each season. */
    PERMITS,

    /** Chicks and piglets bought. */
    ANIMALS,

    /** Animal feed and seed packs. */
    FEED_AND_SEED,

    /** Upgrades bought with money: plot leases, the stall display, the ice box, tier 2 tools, the house upgrade. */
    UPGRADES,

    /** The interest part of a nightly loan payment. */
    LOAN_INTEREST,

    /** The principal part of a nightly loan payment. */
    LOAN_REPAY,

    /** The healer's fee after passing out. */
    HILOT,

    /** Money between players (no player-to-player trade exists yet); it nets to zero across the players. */
    PLAYER_TO_PLAYER,

    /** [Action.Pay]: a payment priced by the caller, for systems the engine doesn't tag yet. */
    OTHER,

    /** A late joiner's grant: a share of the median net worth of the players already in the world ([join]). */
    JOIN_GRANT,

    /** A grown animal sold live to the butcher shop ([Action.SellAnimal]). */
    ANIMAL_SALES,

    /** Land tax on the property, charged on a season's last night into the Village Fund (CTL-407). */
    LAND_TAX,

    /** Tool repairs at the Hardware Store ([Action.RepairTool]). */
    REPAIRS,
    ;

    /** True for loan principal moving in or out: it changes cash, not what the player is worth. */
    val isLoanPrincipal: Boolean get() = this == LOAN_OUT || this == LOAN_REPAY

    /** Where this kind's money comes from or goes: the town's money supply only moves through faucets and sinks. */
    val flowClass: FlowClass
        get() = when (this) {
            TOWN_BUYERS, WHOLESALE_SELL, SALARY, LOAN_OUT, SAVINGS_INTEREST, JOIN_GRANT, ANIMAL_SALES,
            -> FlowClass.FAUCET

            WHOLESALE_BUY, SALES_TAX, RENT, PERMITS, ANIMALS, FEED_AND_SEED, UPGRADES, LOAN_INTEREST, LOAN_REPAY, HILOT,
            OTHER, LAND_TAX, REPAIRS,
            -> FlowClass.SINK

            PLAYER_TO_PLAYER -> FlowClass.TRANSFER
        }
}

/** How a [MoneyFlow] moves the town's money supply (every actor's cash and savings). */
enum class FlowClass {
    /** In from the town: residents, the markets, employers, the cooperative. */
    FAUCET,

    /** Out to the town: purchases, rent, fees, taxes, loan payments. [Action.Pay] counts here, whatever its sign. */
    SINK,

    /** Between actors: nets to zero across the town. */
    TRANSFER,
}

/**
 * The money a player has: cash and savings, less debt to the Village Fund. Every [MoneyFlow] changes it by exactly
 * its amount, so a day's flows sum to the day's change in it.
 */
val Player.money: Long get() = cash + savings - debt

/** The loan principal still to repay (0 without a loan). [money] less this changes by every non-principal flow. */
val Player.loanLeft: Long get() = loan?.principalLeft ?: 0

/**
 * What player [playerId] is worth (Design Review M3): cash + savings + goods at today's wholesale sell quote (by
 * quality; goods the market doesn't trade count 0) + assets at [Tunables.assetResalePercent] of what they cost
 * (animals and every [Upgrade] owned; the starting coop, pen, house and tier 1 tools were never bought, so they count 0) − loan
 * principal still owed − debt.
 */
fun GameState.netWorth(playerId: String): Long {
    val player = player(playerId)
    val t = tunables
    val goods = player.inventory.batches.entries.sumOf { (itemId, batches) ->
        val stock = wholesaleStock[itemId] ?: return@sumOf 0L
        t.valueOf(batches, Wholesale.sellPrice(t, population, itemId, stock)) // silver and gold count for more
    }
    val paid = player.animals.sumOf { if (it.kind == AnimalKind.CHICKEN) t.chickPrice else t.pigletPrice } +
        Upgrade.entries.filter { player.owns(it) }.sumOf { t.price(it) }
    return player.cash + player.savings + goods + paid * t.assetResalePercent / 100 - player.loanLeft - player.debt
}

/** Adds [amount] pesos of [kind] to today's and the season's totals. */
internal fun Player.flow(kind: MoneyFlow, amount: Long): Player {
    if (amount == 0L) return this
    return copy(
        flowsToday = flowsToday + (kind to (flowsToday[kind] ?: 0) + amount),
        flowsSeason = flowsSeason + (kind to (flowsSeason[kind] ?: 0) + amount),
    )
}
