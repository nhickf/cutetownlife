package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Every tunable number of the engine, with the design doc's values as defaults ([Balance.DEFAULT]). A world carries
 * its own ([GameState.tunables], saved with it, so a server keeps the numbers it was created with) and the engine
 * reads numbers only from there. Each field's name is its stable name for what-if overrides ([withOverrides]); a
 * value is written as the field's JSON: a [Clock] as minutes since 05:00, a [Cost] as `{"minutes":…,"stamina":…}`.
 *
 * The constructor has 0 of the JVM's 255 argument slots left ([CONSTRUCTOR_SLOTS_LEFT], CTL-609: a Long takes two);
 * families of numbers live in nested groups ([haggling], [eating], [livestock], [goals], [fishing], [mining],
 * [calendar], [insurance], [house], [furniture], [friendship], [requests], [daily], [boardBrains], [contest], [cooking], [storage], [festivalFood], [relationships], [pets], [family], [festivalStalls], [government], [photos], [drama], [helpers]), which take
 * one slot each.
 */
@Serializable
data class Tunables(
    /** Going to bed between midnight and 02:00 wakes the player with this much stamina instead of the maximum. */
    val lateSleepStamina: Int = 90,
    /** After passing out, resting is free and wakes with this much stamina. */
    val restStamina: Int = 70,
    /**
     * After passing out, the healer charges this many thousandths of net worth (rounded half up), at least
     * [healerMinFee] and at most [healerMaxFee] (Design Review M4: 1%).
     */
    val healerFeePermille: Int = 10,
    /** The least the healer charges, whatever the player is worth. */
    val healerMinFee: Long = 100,
    /** The most the healer ever charges. */
    val healerMaxFee: Long = 1_500,
    /** After passing out, the healer wakes the player with this much stamina (Design Review M4). */
    val healerWakeStamina: Int = 90,
    /** A new farmer's cash. */
    val farmerStartingCash: Long = 2_500,
    /** A new farmer's leased plots. Other roles start with none. */
    val farmerStartingPlots: Int = 4,
    /** Off-season (the season isn't the crop's best): days needed in percent, rounded up. */
    val offSeasonGrowPercent: Int = 150,
    /** Off-season yield in percent, rounded half up to whole units. */
    val offSeasonYieldPercent: Int = 70,
    /** The farmer's core perk: days needed in percent, rounded down, at least 1. Applied after the season. */
    val farmerGrowPercent: Int = 90,
    /**
     * Days each crop needs in its best season, by item id (the catalog's `growDays`, which this replaces in the
     * engine). Design Review B7: fast vegetables, slow staples (rice 26 days, Rainy into Typhoon; corn 20).
     */
    val cropGrowDays: Map<String, Int> = mapOf(
        ItemIds.RICE to 26,
        ItemIds.TOMATO to 4,
        ItemIds.EGGPLANT to 5,
        ItemIds.CABBAGE to 3,
        ItemIds.CORN to 20,
        ItemIds.CARROT to 4,
        ItemIds.PUMPKIN to 8,
    ),
    /**
     * Kilos (or pieces) one plot of each crop yields per harvest in its best season, by item id (the catalog's
     * `yieldKgPerPlot`, which this replaces in the engine). Off-season yields take [offSeasonYieldPercent].
     */
    val cropYieldKg: Map<String, Long> = mapOf(
        // Back-solved (CTL-310, Design Review B1): every crop earns the same at base price per plot-day in its best
        // season, so the slow staples' one harvest is worth their wait (B7), scaled to 140% so an extra tomato plot
        // pays back its lease in 7.5 days (the 5-10 band's middle) at Farming 1.
        ItemIds.RICE to 252,
        ItemIds.TOMATO to 25,
        ItemIds.EGGPLANT to 22,
        ItemIds.CABBAGE to 25,
        ItemIds.CORN to 183,
        ItemIds.CARROT to 29,
        ItemIds.PUMPKIN to 67,
    ),
    /** Every crop's yield in percent of [cropYieldKg] (100: the table as it is), for sweeps and solves. */
    val cropYieldPercent: Int = 100,
    /** Leasing one more plot at the Village Hall costs this once ([MoneyFlow.UPGRADES]). */
    val plotLeasePrice: Long = 1_500,
    /** Rent per leased plot per season, charged on the season's first night ([MoneyFlow.RENT]). */
    val plotRentPerSeason: Long = 275,
    /** A player leases at most this many plots in a village, × the size factor (the starting plots count). */
    val villagePlotCap: Int = 12,
    /** ...in a town (stored for promotion, later). */
    val townPlotCap: Int = 20,
    /** ...in a city (stored for promotion, later). */
    val cityPlotCap: Int = 30,
    /** A harvest's chance of silver: this percent... */
    val silverBasePercent: Int = 5,
    /** ...plus this percent a Farming level. */
    val silverPerLevelPercent: Int = 3,
    /** A harvest can be gold from this Farming level... */
    val goldFromLevel: Int = 3,
    /** ...with this percent chance there... */
    val goldFirstPercent: Int = 1,
    /** ...rising evenly to this percent at Farming 10. */
    val goldMaxPercent: Int = 15,
    /** Silver goods sell for this percent of normal, at the stall and the wholesale market. */
    val silverPricePercent: Int = 125,
    /** Gold goods sell for this percent of normal. */
    val goldPricePercent: Int = 150,
    /** An early harvest (only while a typhoon or super typhoon is announced) needs this much of the growth done. */
    val earlyHarvestMinGrowthPercent: Int = 50,
    /**
     * ...or this much while a super typhoon is announced (CTL-837, the PO's decision on PR #232): the super typhoon
     * takes 70%, so a younger crop is worth picking at the same 60% yield.
     */
    val superEarlyHarvestMinGrowthPercent: Int = 25,
    /** ...and gives this percent of the crop's yield, rounded half up (Design Review B8). */
    val earlyHarvestYieldPercent: Int = 60,
    /**
     * What the village eats per day, in units, for each good the wholesale market trades, at [basePopulation]
     * residents. Demand follows the population ([dailyDemand]).
     */
    val villageDemand: Map<String, Long> = mapOf(
        ItemIds.RICE to 120,
        ItemIds.TOMATO to 100,
        ItemIds.EGGPLANT to 80,
        ItemIds.CABBAGE to 90,
        ItemIds.CORN to 70,
        // Animal products (CTL-308): sold at the stall and traded at the wholesale market like produce.
        ItemIds.EGG to 240,
        ItemIds.CHICKEN_MEAT to 25,
        ItemIds.PORK to 35,
        // Fish (CTL-701, Design Review F1): sold at the stall, the board and the wholesale market like produce.
        ItemIds.TILAPIA to 40,
        ItemIds.MILKFISH to 25,
        ItemIds.ROUND_SCAD to 25,
        ItemIds.SQUID to 10,
        ItemIds.CRAB to 6,
        ItemIds.TUNA to 10,
    ),
    /** The residents the village demand table is for, and a 1-human village's starting population. */
    val basePopulation: Int = 120,
    /** The village's population ceiling per unit of size factor (1 human: 300, 8: 1,000). */
    val villageCeilingPerFactor: Int = 300,
    /** The town's ceiling per unit of size factor, stored for promotion (later). */
    val townCeilingPerFactor: Int = 1_000,
    /** The city's ceiling per unit of size factor, stored for promotion (later). */
    val cityCeilingPerFactor: Int = 3_000,
    /** A human counts towards the size factor with an action in this many days before a season's first night. */
    val activeHumanDays: Int = 28,
    /** Natural growth needs the season's average prosperity at least this high (0–100). */
    val growthProsperityMin: Int = 70,
    /** Growth at that prosperity, in tenths of a percent of the population a season (10 = 1%). */
    val growthMinPermille: Int = 10,
    /** Growth at prosperity 100, in tenths of a percent (30 = 3%); linear in between, rounded down. */
    val growthMaxPermille: Int = 30,
    /** "Goods at fair prices": a good's day price counts as fair within this percent of base... */
    val fairPriceLowPercent: Int = 85,
    /** ...up to this percent. */
    val fairPriceHighPercent: Int = 115,
    /** Residents a finished small project adds, per unit of size factor. */
    val smallProjectResidents: Int = 10,
    /** Residents a finished medium project adds, per unit of size factor. */
    val mediumProjectResidents: Int = 20,
    /** Residents a finished big project adds, per unit of size factor. */
    val bigProjectResidents: Int = 40,
    /** A late joiner gets this percent of the median net worth of the players already in the world, as cash... */
    val joinGrantPercent: Int = 25,
    /** ...but at most this much. */
    val joinGrantMax: Long = 50_000,
    /** The wholesale market's normal stock R, in percent of a day's village demand (1.2 days). */
    val normalStockPercent: Int = 120,
    /** Each night the wholesale stock moves this percent of the way back to R (rounded half up). */
    val stockDriftPercent: Int = 30,
    /** The wholesale market takes its last trade before this time (it opens before anyone wakes). */
    val wholesaleCloses: Clock = Clock.at(10, 0),
    /**
     * The wholesale market sells to players for this percent above its middle price (Design Review E4: 12, was 5),
     * so buying and reselling the same good loses about twice this.
     */
    val wholesaleBuySurchargePercent: Int = 12,
    /** ...and buys from players for this percent below it (Design Review E4: 12, was 5). */
    val wholesaleSellDiscountPercent: Int = 12,
    /**
     * Wholesale buys are priced by the buyer's own hour (Design Review B4): from this time they cost
     * [earlyBuySurchargePercent] more...
     */
    val wholesaleEarlyFrom: Clock = Clock.at(6, 0),
    /** ...the surcharge from [wholesaleEarlyFrom], in percent... */
    val earlyBuySurchargePercent: Int = 5,
    /** ...and from this time until closing, [lateBuySurchargePercent] more (in place of the early surcharge). */
    val wholesaleLateFrom: Clock = Clock.at(8, 0),
    /** The late-hours surcharge on wholesale buys, in percent. */
    val lateBuySurchargePercent: Int = 10,
    /** A new vendor's cash; the vendor also starts with a stall lease (Design Review E1: ₱2,000). */
    val vendorStartingCash: Long = 2_000,
    /** The vendor's core perk: regulars at the start of the game. */
    val vendorStartingRegulars: Int = 10,
    /** The vendor's core perk: this many percent more buyers, applied to the vendor's weight in every wave. */
    val vendorBuyerBonusPercent: Int = 5,
    /**
     * NPC vendors compete (Design Review B2): at each buyer wave's start they bring stock until theirs on display is
     * clamp(D − L, this percent of D, D), where D is the wave's demand and L the players' effective stock still
     * unsold. They sell at Fair and never take stock away.
     */
    val npcFloorPercent: Int = 25,
    /** A player's effective listing of a good: at most this percent of what they sold of it yesterday... */
    val effectiveListingPercent: Int = 150,
    /** ...but never less than this allowance (units)... */
    val displayAllowance: Long = 20,
    /** ...and never more than the stall cap (units), per player, good and day (Design Review E1: 35). */
    val stallCap: Long = 35,
    /** Per-good allowances, by item id, in place of [displayAllowance] (none by default). */
    val displayAllowanceByGood: Map<String, Long> = emptyMap(),
    /** Per-good stall caps, by item id, in place of [stallCap] (none by default). */
    val stallCapByGood: Map<String, Long> = emptyMap(),
    /** The day's demand multipliers (only the storm's today) multiply, capped at this percent (2.0×). */
    val maxDemandMultiplierPercent: Int = 200,
    /** The day's stall buyers, in order. Shares add up to 100% of village demand. */
    val buyerWaves: List<BuyerWave> = listOf(
        BuyerWave(Clock.at(6, 0), Clock.at(10, 0), sharePercent = 50),
        BuyerWave(Clock.at(10, 0), Clock.at(15, 0), sharePercent = 20),
        BuyerWave(Clock.at(15, 0), Clock.at(19, 0), sharePercent = 30),
    ),
    /**
     * The NPC household budget (Design Review E5): what one resident spends at the stalls a day, before the wage
     * index and the day's multipliers ([householdBudget]). Just above the village's basket at base prices, so it binds
     * only when prices rise: ₱412.58 a resident, ₱415, until fish joined the demand (CTL-701: +₱185.00, so ₱597.58 and
     * ₱600). The CTL-405 back-solve found no value (₱25–1,000) that puts the money supply in its band: the PO sets it.
     */
    val householdSpendPerResident: Long = 600,
    /** Every stall price in percent of the reference price's formula (100: as it is), for what-ifs and events. */
    val stallPricePercent: Int = 100,
    /** The goods households buy first from each wave's budget (needs); the rest share what is left. */
    val householdStaples: List<String> = listOf(ItemIds.RICE, ItemIds.CORN, ItemIds.EGG),
    /** The Cheap tier's price, in percent of the day's retail reference price. */
    val cheapPricePercent: Int = 88,
    /** The Premium tier's price, in percent of the day's retail reference price. */
    val premiumPricePercent: Int = 115,
    /** A seller's buyer weight falls with price as `priceMultiplier^-priceWeightExponent` (the prototype's 4). */
    val priceWeightExponent: Int = 4,
    /** A seller's buyer weight grows as `1 + regulars / regularsWeightDivisor` (the prototype's 60). */
    val regularsWeightDivisor: Int = 60,
    /** A player never has more regulars than this. */
    val maxRegulars: Int = 60,
    /** Sales tax on stall income, in percent (rounded half up). */
    val salesTaxPercent: Int = 2,
    /** Stall rent, charged every night to each player with a stall lease. Unpaid rent becomes debt. */
    val stallRent: Long = 100,
    /** After this many nights of unpaid rent the stall is suspended until the debt is paid. */
    val suspendAfterUnpaidDays: Int = 3,
    /** An ice box keeps goods this many days longer before they spoil. */
    val iceBoxExtraDays: Int = 2,
    /** The ice box's price at the Hardware Store. */
    val iceBoxPrice: Long = 4_000,
    /**
     * The stall display's price at the Hardware Store (CTL-501, the PO's ₱1,200: a first-season choice that pays
     * back within the season for a vendor alone).
     */
    val stallDisplayPrice: Long = 1_200,
    /** A stall with the display weighs this percent with buyers (115: × 1.15). */
    val stallDisplayWeightPercent: Int = 115,
    /** The Hardware Store opens at this time... */
    val hardwareOpens: Clock = Clock.at(8, 0),
    /** ...and closes at this time: a visit must end by then. */
    val hardwareCloses: Clock = Clock.at(18, 0),
    // Things to spend on (Design Review E2, CTL-407): tools, upkeep, the house upgrade, land tax.
    /** A tier 1 tool (everyone starts with a watering can and a hoe) counts as this much: repairs and property. */
    val toolTier1Price: Long = 400,
    /** A tier 2 tool at the Hardware Store. */
    val toolTier2Price: Long = 800,
    /** A tier 2 tool's action costs this percent of the stamina (75: saves 25%), rounded half up. */
    val toolTier2StaminaPercent: Int = 75,
    /** A tool's condition (0–100) drops this much per use (0: tools never wear). */
    val toolWearPerUse: Int = 1,
    /** Below this condition a tool is worn... */
    val wornToolBelow: Int = 50,
    /** ...and its action costs this percent of the stamina (120: +20%), rounded half up. */
    val wornToolStaminaPercent: Int = 120,
    /** A repair costs this percent of the tool's tier price (rounded half up) and restores it to 100. */
    val toolRepairPercent: Int = 10,
    /** House upgrade 1 at the Hardware Store. */
    val houseUpgrade1Price: Long = 25_000,
    /** ...adds this much max stamina... */
    val houseUpgrade1Stamina: Int = 10,
    /** ...and keeps goods at home this many days longer before they spoil (on top of the ice box). */
    val houseUpgrade1ExtraDays: Int = 1,
    /** What the starter house counts for in property value (it was never bought, so not in net worth). */
    val starterHouseValue: Long = 20_000,
    /**
     * Land tax per season in thousandths of the property value (10 = 1%), rounded half up, charged on the
     * season's last night ([MoneyFlow.LAND_TAX]); unpaid, it becomes debt like plot rent.
     */
    val landTaxPermille: Int = 10,
    /** What an asset counts for in net worth, in percent of what it cost (Design Review M3: 80% buy-back). */
    val assetResalePercent: Int = 80,
    /** The marketplace board's listing fee, in percent of an order's value, paid when it is posted (CTL-408). */
    val boardFeePercent: Int = 3,
    /** A board order stays up at most this many days (the board offers 1, 3 and 7). */
    val boardMaxDays: Int = 7,
    /**
     * A board order's price is at least this percent of the good's wholesale midpoint ([wholesaleMidPrice]) at the
     * poster's hour... (CTL-410: half to twice the wholesale price, so a player can't feed an alt account)
     */
    val boardMinPricePercent: Int = 50,
    /** ...and at most this percent of it. */
    val boardMaxPricePercent: Int = 200,
    /** A supply contract (CTL-511) runs at least this many nights... */
    val contractMinDays: Int = 7,
    /** ...and at most this many. */
    val contractMaxDays: Int = 28,
    /** A contract's first delivery is at most this many days after it is signed. */
    val contractMaxStartDays: Int = 28,
    /** A short delivery pays the buyer this percent of the missing units' value. */
    val contractPenaltyPercent: Int = 20,
    /** A player has at most this many contracts, offered or signed, as the seller, and as many as the buyer. */
    val maxContractsPerPlayer: Int = 3,
    /** The smallest part of an offer a player may sign (CTL-513), in kg a night; the rest stays open. */
    val contractMinPartKg: Long = 2,
    /** The chance of rain tomorrow, in percent, by the season of the day the weather is rolled for. */
    val rainChancePercent: Map<Season, Int> = mapOf(
        Season.DRY to 10,
        Season.RAINY to 60,
        Season.TYPHOON to 70,
        Season.COOL to 30,
    ),
    /**
     * Storms landing per season in a normal year, in tenths (25 = 2.5 a season), by the season of the landing day.
     * Each day's chance is this / 280; a day has at most one storm. Super typhoon: about once a year, sometimes none.
     */
    val stormTenthsPerSeason: Map<Season, Map<StormStrength, Int>> = mapOf(
        Season.RAINY to mapOf(StormStrength.STORM to 25),
        Season.TYPHOON to mapOf(
            StormStrength.STORM to 20,
            StormStrength.TYPHOON to 25,
            StormStrength.SUPER_TYPHOON to 10,
        ),
    ),
    /**
     * Each night rolls the weather (rain, then a storm) for the day this many days ahead, so a storm is announced
     * this many days before the morning it lands (Design Review B3).
     */
    val weatherDaysAhead: Int = 3,
    /** The yield a landfall takes from crops still in the field, in percent (a range is rolled per storm). */
    val stormCropLossPercent: Map<StormStrength, PercentRange> = mapOf(
        StormStrength.STORM to PercentRange(10, 15),
        StormStrength.TYPHOON to PercentRange(30, 50),
        StormStrength.SUPER_TYPHOON to PercentRange(70, 70),
    ),
    /** What a landfall does to every animal's happiness. */
    val stormHappiness: Map<StormStrength, Int> = mapOf(
        StormStrength.STORM to -10,
        StormStrength.TYPHOON to 0,
        StormStrength.SUPER_TYPHOON to -40,
    ),
    /** On a storm day the stall market gets this percent of its usual buyers. */
    val stormBuyerPercent: Int = 80,
    /** A typhoon leaves this percent of the wholesale market's vegetable stock (rounded half up). */
    val typhoonVegetableStockPercent: Int = 70,
    /** Economy events (Design Review E3), the host setting: Normal, Low or Off (none rolled, no calendar effects). */
    val economyEvents: EventFrequency = EventFrequency.NORMAL,
    /**
     * Each rolled kind's chance at a season's roll on Normal, in percent (a drought only for a Dry season, a bumper
     * harvest only for the season after a Rainy one).
     */
    val eventChancePercent: Map<EconomyEventKind, Int> = mapOf(
        EconomyEventKind.FUEL_HIKE to 25,
        EconomyEventKind.CONFLICT_OVERSEAS to 10,
        EconomyEventKind.DROUGHT to 33,
        EconomyEventKind.BUMPER_HARVEST to 30,
        EconomyEventKind.ANIMAL_DISEASE to 8,
    ),
    /** On Low, each kind's [eventChancePercent] × this percent. */
    val lowEventChancePercent: Int = 50,
    /** Each rolled kind is announced in the news this many days before it starts. */
    val eventNoticeDays: Map<EconomyEventKind, Int> = mapOf(
        EconomyEventKind.FUEL_HIKE to 3,
        EconomyEventKind.CONFLICT_OVERSEAS to 5,
        EconomyEventKind.DROUGHT to 7,
        EconomyEventKind.BUMPER_HARVEST to 2,
        EconomyEventKind.ANIMAL_DISEASE to 3,
    ),
    /** How many days each kind of event runs (a festival and inflation are one-day calendar effects). */
    val eventDays: Map<EconomyEventKind, Int> = mapOf(
        EconomyEventKind.FUEL_HIKE to 14,
        EconomyEventKind.CONFLICT_OVERSEAS to 21,
        EconomyEventKind.DROUGHT to 14,
        EconomyEventKind.BUMPER_HARVEST to 7,
        // CTL-411: 14 → 7, CTL-409's back-solve (the longest with no careful butcher losing a season to it).
        EconomyEventKind.ANIMAL_DISEASE to 7,
        EconomyEventKind.FESTIVAL_BOOM to 1,
        EconomyEventKind.INFLATION to 1,
    ),
    /** Each rolled kind's strength (its headline percent, [EconomyEventKind]), rolled in this range per event. */
    val eventStrengthPercent: Map<EconomyEventKind, PercentRange> = mapOf(
        EconomyEventKind.FUEL_HIKE to PercentRange(15, 30),
        EconomyEventKind.CONFLICT_OVERSEAS to PercentRange(10, 20),
        EconomyEventKind.DROUGHT to PercentRange(20, 20),
        EconomyEventKind.BUMPER_HARVEST to PercentRange(50, 50),
        EconomyEventKind.ANIMAL_DISEASE to PercentRange(40, 40),
    ),
    /**
     * The calendar's numbers (CTL-821): paydays' demand. The festival days themselves are core:model's `Calendar`
     * (code, not save data). Nested, as above.
     */
    val calendar: CalendarTunables = CalendarTunables(),
    /** A festival day puts the NPC household budget and demand at 100 + this percent. */
    val festivalBoostPercent: Int = 50,
    /** Inflation on day 1 of each year after the first, in percent. */
    val inflationPercent: Int = 4,
    /** An animal disease affects each livestock-permit holder with this chance, in percent. */
    val diseaseAffectedPercent: Int = 50,
    /** The share of the fuel index's rise that reaches the wholesale market's buy price, in percent. */
    val fuelWholesalePassPercent: Int = 50,
    /** A conflict overseas puts rice demand at this percent. */
    val conflictRiceDemandPercent: Int = 130,
    /** ...and the NPC household budget at this percent. */
    val conflictBudgetPercent: Int = 90,
    /** A butcher stocks up to this many days of feed while a fuel hike is announced (its one rule). */
    val fuelHikeFeedDays: Int = 14,
    /** The vegetables a drought's harvest loss applies to (the staples rice and corn are spared). */
    val droughtCrops: List<String> =
        listOf(ItemIds.TOMATO, ItemIds.EGGPLANT, ItemIds.CABBAGE, ItemIds.CARROT, ItemIds.PUMPKIN),
    /**
     * The livestock numbers (CTL-609): the butcher's start, permit, animal prices, coop and pen, feed and yields.
     * Nested, as [haggling] is; a what-if names one as `livestock.chickPrice`.
     */
    val livestock: LivestockTunables = LivestockTunables(),
    /**
     * A grown animal sold live pays this percent of its meat at today's wholesale sell price (CTL-315): half, so
     * butchering and selling the meat keeps about twice the profit.
     */
    val liveSaleSharePercent: Int = 50,
    /** A newly bought animal's happiness. */
    val startingHappiness: Int = 50,
    /** Happiness gained on a fed day. */
    val fedDayHappiness: Int = 10,
    /** Happiness lost on an unfed day (negative). */
    val unfedDayHappiness: Int = -20,
    /** A new worker's cash. */
    val workerStartingCash: Long = 1_500,
    /**
     * A 4-hour side-job shift's rate below [foremanLaborLevel] (Design Review M1), before the wage index. CTL-830:
     * 280 → 375 (+34%), so the careful worker's day lands in Roles even's band (it read ₱1,126 against ₱1,515).
     */
    val shiftRate: Long = 375,
    /** The foreman's rate, from [foremanLaborLevel]; no other Labor level raises the rate. CTL-830: 400 → 535 (+34%). */
    val foremanRate: Long = 535,
    /** The Labor level from which a player works as foreman. */
    val foremanLaborLevel: Int = 4,
    /** At most this many side-job shifts a day per player (Design Review M1). */
    val maxShiftsADay: Int = 2,
    /** The mini-game bonus on shift pay, in percent: 0 until mini-games exist (Design Review M2). */
    val miniGameBonusPercent: Int = 0,
    /** The mini-game bonus never goes above this, in percent. */
    val miniGameBonusMaxPercent: Int = 20,
    /** The worker's perk: their first business permit costs this percent of its price (rounded half up). */
    val workerFirstPermitPercent: Int = 50,
    /** The worker's core perk: shifts pay this many percent more (rounded half up; 19, the smallest passing Roles even in events-all, CTL-851). */
    val workerPayBonusPercent: Int = 19,
    /** From this Labor level a shift costs [laborShiftStaminaPercent] of its stamina. */
    val laborStaminaLevel: Int = 2,
    /** A shift's stamina at [laborStaminaLevel] and above, in percent (rounded half up). */
    val laborShiftStaminaPercent: Int = 90,
    /** When each side job's shifts may start. */
    val shiftStarts: Map<Job, List<Clock>> = mapOf(
        Job.PORTER to listOf(Clock.at(5, 0)),
        Job.CONSTRUCTION to listOf(Clock.at(7, 0), Clock.at(13, 0)),
        Job.DELIVERY to (10..16).map { Clock.at(it, 0) },
        Job.CORNER_STORE to listOf(Clock.at(8, 0), Clock.at(14, 0)),
    ),
    /** XP each activity gives per unit (per plot, animal fed, egg collected, unit sold, shift…), in its skill. */
    val xpPerAction: Map<XpAction, Long> = mapOf(
        // Back-solved (CTL-318, Design Review B5) so a focused careful actor of each core role earns 110–130 XP a
        // day in its core skill over days 1–28; one value per skill's actions, the ticket's fixed ones kept.
        // Re-solved in CTL-832: the farmer read 223 XP a day at 15; 8 (all three kept equal) reads 118.
        XpAction.PLANT to 8,
        XpAction.WATER to 8,
        XpAction.HARVEST to 8,
        // Re-solved in CTL-308: with sellable products the butcher keeps feeding and collecting all season.
        // Re-solved in CTL-830: the pen for 4 pigs put the butcher at 138 XP a day (145 on the starter kit); FEED
        // 6 → 5 and BUTCHER 60 → 40 put it back at 122 (127), a pig cycle still 160 XP against 2 x 60 before.
        XpAction.FEED to 5,
        XpAction.COLLECT to 6,
        XpAction.BUTCHER to 40,
        // Re-solved in CTL-402: the stall cap of 35 shows fewer units, so the vendor's 11 fell to 106 XP a day.
        // Re-solved in CTL-604: haggles now pay HAGGLE (149 XP a day at 14); 8 puts the vendor back at 121.
        XpAction.STOCK_STALL to 8,
        XpAction.SELL to 1,
        XpAction.HAGGLE to 5,
        XpAction.WHOLESALE_TRADE to 1,
        XpAction.SHIFT to 47,
        // Fishing (CTL-701): a cast that nothing bit pays 1 (F1); a fish 13, so 12 casts at 60% bites come to about
        // 120 XP a day with the core bonus. CTL-702 back-solves it with the fisher brain.
        // Re-solved in CTL-832: the fisher read 148 XP a day at 13; 10 reads 115 (11 would read 126).
        XpAction.CAST to 1,
        XpAction.CATCH to 10,
        // Mining (CTL-703): per swing; 15 swings come to about 120 XP. CTL-704 back-solves it with the miner brain.
        XpAction.MINE to 8,
    ),
    /** The same activity gives full XP this many times a day; after that, [repeatXpPercent] for the rest of the day. */
    val fullXpRepeatsADay: Int = 30,
    /** XP for an activity repeated more than [fullXpRepeatsADay] times in a day, in percent. */
    val repeatXpPercent: Int = 50,
    /** Automated work (helpers, machines) pays this percent of the XP of the actions it replaces. */
    val automatedXpPercent: Int = 50,
    /** XP in the core skill a new player starts with on day 1 (Design Review B5): enough with the day's for level 2. */
    val tutorialBonusXp: Int = 50,
    /** A role's core skill earns this many percent more XP (XP rounds down only when shown or compared). */
    val coreSkillXpBonusPercent: Int = 25,
    /** A good result: a stall listing that sold at the Premium tier gives this much Business XP that night. */
    val premiumSaleXp: Int = 5,
    /** From this Business level the wholesale market sells to the player for [haggleDiscountPercent] less. */
    val haggleBusinessLevel: Int = 2,
    /** Haggling: how much less a wholesale buy costs, in percent. */
    val haggleDiscountPercent: Int = 5,
    /**
     * Stall haggling's numbers (Design Review N2, CTL-604), one tunable: the constructor has few of the JVM's 255
     * argument slots left (a Long takes two), so new groups of numbers come nested. A what-if sets a field as
     * `haggling.chancePercent`, or the whole group as a JSON object.
     */
    val haggling: HaggleTunables = HaggleTunables(),
    /** Eating's numbers (Design Review M4, CTL-606): the meal cap, the eatery's hours and menu. Nested, as above. */
    val eating: EatingTunables = EatingTunables(),
    /** The first-season goals and their gift (CTL-607, CTL-609). Nested, as above. */
    val goals: GoalTunables = GoalTunables(),
    /** Fishing's numbers (CTL-701, Design Review F1): casts, rods, bait, spots, traps, the deep sea. Nested, as above. */
    val fishing: FishingTunables = FishingTunables(),
    /**
     * Mining's numbers (CTL-703, Design Reviews F2, M12, M13): the quarry, the cave, cave-ins and the danger setting,
     * carrying, selling and smelting. Nested, as above.
     */
    val mining: MiningTunables = MiningTunables(),
    /** Crop insurance at the cooperative's bank window (CTL-843): premium, payout, the buy-by day. Nested, as above. */
    val insurance: InsuranceTunables = InsuranceTunables(),
    /** House upgrade 2 (CTL-828, D-804): its price and stamina. Nested, as above. */
    val house: HouseTunables = HouseTunables(),
    /** Furniture prices at the Hardware Store (CTL-854, D-805). Nested, as above. */
    val furniture: FurnitureTunables = FurnitureTunables(),
    /** Friendship with the villagers (CTL-862): hearts, talk, gifts, birthdays. Nested, as above. */
    val friendship: FriendshipTunables = FriendshipTunables(),
    /** The villagers' requests (CTL-865, D-903): how many, their goods, pay and due days. Nested, as above. */
    val requests: RequestTunables = RequestTunables(),
    /** Today's three goals (CTL-880): the pool, the rewards and the bonus. Nested, as above. */
    val daily: DailyGoalTunables = DailyGoalTunables(),
    /** The festival contests (CTL-867, D-901, D-902): hours, prizes, scores. Nested, as above. */
    val contest: ContestTunables = ContestTunables(),
    /** Cooking at the kitchen counter (CTL-886): a batch's minutes and stamina, XP, the recipes. Nested, as above. */
    val cooking: CookingTunables = CookingTunables(),
    /** The house's chests (CTL-888): slots a placed chest adds to storage. Nested, as above. */
    val storage: StorageTunables = StorageTunables(),
    /** The festival food carts and the Refreshed boost (CTL-889): hours, menu, the boost. Nested, as above. */
    val festivalFood: FestivalFoodTunables = FestivalFoodTunables(),
    /** Heart events (CTL-894) and, later, dating: thresholds, minutes, points. Nested, as above. */
    val relationships: RelationshipTunables = RelationshipTunables(),
    /** The pet (CTL-907): treats, care, the find, neglect, the stray, the pet bed. Nested, as above. */
    val pets: PetTunables = PetTunables(),
    /** The family (CTL-915): days to a baby or an adoption, the fee, the most children, the child's bed. Nested, as above. */
    val family: FamilyTunables = FamilyTunables(),
    /** The festival stalls players rent (CTL-926): slots, rent, the buyers' pool, own goods. Nested, as above. */
    val festivalStalls: FestivalStallTunables = FestivalStallTunables(),
    /** The village government (CTL-932): town projects' terms and order, the fund's reserve, donations. Nested, as above. */
    val government: GovernmentTunables = GovernmentTunables(),
    /** The reporter's job and the Village Daily's pay (CTL-941): credibility, leads, tips, pay. Nested, as above. */
    val news: NewsTunables = NewsTunables(),
    /** The collection book's set bonuses (CTL-944): seeds, rare fish, mined finds, dishes. Nested, as above. */
    val collection: CollectionTunables = CollectionTunables(),
    /** Photo mode's album, stickers and frames (CTL-950): sizes and prices. Nested, as above. */
    val photos: PhotoTunables = PhotoTunables(),
    /** The world's drama settings and the incidents' numbers (CTL-956): theft, sickness, the door lock. Nested, as above. */
    val drama: DramaTunables = DramaTunables(),
    /** The helpers' wages and rules while a player is away from a server world (CTL-980). Nested, as above. */
    val helpers: HelperTunables = HelperTunables(),
    /** The cooperative opens for savings and loans at this time. */
    val cooperativeOpens: Clock = Clock.at(8, 0),
    /** The cooperative closes at this time: a visit must end by then. */
    val cooperativeCloses: Clock = Clock.at(17, 0),
    /** Savings interest per season, in percent of the lowest balance held that season (rounded down). */
    val savingsInterestPercent: Int = 2,
    /** The largest micro-loan, with a good credit score. */
    val maxLoan: Long = 5_000,
    /** A micro-loan's total interest, in percent of the principal, over its whole term. */
    val loanInterestPercent: Int = 5,
    /** A micro-loan is repaid in this many nightly payments (a loan keeps the term it was taken with). */
    val loanDays: Int = 28,
    /** A missed loan payment lowers the credit score by this much. */
    val missedPaymentCreditPenalty: Int = 1,
    /** A loan paid off with no payment missed raises the credit score by this much, up to 10 (PO, 2026-12-05). */
    val loanRepaidCreditBonus: Int = 1,
    /** Below this credit score the loan limit is [lowCreditLimitPercent] of [maxLoan]. */
    val goodCreditScore: Int = 7,
    /** The loan limit with a credit score below [goodCreditScore], in percent of [maxLoan]. */
    val lowCreditLimitPercent: Int = 50,
    /** Planting one plot (Design Review B6: every plot action is 5 minutes and 3 stamina). */
    val plantCost: Cost = Cost(minutes = 5, stamina = 3),
    /** Watering one plot. */
    val waterCost: Cost = Cost(minutes = 5, stamina = 3),
    /** Harvesting one plot (an early harvest costs the same). */
    val harvestCost: Cost = Cost(minutes = 5, stamina = 3),
    /** One trade at the wholesale market. */
    val wholesaleTradeCost: Cost = Cost(minutes = 10, stamina = 2),
    /** Putting one listing on the stall. */
    val stallSetupCost: Cost = Cost(minutes = 15, stamina = 3),
    /** Feeding every animal the player keeps: one action. */
    val feedAnimalsCost: Cost = Cost(minutes = 15, stamina = 5),
    /** One side-job shift: 4 hours and 25 stamina (less from Labor 2). */
    val shiftCost: Cost = Cost(minutes = 4 * 60, stamina = 25),
    /** Butchering one animal. */
    val butcherCost: Cost = Cost(minutes = 30, stamina = 10),
    /** Selling a grown animal live to the butcher shop. */
    val liveSaleCost: Cost = Cost(minutes = 5, stamina = 1),
    /** A purchase or a visit at the cooperative or the village hall (feed, a permit, an animal, savings, a loan). */
    val errandCost: Cost = Cost(minutes = 10, stamina = 0),
    // Play styles (CTL-304): how the simulator's casual and idle players play. The engine never reads these; they
    // live here so a sweep can try them like any other number.
    /** A casual player is in bed by this time: no action of theirs ends later. */
    val casualBedtime: Clock = Clock.at(14, 0),
    /** A casual player skips one day in this many (the day is rolled per player). */
    val casualSkipOneDayIn: Int = 7,
    /**
     * Brains (core:ai, CTL-312): an Easy neighbor buys an upgrade when its expected payback (price ÷ expected extra
     * profit a day) is within this many days...
     */
    val easyPaybackDays: Int = 15,
    /** ...a Normal neighbor (and every human bot) within this many; a Hard one within the days left in the season. */
    val normalPaybackDays: Int = 10,
    /** Brains buy by the shared purchase rule (false: as before CTL-312, for comparisons and starter-kit checks). */
    val brainPurchaseRule: Boolean = true,
    /** A brain's expected gains and daily costs are the average of its last this many days. */
    val brainHistoryDays: Int = 7,
    /** After a purchase, at least this many days of the brain's average costs stay in cash. */
    val reserveCostDays: Int = 7,
    /** A careful brain buys the house upgrade only with cash ≥ this percent of its price (on top of the reserve). */
    val carefulHouseCashPercent: Int = 150,
    /**
     * A farmer brain posts its harvest on the board for this many days (CTL-408): today and tomorrow, so a buyer who
     * plays before it today still finds the order tomorrow, and the goods come back before they spoil. 0: no brain
     * posts (CTL-409, for a run with the board switched off). Vendor and butcher brains post their buy orders for
     * the same days, for what they expect to need over them (CTL-501).
     */
    val brainOrderDays: Int = 2,
    /**
     * A butcher brain posts its fresh meat and eggs as sell orders on the board (CTL-411). Off by default (CTL-501):
     * it cost the butcher 16–19% of its pay per hour for under a point of trade between players.
     */
    val butcherPostsSellOrders: Boolean = false,
    /** How brains use the marketplace board beyond the numbers above (CTL-883). Nested, as [haggling]. */
    val boardBrains: BoardBrainTunables = BoardBrainTunables(),
    /**
     * Vendor and butcher brains offer supply contracts this many nights long (CTL-511) for what they used most last
     * week; 0: no brain offers one (a run without contracts).
     */
    val brainContractDays: Int = 14,
    /** ...for this percent of their average daily need of the good... */
    val brainContractSharePercent: Int = 80,
    /** ...starting this many days after the farmer could first harvest for it (planted the day it is signed)... */
    val brainContractSlackDays: Int = 2,
    /** ...and renew one on its last day when at least this percent of it was delivered. */
    val brainContractRenewPercent: Int = 90,
    /**
     * A vendor offers for this percent of its average day of a crop over the last week (CTL-518, was
     * [brainContractSharePercent], which the butcher's feed corn keeps)...
     */
    val vendorContractSharePercent: Int = 100,
    /**
     * ...and offers more of a crop it buys on contract (CTL-518) once its signed contracts cover less than this
     * percent of what it would offer now: the rest. 0: one contract a crop at a time, as before.
     */
    val brainContractTopUpPercent: Int = 100,
    /**
     * A vendor brain lists this many goods a day, the most profitable first (CTL-836; at least 1). 2: a buy (10 min)
     * and a stocking (15 min) each fit between 05:00 and 06:00. A what-if lever for the vendor's income, not the
     * stall's rule: the engine lets a player list any number of goods.
     */
    val vendorGoodsPerDay: Int = 2,
    /**
     * A brain gives its stall up when it knows nothing will be listed on it for this many nights, tonight included
     * (CTL-412), and takes it again when it has stock to list. 1: every night the stall would stand empty, since
     * taking it back costs only an errand and each idle night costs the stall rent.
     */
    val stallIdleDays: Int = 1,
    /** An Easy neighbor lists this percent of its stall listings one tier off... */
    val easyTierMistakePercent: Int = 25,
    /** ...a Normal one this percent (a Hard one none). */
    val normalTierMistakePercent: Int = 10,
    /** A Normal or Hard neighbor keeps this many days of its costs in cash and puts the rest in savings. */
    val savingsKeepDays: Int = 28,
    /** This percent of a casual player's stall listings go out one tier off (Cheap or Premium instead of Fair). */
    val casualTierMistakePercent: Int = 25,
    /** An idle player logs in one day in this many (the day is rolled per player). */
    val idlePlaysOneDayIn: Int = 7,
    /** An idle player's short morning: no action of theirs ends after this time. */
    val idleSessionEnds: Clock = Clock.at(10, 0),
) {
    /**
     * These numbers with [overrides] (tunable name → JSON value) applied; a map or list replaces the whole value.
     * A dotted name sets one field of a nested group or one entry of a map (`livestock.chickPrice`, `cropYieldKg.rice`)
     * and keeps the rest. An unknown name or a value of the wrong type throws an [IllegalArgumentException] that names
     * the valid ones.
     */
    fun withOverrides(overrides: Map<String, JsonElement>): Tunables {
        val unknown = overrides.keys.filter { it.substringBefore('.') !in NAMES }
        require(unknown.isEmpty()) { "Unknown tunable ${unknown.joinToString()}. Valid names: ${NAMES.joinToString()}" }
        val base = JSON.encodeToJsonElement(serializer(), this).jsonObject
        expand(base, overrides).forEach { (name, value) ->
            try {
                JSON.decodeFromJsonElement(serializer(), JsonObject(base + (name to value)))
            } catch (e: IllegalArgumentException) {
                // SerializationException, a bad number and a value class's own check (a Clock past 02:00) land here.
                throw IllegalArgumentException("Tunable $name can't be $value: it is ${typeOf(name)}", e)
            }
        }
        return JSON.decodeFromJsonElement(serializer(), JsonObject(base + expand(base, overrides)))
    }

    /** [overrides] with each dotted name folded into its group's whole value (from [overrides], else [base]). */
    private fun expand(base: JsonObject, overrides: Map<String, JsonElement>): Map<String, JsonElement> {
        val (dotted, plain) = overrides.entries.partition { '.' in it.key }
        val whole = plain.associate { it.key to it.value }
        val groups = dotted.groupBy { it.key.substringBefore('.') }.mapValues { (name, entries) ->
            val group = (whole[name] ?: base[name]) as? JsonObject
            require(group != null) { "Tunable $name has no fields or entries, so ${entries.first().key} can't be set" }
            JsonObject(group + entries.associate { it.key.substringAfter('.') to it.value })
        }
        return whole + groups
    }

    /** The values that differ from [Balance.DEFAULT], by name: what to print so a run can be reproduced. */
    fun changes(): Map<String, JsonElement> {
        val default = JSON.encodeToJsonElement(serializer(), Balance.DEFAULT).jsonObject
        return JSON.encodeToJsonElement(serializer(), this).jsonObject.filter { (name, value) ->
            default[name] != value
        }
    }

    companion object {
        /**
         * Argument slots left in the constructor (the JVM allows 255; TunablesSlotsTest measures it): a new Int or
         * group takes one, a new Long two. Past 0 the class doesn't load, so add numbers to a nested group instead.
         */
        const val CONSTRUCTOR_SLOTS_LEFT = 0

        private val JSON = Json { encodeDefaults = true }

        /** Every tunable's stable name, in declaration order. */
        @OptIn(ExperimentalSerializationApi::class)
        val NAMES: List<String> = serializer().descriptor.let { d -> List(d.elementsCount) { d.getElementName(it) } }

        @OptIn(ExperimentalSerializationApi::class)
        private fun typeOf(name: String): String = serializer().descriptor.let { d ->
            d.getElementDescriptor(d.getElementIndex(name)).serialName.substringAfterLast('.').removeSuffix("?")
        }
    }
}

/** An inclusive range of percents, rolled per event ([Tunables.stormCropLossPercent]). */
@Serializable
data class PercentRange(val from: Int, val to: Int) {
    operator fun contains(percent: Int): Boolean = percent in from..to
}
