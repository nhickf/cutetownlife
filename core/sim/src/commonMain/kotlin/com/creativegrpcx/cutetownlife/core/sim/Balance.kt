package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds

/** What one activity takes from the acting player: game [minutes] on the action clock and [stamina]. */
data class Cost(val minutes: Int, val stamina: Int)

/** One wave of stall buyers: [sharePercent] of a day's village demand shops between [start] and [end]. */
data class BuyerWave(val start: Clock, val end: Clock, val sharePercent: Int)

/**
 * Every tunable number of the engine in one place, so balancing changes one file. Values come from the design
 * doc's detailed tables; the bots in tools/sim-bots check them against the Balancing targets.
 */
object Balance {
    /** Stamina runs 0..[MAX_STAMINA]; a normal night's sleep refills it. */
    const val MAX_STAMINA = 100

    /** Going to bed between midnight and 02:00 wakes the player with this much stamina instead of the maximum. */
    const val LATE_SLEEP_STAMINA = 90

    /** After passing out, resting is free and wakes with this much stamina. */
    const val REST_STAMINA = 70

    /** After passing out, the healer charges this percent of cash (rounded half up), at most [HEALER_MAX_FEE]. */
    const val HEALER_FEE_PERCENT = 5

    /** The most the healer ever charges. */
    const val HEALER_MAX_FEE = 500L

    /** A new farmer's cash. */
    const val FARMER_STARTING_CASH = 2_500L

    /** A new farmer's leased plots. Other roles start with none. */
    const val FARMER_STARTING_PLOTS = 4

    /** Off-season (the season isn't the crop's best): days needed in percent, rounded up. */
    const val OFF_SEASON_GROW_PERCENT = 150

    /** Off-season yield in percent, rounded half up to whole units. */
    const val OFF_SEASON_YIELD_PERCENT = 70

    /** The farmer's core perk: days needed in percent, rounded down, at least 1. Applied after the season. */
    const val FARMER_GROW_PERCENT = 90

    /** What the village eats per day, in units, for each good the wholesale market trades. */
    val VILLAGE_DEMAND: Map<String, Long> = mapOf(
        ItemIds.RICE to 120,
        ItemIds.TOMATO to 100,
        ItemIds.EGGPLANT to 80,
        ItemIds.CABBAGE to 90,
        ItemIds.CORN to 70,
    )

    /** The wholesale market's normal stock R, in percent of a day's village demand (1.2 days). */
    const val NORMAL_STOCK_PERCENT = 120

    /** Each night the wholesale stock moves this percent of the way back to R (rounded half up). */
    const val STOCK_DRIFT_PERCENT = 30

    /** The wholesale market takes its last trade before this time (it opens before anyone wakes). */
    val WHOLESALE_CLOSES: Clock = Clock.at(10, 0)

    /** From this time until closing, buying at the wholesale market costs [LATE_BUY_SURCHARGE_PERCENT] more. */
    val WHOLESALE_LATE_FROM: Clock = Clock.at(8, 0)

    /** The late-hours surcharge on wholesale buys, in percent. */
    const val LATE_BUY_SURCHARGE_PERCENT = 10

    /** A new vendor's cash; the vendor also starts with a stall lease. */
    const val VENDOR_STARTING_CASH = 6_000L

    /** The vendor's core perk: regulars at the start of the game. */
    const val VENDOR_STARTING_REGULARS = 10

    /** The vendor's core perk: this many percent more buyers, applied to the vendor's weight in every wave. */
    const val VENDOR_BUYER_BONUS_PERCENT = 5

    /**
     * What NPC vendors bring (C), in percent of demand, at the Fair tier. They restock at the start of every buyer
     * wave with this share of that wave's demand, so over a day they bring this share of the village demand.
     */
    const val NPC_VENDOR_SHARE_PERCENT = 70

    /** The day's stall buyers, in order. Shares add up to 100% of village demand. */
    val BUYER_WAVES: List<BuyerWave> = listOf(
        BuyerWave(Clock.at(6, 0), Clock.at(10, 0), sharePercent = 50),
        BuyerWave(Clock.at(10, 0), Clock.at(15, 0), sharePercent = 20),
        BuyerWave(Clock.at(15, 0), Clock.at(19, 0), sharePercent = 30),
    )

    /** The Cheap tier's price, in percent of the day's retail reference price. */
    const val CHEAP_PRICE_PERCENT = 88

    /** The Premium tier's price, in percent of the day's retail reference price. */
    const val PREMIUM_PRICE_PERCENT = 115

    /** A seller's buyer weight falls with price as `priceMultiplier^-PRICE_WEIGHT_EXPONENT` (the prototype's 4). */
    const val PRICE_WEIGHT_EXPONENT = 4

    /** A seller's buyer weight grows as `1 + regulars / REGULARS_WEIGHT_DIVISOR` (the prototype's 60). */
    const val REGULARS_WEIGHT_DIVISOR = 60

    /** A player never has more regulars than this. */
    const val MAX_REGULARS = 60

    /** Sales tax on stall income, in percent (rounded half up). */
    const val SALES_TAX_PERCENT = 2

    /** Stall rent, charged every night to each player with a stall lease. Unpaid rent becomes debt. */
    const val STALL_RENT = 100L

    /** After this many nights of unpaid rent the stall is suspended until the debt is paid. */
    const val SUSPEND_AFTER_UNPAID_DAYS = 3

    /** An ice box keeps goods this many days longer before they spoil. */
    const val ICE_BOX_EXTRA_DAYS = 2

    /** The chance of rain tomorrow, in percent, by the season of the day the weather is rolled for. */
    val RAIN_CHANCE_PERCENT: Map<Season, Int> = mapOf(
        Season.DRY to 10,
        Season.RAINY to 60,
        Season.TYPHOON to 70,
        Season.COOL to 30,
    )

    /**
     * Storms landing per season in a normal year, in tenths (25 = 2.5 a season), by the season of the landing day.
     * Each day's chance is this / 280; a day has at most one storm. Super typhoon: about once a year, sometimes none.
     */
    val STORM_TENTHS_PER_SEASON: Map<Season, Map<StormStrength, Int>> = mapOf(
        Season.RAINY to mapOf(StormStrength.STORM to 25),
        Season.TYPHOON to mapOf(
            StormStrength.STORM to 20,
            StormStrength.TYPHOON to 25,
            StormStrength.SUPER_TYPHOON to 10,
        ),
    )

    /** A storm is announced at least this many days before the morning it lands. */
    const val STORM_MIN_LEAD_DAYS = 2

    /** ...and at most this many; each night rolls the landing day this many days after tomorrow. */
    const val STORM_MAX_LEAD_DAYS = 3

    /** The yield a landfall takes from crops still in the field, in percent (a range is rolled per storm). */
    val STORM_CROP_LOSS_PERCENT: Map<StormStrength, IntRange> = mapOf(
        StormStrength.STORM to 10..15,
        StormStrength.TYPHOON to 30..50,
        StormStrength.SUPER_TYPHOON to 100..100,
    )

    /** What a landfall does to every animal's happiness. */
    val STORM_HAPPINESS: Map<StormStrength, Int> = mapOf(
        StormStrength.STORM to -10,
        StormStrength.TYPHOON to 0,
        StormStrength.SUPER_TYPHOON to -40,
    )

    /** On a storm day the stall market gets this percent of its usual buyers. */
    const val STORM_BUYER_PERCENT = 80

    /** A typhoon leaves this percent of the wholesale market's vegetable stock (rounded half up). */
    const val TYPHOON_VEGETABLE_STOCK_PERCENT = 70

    /** A new butcher's cash; the butcher also starts with a coop and pen lease and a meat stall. */
    const val BUTCHER_STARTING_CASH = 9_000L

    /** Chickens a leased coop holds. */
    const val COOP_CAPACITY = 8

    /** Pigs a leased pen holds (bigger pens come in sprint 3). */
    const val PEN_CAPACITY = 2

    /** The livestock permit, needed to buy animals. */
    const val LIVESTOCK_PERMIT_PRICE = 2_500L

    /** Renewing the livestock permit: charged on the last night of every season, for the next one. */
    const val LIVESTOCK_PERMIT_RENEWAL = 250L

    /** A chick, on sale from day 1. */
    const val CHICK_PRICE = 120L

    /** A piglet, on sale from Livestock level [PIGLET_LIVESTOCK_LEVEL]. */
    const val PIGLET_PRICE = 2_500L

    /** The Livestock level a player needs to buy a piglet. */
    const val PIGLET_LIVESTOCK_LEVEL = 2

    /** Animal feed at the cooperative, per kg. */
    const val FEED_PRICE_PER_KG = 25

    /** The butcher's core perk: feed costs this many percent less. */
    const val BUTCHER_FEED_DISCOUNT_PERCENT = 15

    /** A chicken eats this much feed a day, in grams (0.2 kg). */
    const val CHICKEN_FEED_GRAMS = 200L

    /** A pig eats this much feed a day, in grams (2 kg). */
    const val PIG_FEED_GRAMS = 2_000L

    /** Fed days until a chick is an adult that lays (one egg a fed day) and can be butchered. */
    const val CHICKEN_ADULT_FED_DAYS = 7

    /** Fed days until a pig is ready to butcher. */
    const val PIG_READY_FED_DAYS = 21

    /** Butchering an adult chicken yields this much chicken meat (kg). */
    const val CHICKEN_MEAT_YIELD = 1L

    /** Butchering a ready pig yields this much pork (kg), the prototype's tuned value. */
    const val PORK_YIELD = 32L

    /** Animal happiness runs 0..[MAX_HAPPINESS]. */
    const val MAX_HAPPINESS = 100

    /** A newly bought animal's happiness. */
    const val STARTING_HAPPINESS = 50

    /** Happiness gained on a fed day. */
    const val FED_DAY_HAPPINESS = 10

    /** Happiness lost on an unfed day (negative). */
    const val UNFED_DAY_HAPPINESS = -20

    /** A new worker's cash. */
    const val WORKER_STARTING_CASH = 1_500L

    /** A side-job shift's pay at Labor level 1. */
    const val SHIFT_PAY_LEVEL_1 = 350L

    /** What each Labor level above 1 adds to a shift's pay (₱890 at level 10). */
    const val SHIFT_PAY_PER_LEVEL = 60L

    /** The highest Labor level that raises pay. */
    const val MAX_LABOR_LEVEL = 10

    /** The worker's core perk: shifts pay this many percent more (rounded half up). */
    const val WORKER_PAY_BONUS_PERCENT = 15

    /** From this Labor level a shift costs [LABOR_SHIFT_STAMINA_PERCENT] of its stamina. */
    const val LABOR_STAMINA_LEVEL = 2

    /** A shift's stamina at [LABOR_STAMINA_LEVEL] and above, in percent (rounded half up). */
    const val LABOR_SHIFT_STAMINA_PERCENT = 90

    /** When each side job's shifts may start. */
    val SHIFT_STARTS: Map<Job, List<Clock>> = mapOf(
        Job.PORTER to listOf(Clock.at(5, 0)),
        Job.CONSTRUCTION to listOf(Clock.at(7, 0), Clock.at(13, 0)),
        Job.DELIVERY to (10..16).map { Clock.at(it, 0) },
        Job.CORNER_STORE to listOf(Clock.at(8, 0), Clock.at(14, 0)),
    )

    /** Total XP needed for each level: index 0 is level 1 (0 XP), up to level 10 at 40,000. XP above it is kept. */
    val XP_FOR_LEVEL: List<Long> = listOf(0, 100, 350, 1_000, 3_500, 7_500, 13_000, 20_000, 29_000, 40_000)

    /** XP each activity gives, in its skill (the doc's 1–5 range; a shift gives 30 Labor). */
    val XP_PER_ACTION: Map<XpAction, Long> = mapOf(
        XpAction.PLANT to 1,
        XpAction.WATER to 1,
        XpAction.FEED to 1,
        XpAction.HARVEST to 2,
        XpAction.BUTCHER to 2,
        XpAction.STOCK_STALL to 2,
        XpAction.WHOLESALE_TRADE to 1,
        XpAction.SHIFT to 30,
    )

    /** The same activity gives full XP this many times a day; after that, [REPEAT_XP_PERCENT] for the rest of the day. */
    const val FULL_XP_REPEATS_A_DAY = 30

    /** XP for an activity repeated more than [FULL_XP_REPEATS_A_DAY] times in a day, in percent. */
    const val REPEAT_XP_PERCENT = 50

    /** A role's core skill earns this many percent more XP (XP rounds down only when shown or compared). */
    const val CORE_SKILL_XP_BONUS_PERCENT = 25

    /** Each role's core skill. */
    val CORE_SKILL: Map<Role, Skill> = mapOf(
        Role.FARMER to Skill.FARMING,
        Role.VENDOR to Skill.BUSINESS,
        Role.BUTCHER to Skill.LIVESTOCK,
        Role.WORKER to Skill.LABOR,
    )

    /** A good result: a stall listing that sold at the Premium tier gives this much Business XP that night. */
    const val PREMIUM_SALE_XP = 5L

    /** From this Business level the wholesale market sells to the player for [HAGGLE_DISCOUNT_PERCENT] less. */
    const val HAGGLE_BUSINESS_LEVEL = 2

    /** Haggling: how much less a wholesale buy costs, in percent. */
    const val HAGGLE_DISCOUNT_PERCENT = 5

    /** The cooperative opens for savings and loans at this time. */
    val COOPERATIVE_OPENS: Clock = Clock.at(8, 0)

    /** The cooperative closes at this time: a visit must end by then. */
    val COOPERATIVE_CLOSES: Clock = Clock.at(17, 0)

    /** Savings interest per season, in percent of the lowest balance held that season (rounded down). */
    const val SAVINGS_INTEREST_PERCENT = 2

    /** The largest micro-loan, with a good credit score. */
    const val MAX_LOAN = 5_000L

    /** A micro-loan's total interest, in percent of the principal, over its whole term. */
    const val LOAN_INTEREST_PERCENT = 5

    /** A micro-loan is repaid in this many nightly payments. */
    const val LOAN_DAYS = 28

    /** Every player's credit score at the start; also the highest it goes (range 0..this). */
    const val MAX_CREDIT_SCORE = 10

    /** A missed loan payment lowers the credit score by this much. */
    const val MISSED_PAYMENT_CREDIT_PENALTY = 1

    /** Below this credit score the loan limit is [LOW_CREDIT_LIMIT_PERCENT] of [MAX_LOAN]. */
    const val GOOD_CREDIT_SCORE = 7

    /** The loan limit with a credit score below [GOOD_CREDIT_SCORE], in percent of [MAX_LOAN]. */
    const val LOW_CREDIT_LIMIT_PERCENT = 50

    // Activity costs, per plot or per trade (the doc's detailed table: 5 and 10 minutes, not the intro's 10 and 30).
    val PLANT = Cost(minutes = 5, stamina = 2)
    val WATER = Cost(minutes = 5, stamina = 2)
    val HARVEST = Cost(minutes = 5, stamina = 3)
    val WHOLESALE_TRADE = Cost(minutes = 10, stamina = 2)
    val STALL_SETUP = Cost(minutes = 15, stamina = 3)

    /** Feeding every animal the player keeps: one action. */
    val FEED_ANIMALS = Cost(minutes = 15, stamina = 5)

    /** One side-job shift: 4 hours and 25 stamina (less from Labor 2). */
    val SHIFT = Cost(minutes = 4 * 60, stamina = 25)

    /** Butchering one animal. */
    val BUTCHER = Cost(minutes = 30, stamina = 10)

    /** A purchase or a visit at the cooperative or the village hall (feed, a permit, an animal, savings, a loan). */
    val ERRAND = Cost(minutes = 10, stamina = 0)
}
