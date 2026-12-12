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

    /** Animal feed, seed packs and bait. */
    FEED_AND_SEED,

    /** Upgrades bought with money: plot leases, the stall display, the ice box, tier 2 tools, the house upgrade. */
    UPGRADES,

    /** The interest part of a nightly loan payment. */
    LOAN_INTEREST,

    /** The principal part of a nightly loan payment. */
    LOAN_REPAY,

    /** The healer's fee after passing out. */
    HILOT,

    /**
     * Money from another player: goods sold on the marketplace board (CTL-408). With [BOARD_PURCHASES] it nets to
     * zero across the players.
     */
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

    /** Money to another player: goods bought on the marketplace board, the other side of [PLAYER_TO_PLAYER]. */
    BOARD_PURCHASES,

    /** The marketplace board's listing fee, into the Village Fund ([boardFee]). */
    BOARD_FEE,

    /**
     * A supply contract's penalty for a short delivery (CTL-511): out of the seller (negative), into the buyer
     * (positive), so it nets to zero across the players.
     */
    CONTRACT_PENALTY,

    /** Meals bought at the eatery (CTL-606): comfort spending, into the eatery (a sink offline). */
    MEALS,

    /** Grandma Pilar's gift for the first-season goals (CTL-607), when it is pesos: from the town (a faucet). */
    GOAL_GIFT,

    /**
     * Fares and deliveries: the motor bangka's deep-sea trips (CTL-701), the jeep to and from the quarry and the
     * quarry storage's delivery (CTL-703).
     */
    FARES,

    /** Mined goods sold to the Hardware Store or the junkshop (CTL-703). */
    SHOP_SALES,

    /**
     * Stone and gravel sold to the Village Fund (CTL-703): out of [GameState.villageFund], which the money supply
     * counts apart, so a faucet for the players.
     */
    FUND_SALES,

    /** The blacksmith's fee for smelting ore into bars (CTL-703). */
    SMELTING,

    /** Crop insurance's premium at the cooperative (CTL-843). */
    INSURANCE_PREMIUM,

    /** Crop insurance paying back part of a storm's lost harvest (CTL-843), from the cooperative. */
    INSURANCE_PAYOUT,

    /** Furniture bought at the Hardware Store (CTL-854): a want, out of operating income like [UPGRADES]. */
    FURNITURE,

    /** A villager's pay for a finished request (CTL-865, D-903): from the town (a faucet). */
    REQUEST_PAY,

    /** Today's goals' pesos and their bonus (CTL-880): from the town (a faucet). */
    DAILY_GOAL,

    /** A festival contest's prize (CTL-867), out of the Village Fund (a transfer, as the ticket says). */
    CONTEST_PRIZE,

    /** Jewelry bought or made at the forge (CTL-899): a want, out of operating income like [FURNITURE]. */
    JEWELRY,

    /** Pet treats bought at the cooperative (CTL-907): a sink. */
    PETS,

    /** The Village Hall's adoption paperwork (CTL-915): a sink. */
    FAMILY,

    /** School fees: each child or teen's, on a season's first night (CTL-918). A sink; unpaid, it's debt. */
    SCHOOL_FEE,

    /** Pantry goods (coconut milk, sugar) bought at the cooperative (CTL-924): a sink. */
    PANTRY,

    /** A festival stall's rent (CTL-926): into the Village Fund ([FUND_INCOME]), a transfer as the ticket says. */
    FESTIVAL_STALL_RENT,

    /**
     * Money a player gives to the running town project (CTL-932, [Action.Donate]): a sink for the player and a want,
     * out of operating income like [FURNITURE].
     */
    DONATION,

    /**
     * The Village Fund's pesos moving into the running town project at night (CTL-932, [projectOvernight]): a transfer
     * out of the fund. No player's flows carry it: the fund's own book does ([FundLine.PROJECTS], CTL-934).
     */
    PROJECT_FUNDING,

    /**
     * A player office holder's Sunday honorarium out of the Village Fund (CTL-936, [honorariaPaid]): a transfer, in the
     * Fund book's [FundLine.HONORARIA].
     */
    HONORARIUM,

    /** A story that ran in the Village Daily (CTL-941): the paper's ads pay the reporter, a faucet. */
    STORY_PAY,

    /** The reader's photo the Village Daily picked (CTL-951): the paper pays its sender, a faucet. */
    READER_PHOTO,

    /**
     * The fiesta budget the Village Fund pays the night before a festival (CTL-947, [fiestaPaid]): a sink, out of the
     * fund. No player's flows carry it: the Fund book does ([FundLine.FIESTA]).
     */
    FIESTA,

    /**
     * A skim of a town project (CTL-958): a player Chief's take from the Village Fund, a transfer (in the Fund book a
     * [FundLine.PROJECTS] entry without a receipt). An AI Chief's skim leaves the fund to nobody: no player carries it.
     */
    SKIM,

    /**
     * What a scandal's hearing makes a player official pay back to the Village Fund, the skim and its fine (CTL-958,
     * [FundLine.FINES]): a sink, like rent and taxes into the fund; what cash can't cover becomes debt.
     */
    FINE,

    /** A moved-out child's letter each season's first morning (CTL-971, [withLetters]): from the town, a faucet. */
    FAMILY_GIFT,

    /**
     * The helpers' wages while the player is away from a server world (CTL-980, [helpersAtWork]): each helper's a night
     * and the stall keeper's cut of the sales. A sink: the helpers are the town's.
     */
    HELPER_WAGES,

    /**
     * The regional fair's prize for a category the village won (CTL-998, [regionalFair]): into the Village Fund from the
     * region, a faucet. No player's flows carry it: the Fund book does ([FundLine.FAIR_PRIZE]).
     */
    FAIR_PRIZE,

    /** A vehicle bought at the Hardware Store (CTL-1001): a want, out of operating income like [FURNITURE]. */
    VEHICLES,

    /** Fuel for a motor vehicle, the night after a day it was ridden (CTL-1004, [fuelTonight]): a sink. */
    FUEL,

    /** A leased vehicle's boundary each night (CTL-1004, [leaseTonight]): to its owner, Raf for now, so a sink. */
    LEASE,

    /** A passenger's fare, paid to the driver at the end of the ride (CTL-1008, [Action.TakeRide]): a faucet. */
    FARES_EARNED,

    /**
     * A tricycle's boundary between players each night (CTL-1013, [boundaryTonight]): out of the lessee, into the owner;
     * a transfer.
     */
    BOUNDARY,

    /** Lumber and spare parts bought at the Hardware Store (CTL-1017, [Action.BuyMaterial]): a sink. */
    MATERIALS,

    /** The Trades course's fee at the Village Hall (CTL-1017, [Action.EnrolCourse]): a sink and a want. */
    COURSES,

    /**
     * A town building's weekly upkeep out of the Village Fund, Sunday nights (CTL-1030, [upkeepPaid]): a sink. No player's
     * flows carry it: the Fund book does ([FundLine.UPKEEP]).
     */
    UPKEEP,
    ;

    /** True for loan principal moving in or out: it changes cash, not what the player is worth. */
    val isLoanPrincipal: Boolean get() = this == LOAN_OUT || this == LOAN_REPAY

    /** Where this kind's money comes from or goes: the town's money supply only moves through faucets and sinks. */
    val flowClass: FlowClass
        get() = when (this) {
            TOWN_BUYERS, WHOLESALE_SELL, SALARY, LOAN_OUT, SAVINGS_INTEREST, JOIN_GRANT, ANIMAL_SALES, GOAL_GIFT,
            SHOP_SALES, FUND_SALES, INSURANCE_PAYOUT, REQUEST_PAY, DAILY_GOAL,
            STORY_PAY, READER_PHOTO, FAMILY_GIFT, FAIR_PRIZE, FARES_EARNED,
            -> FlowClass.FAUCET

            WHOLESALE_BUY, SALES_TAX, RENT, PERMITS, ANIMALS, FEED_AND_SEED, UPGRADES, LOAN_INTEREST, LOAN_REPAY, HILOT,
            OTHER, LAND_TAX, REPAIRS, BOARD_FEE, MEALS, FARES, SMELTING, INSURANCE_PREMIUM, FURNITURE,
            JEWELRY, PETS, FAMILY, SCHOOL_FEE, PANTRY, DONATION, FIESTA, FINE, HELPER_WAGES, VEHICLES, FUEL, LEASE,
            MATERIALS, COURSES, UPKEEP,
            -> FlowClass.SINK

            PLAYER_TO_PLAYER, BOARD_PURCHASES, CONTRACT_PENALTY, CONTEST_PRIZE, FESTIVAL_STALL_RENT,
            PROJECT_FUNDING, HONORARIUM, SKIM, BOUNDARY,
            -> FlowClass.TRANSFER
        }
}

/**
 * The flows the Village Fund takes in each night (CTL-703): rent, taxes, permits, the board's fees and festival stall
 * rent (CTL-926).
 */
val FUND_INCOME: Set<MoneyFlow> = setOf(
    MoneyFlow.RENT,
    MoneyFlow.SALES_TAX,
    MoneyFlow.LAND_TAX,
    MoneyFlow.PERMITS,
    MoneyFlow.BOARD_FEE,
    MoneyFlow.FESTIVAL_STALL_RENT,
)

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
 * The money a player has: cash, savings and what the marketplace board holds for their buy orders, less debt to the
 * Village Fund. Every [MoneyFlow] changes it by exactly its amount, so a day's flows sum to the day's change in it.
 */
val Player.money: Long get() = cash + savings + boardCash - debt

/** The loan principal still to repay (0 without a loan). [money] less this changes by every non-principal flow. */
val Player.loanLeft: Long get() = loan?.principalLeft ?: 0

/**
 * What player [playerId] is worth (Design Review M3): cash + savings + goods at today's wholesale sell quote (by
 * quality; goods the market doesn't trade count 0) + assets at [Tunables.assetResalePercent] of what they cost
 * (animals, every [Upgrade] owned and the furniture bought, [Furnishings.bought]; and a vehicle at [VehicleTunables.valuePercent] of its price, CTL-1001; the starting coop, pen, house and tier 1 tools were never bought, so they count 0) − loan
 * principal still owed − debt. Goods and money on the marketplace board are still the player's and count the same,
 * and so do the goods in the house's chests (CTL-888).
 */
fun GameState.netWorth(playerId: String): Long {
    val player = player(playerId)
    val t = tunables
    val onBoard = board.filter { it.playerId == playerId }.groupBy { it.itemId }
        .mapValues { (_, orders) -> orders.flatMap { it.goods } }
    val goods = (player.inventory.batches.keys + player.storage.batches.keys + onBoard.keys).sumOf { itemId ->
        val stock = wholesaleStock[itemId] ?: return@sumOf 0L
        val batches = player.inventory.batches[itemId].orEmpty() + player.storage.batches[itemId].orEmpty() +
            onBoard[itemId].orEmpty()
        t.valueOf(batches, Wholesale.sellPrice(t, population, itemId, stock)) // silver and gold count for more
    }
    val paid = player.animals.sumOf {
        if (it.kind == AnimalKind.CHICKEN) t.livestock.chickPrice else t.livestock.pigletPrice
    } +
        Upgrade.entries.filter { player.owns(it) }.sumOf { t.price(it) } + player.furniture.bought(t)
    // A vehicle counts at its own share of the price (CTL-1001, VehicleTunables.valuePercent), not the assets' resale.
    val vehicle = t.vehiclesValue(player)
    // A piece built at a workbench counts at the Trades sell share of its base price (CTL-1017), not as bought.
    val built = player.furniture.builtValue(t)
    return player.cash + player.savings + player.boardCash + goods + paid * t.assetResalePercent / 100 + vehicle +
        built - player.loanLeft - player.debt
}

/** Adds [amount] pesos of [kind] to today's and the season's totals. */
internal fun Player.flow(kind: MoneyFlow, amount: Long): Player {
    if (amount == 0L) return this
    return copy(
        flowsToday = flowsToday + (kind to (flowsToday[kind] ?: 0) + amount),
        flowsSeason = flowsSeason + (kind to (flowsSeason[kind] ?: 0) + amount),
    )
}
