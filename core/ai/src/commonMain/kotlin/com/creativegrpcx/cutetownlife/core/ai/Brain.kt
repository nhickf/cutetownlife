package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SeededRandom
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.boardFee
import com.creativegrpcx.cutetownlife.core.sim.boardOrders
import com.creativegrpcx.cutetownlife.core.sim.contractFee
import com.creativegrpcx.cutetownlife.core.sim.contractsOf
import com.creativegrpcx.cutetownlife.core.sim.cooperativeOpen
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.furniturePrice
import com.creativegrpcx.cutetownlife.core.sim.hardwareStoreOpen
import com.creativegrpcx.cutetownlife.core.sim.keepingForFill
import com.creativegrpcx.cutetownlife.core.sim.landTax
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.loanDailyPayment
import com.creativegrpcx.cutetownlife.core.sim.loanLimit
import com.creativegrpcx.cutetownlife.core.sim.owns
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.repairPrice
import com.creativegrpcx.cutetownlife.core.sim.salesBlocked
import com.creativegrpcx.cutetownlife.core.sim.shiftCost
import com.creativegrpcx.cutetownlife.core.sim.shiftPay
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.upgradePrice
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.sim.worn

/** The house upgrades: a careful brain waits for [Tunables.carefulHouseCashPercent] of their price (CTL-407, CTL-859). */
internal val HOUSE_UPGRADES = setOf(Upgrade.HOUSE_UPGRADE_1, Upgrade.HOUSE_UPGRADE_2)

/**
 * The furniture on the wish list after the house upgrades (CTL-859), one piece a day in this order: each entry is a
 * kind and how many of it the player should own then (box and placed; the starter chest counts, so the second chest
 * is `CHEST to 2`).
 */
internal val FURNITURE_WANTS: List<Pair<FurnitureKind, Int>> = listOf(
    FurnitureKind.TABLE to 1,
    FurnitureKind.CHAIR to 1,
    FurnitureKind.CHAIR to 2,
    FurnitureKind.PLANT to 1,
    FurnitureKind.SMALL_PLANT to 1,
    FurnitureKind.WARDROBE to 1,
    FurnitureKind.KITCHEN_COUNTER to 1,
    FurnitureKind.CHEST to 2,
)

/** One simulated day: cash at its start and after its night, the day's weather and what the night resolved. */
data class DayReport(
    val date: GameDate,
    val cashBefore: Long,
    val cashAfter: Long,
    val weather: Weather,
    val night: NightSummary,
) {
    /** The cash change that day, the night included. */
    val net: Long get() = cashAfter - cashBefore
}

/** An action the engine accepted for [playerId], with the day and the player's clock when it started. */
data class Logged(val date: GameDate, val at: Clock, val action: Action, val playerId: String)

/**
 * Where a [Brain] plays: the caller's [GameState] and the one way to change it. The brain proposes each action with
 * [apply]; the caller runs it through [reduce] (or sends it to the server) and returns the outcome.
 */
interface GameTable {
    /** The state the brain decides on. */
    val state: GameState

    /** Applies [action] with [reduce] and returns what happened. */
    fun apply(action: PlayerAction): Outcome
}

/**
 * The plain [GameTable]: one [GameState] changed only through [reduce]. A solo brain has its own; in a shared world
 * every actor shares one. [nights] counts the nights run, and [nightTriggers] the action that started each one.
 */
class Table(start: GameState) : GameTable {
    override var state: GameState = start
        private set

    val nightTriggers = mutableListOf<PlayerAction>()
    val nights: Int get() = nightTriggers.size

    /** A change to the world that isn't a player's action: a late joiner, a finished project (the scenario's). */
    fun update(change: (GameState) -> GameState) {
        state = change(state)
    }

    override fun apply(action: PlayerAction): Outcome {
        val outcome = reduce(state, action)
        if (outcome.state.date != state.date) nightTriggers += action
        state = outcome.state
        return outcome
    }
}

/**
 * The brain of one player ([playerId]) at a [GameTable], for the balance bots and the game's AI neighbors alike: it
 * reads the shared state and acts only through the table ([reduce]). A refused action is counted in [rejections] and
 * skipped, so a brain bug shows up in its tests instead of crashing. [play] runs a solo game; a world runner calls
 * [playDay] and [wake] for each actor.
 *
 * The [style] is layered on the role's brain, with its numbers from the world's tunables:
 * - [Style.CAREFUL] plays the brain as it is.
 * - [Style.CASUAL] skips one day in `casualSkipOneDayIn` (sleeps at once), is in bed by `casualBedtime` (the day
 *   ends at the first action that would end later), and lists `casualTierMistakePercent` of its stall listings one
 *   tier off (Cheap or Premium instead of Fair).
 * - [Style.GREEDY] plays the full day and then borrows the most it may when the brain says the extra cash earns
 *   more a day ([extraDailyProfit]) than the loan's interest costs a day.
 * - [Style.IDLE] plays one day in `idlePlaysOneDayIn`, until `idleSessionEnds`, and sleeps at once on the others.
 * - [Style.WAIT_AT_DAWN] plays the brain as it is; the world runner has it act last every day.
 *
 * Which day is skipped or played, and every mistake, comes from the actor's own [SeededRandom] ([styleSeed]),
 * never from the game's stream, so a style never moves the world's weather or storms.
 *
 * After the day's plan, every brain runs the shared [PurchaseRule] on its [purchaseOptions] (CTL-312). A neighbor's
 * [difficulty] changes how well it decides, never what it may do: its payback limit, its tier mistakes
 * (`easyTierMistakePercent`, `normalTierMistakePercent`) and, for Normal and Hard, savings for idle cash. A human
 * bot ([difficulty] null) buys like Normal and makes no difficulty mistakes or savings.
 *
 * Idle stall rent (CTL-412): at the end of its day a brain gives up a stall that stands empty for
 * [Tunables.stallIdleDays] nights by what it knows (tonight, its role's gap, the idle style's off days; an idle off
 * day does only that), and takes a stall again before its next listing.
 */
abstract class Brain(
    private val table: GameTable,
    val playerId: String,
    val style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    val difficulty: Difficulty? = null,
) {
    /** The engine state after the days played so far. */
    val state: GameState get() = table.state

    /** Every action the engine refused, in order. */
    val rejections = mutableListOf<Pair<Action, Rejection>>()

    /** Every action the engine accepted, in order. */
    val log = mutableListOf<Logged>()

    /** The bot's name in the report. */
    abstract val name: String

    private val random = SeededRandom(styleSeed)

    /** The day of the week (0..n-1, n from the style's tunable) the style skips (casual) or plays (idle). */
    private val styleDay: Int = when (style) {
        Style.CASUAL -> random.nextInt(0, state.tunables.casualSkipOneDayIn)
        Style.IDLE -> random.nextInt(0, state.tunables.idlePlaysOneDayIn)
        Style.CAREFUL, Style.GREEDY, Style.WAIT_AT_DAWN -> 0
    }

    /** One remembered day: its running [costs] and each purchase's estimated extra profit that day. */
    private class Day(val costs: Long, val gains: Map<Purchase, Double>)

    /** The last [Tunables.brainHistoryDays] days, oldest first. */
    private val days = ArrayDeque<Day>()

    /** Today's estimates so far ([noteGain]), remembered with the night's costs tomorrow. */
    private val todaysGains = mutableMapOf<Purchase, Double>()
    private var remembered: GameDate? = null

    /** How many days the brain remembers so far (at most [Tunables.brainHistoryDays]). */
    protected val daysRemembered: Int get() = days.size

    /** Records today's estimate of what [purchase] would have earned extra, in pesos. */
    protected fun noteGain(purchase: Purchase, pesos: Double) {
        todaysGains[purchase] = pesos
    }

    /** The average running costs a day over the remembered days (purchases left out). */
    protected val costsPerDay: Long get() = if (days.isEmpty()) 0 else days.sumOf { it.costs } / days.size

    /** The expected extra profit a day of [purchase]: the remembered days' average estimate (0 without one). */
    protected open fun expectedGain(purchase: Purchase): Double =
        if (days.isEmpty()) 0.0 else days.sumOf { it.gains[purchase] ?: 0.0 } / days.size

    /** What this brain may buy today; the ice box for anyone without one (its gain: the goods that spoiled). */
    protected open fun purchaseOptions(): List<Purchase> =
        if (player.iceBox) emptyList() else listOf(Purchase.Store(Upgrade.ICE_BOX))

    /** Remembers last night: its running costs and the wholesale value of what spoiled (what an ice box saves). */
    private fun remember() {
        val night = state.lastNight ?: return
        if (night.night == remembered) return
        remembered = night.night
        vendorSales.addLast(vendorsSoldYesterday())
        while (vendorSales.size > VENDOR_WEEK) vendorSales.removeFirst()
        val mine = night.players.firstOrNull { it.playerId == playerId } ?: return
        val t = state.tunables
        val costs = -mine.flows.filter { (kind, pesos) -> pesos < 0 && kind !in ONE_OFF }.values.sum()
        val spoiled = mine.spoiled.entries.sumOf { (itemId, units) ->
            if (itemId !in Wholesale.goods(t)) return@sumOf 0.0
            units * Wholesale.sellPrice(t, state.population, itemId, Wholesale.normalStock(t, state.population, itemId))
        }
        days.addLast(Day(costs, todaysGains + (Purchase.Store(Upgrade.ICE_BOX) to spoiled)))
        todaysGains.clear()
        while (days.size > t.brainHistoryDays) days.removeFirst()
    }

    /**
     * Bills the brain knows are coming that cash must cover: next season's rent on the plots it leases and this
     * season's land tax.
     */
    protected open val upcomingBills: Long get() = player.plots.size * state.tunables.plotRentPerSeason +
        state.landTax(player)

    /**
     * What the feed for the animals the player owns plus [purchase], when it is one, costs for the next
     * [Tunables.reserveCostDays] days, or until a new animal first earns ([Purchase.Animal.fedDaysToEarn]) when
     * that is longer, less the feed already in stock (Design Review E1, CTL-403). Every purchase keeps it in cash,
     * so a brain never buys an animal it can't feed until it pays.
     */
    protected fun feedReserve(purchase: Purchase? = null): Long {
        val t = state.tunables
        val animal = purchase as? Purchase.Animal
        val daily = player.animals.sumOf { it.feedGrams(t) } + (animal?.feedGrams(t) ?: 0L)
        val days = maxOf(t.reserveCostDays, animal?.fedDaysToEarn(t) ?: 0)
        val grams = daily * days - player.feedGrams
        return if (grams <= 0) 0 else state.feedPrice(player, (grams + 999) / 1_000)
    }

    /**
     * The miner sub-role (CTL-704, [Miner]): after its role's plan, a farmer or a worker with it mines with the stamina
     * left, once it holds the quarry pass, which the [PurchaseRule] buys when a trip would pay it back. [Style.GREEDY]
     * keeps swinging through cave-in warnings; every other style steps back.
     */
    var miner: Boolean = false

    private val minerPlan = Miner(playerId, keepsSwinging = style == Style.GREEDY, { state }, { dayEnds }, ::act)

    /** The miner's day: what a trip would earn while it has no pass (for the pass's payback), else the trip. */
    private fun minerDay() {
        if (!player.mining.pass) {
            noteGain(Purchase.QuarryPass, minerPlan.estimate())
        } else if (player.bedtime == null) {
            minerPlan.mine()
        }
    }

    /** The day's plan (and the miner's), then purchases, repairs and wants, and (for a Normal or Hard neighbor) savings. */
    private fun dayPlan() {
        planDay()
        if (miner) minerDay()
        if (player.bedtime == null && state.tunables.brainPurchaseRule) {
            buyWhatPaysBack()
            repairWornTools()
            buyAWant()
        }
        if (player.bedtime == null && (difficulty == Difficulty.NORMAL || difficulty == Difficulty.HARD)) save()
        giveUpIdleStall()
    }

    /**
     * Days after today on which the brain knows it will list nothing on its stall (CTL-412), by its role's own plan
     * (a butcher between batches); 0 when it may list tomorrow.
     */
    protected open fun idleDaysAhead(): Int = 0

    /** Days after today the [style] doesn't play: the idle style's days until its next session. */
    private fun styleOffDaysAhead(): Int {
        if (style != Style.IDLE) return 0
        val every = state.tunables.idlePlaysOneDayIn
        val today = (state.date.day - 1) % every
        return (styleDay - today - 1 + every) % every
    }

    /**
     * Gives the stall up (CTL-412) when it stands empty tonight and stays empty for [Tunables.stallIdleDays] nights,
     * tonight included, by what the brain knows ([idleDaysAhead], [styleOffDaysAhead]). [act] takes it again before
     * the next listing.
     */
    private fun giveUpIdleStall() {
        val stall = player.stall ?: return
        if (stall.listings.isNotEmpty() || player.bedtime != null) return
        if (1 + maxOf(idleDaysAhead(), styleOffDaysAhead()) >= state.tunables.stallIdleDays) act(Action.GiveUpStall)
    }

    /** A week of costs, the bills coming and the animals' feed: what every purchase leaves in cash. */
    protected fun reserve(purchase: Purchase? = null): Long =
        costsPerDay * state.tunables.reserveCostDays + upcomingBills + feedReserve(purchase)

    /** Waits for the Hardware Store to open if it hasn't yet; true when a visit fits now. */
    private fun atHardwareStore(): Boolean {
        val t = state.tunables
        if (player.clock < t.hardwareOpens) act(Action.Wait(t.hardwareOpens.minutes - player.clock.minutes))
        return player.bedtime == null && t.hardwareStoreOpen(player.clock)
    }

    /** Upkeep (CTL-407): every worn tool is repaired at the Hardware Store when the repair leaves the [reserve]. */
    private fun repairWornTools() {
        val t = state.tunables
        Tool.entries.filter { t.worn(player.tool(it)) }.forEach { tool ->
            if (player.cash - state.repairPrice(player.tool(tool)) < reserve() || !atHardwareStore()) return
            act(Action.RepairTool(tool))
        }
    }

    /**
     * The wish list (Design Review E2): tier 2 tools for a player who farms, then house upgrade 1, then house
     * upgrade 2 (CTL-859), in that order, which is also cheapest first. [FURNITURE_WANTS] follow.
     */
    protected open fun wants(): List<Upgrade> =
        (if (player.plots.isNotEmpty()) listOf(Upgrade.WATERING_CAN_2, Upgrade.HOE_2) else emptyList()) +
            Upgrade.HOUSE_UPGRADE_1 + Upgrade.HOUSE_UPGRADE_2

    /** The furniture that follows [wants] on the wish list, kind and count to own ([FURNITURE_WANTS]; CTL-859). */
    protected open fun furnitureWants(): List<Pair<FurnitureKind, Int>> = FURNITURE_WANTS

    /** The first want not yet owned: an upgrade from [wants], then a piece from [furnitureWants]. */
    private fun nextWant(): Action? {
        wants().firstOrNull { !player.owns(it) }?.let { return Action.BuyUpgrade(it) }
        val furniture = player.furniture
        return furnitureWants().firstOrNull { (kind, count) -> furniture.owned(kind) < count }
            ?.let { Action.BuyFurniture(it.first) }
    }

    /**
     * Buys the first want not yet owned ([nextWant]) when cash covers its price plus the [reserve]; a careful brain
     * also waits for cash ≥ [Tunables.carefulHouseCashPercent] of a house upgrade's price. One a day. Furniture stays
     * in the box (brains don't decorate).
     *
     * Savings count (CTL-884): when cash alone falls short but cash + savings covers the price and the [reserve] (and
     * the careful test), the brain withdraws the difference at the cooperative first, an errand in its hours, and only
     * when the Hardware Store is still open after it. A brain without savings buys as before.
     */
    private fun buyAWant() {
        val want = nextWant() ?: return
        val price = when (want) {
            is Action.BuyUpgrade -> state.upgradePrice(want.upgrade)
            is Action.BuyFurniture -> state.furniturePrice(want.kind) ?: return
            else -> return
        }
        val funds = player.cash + player.savings
        if (funds - price < reserve()) return
        val careful = style == Style.CAREFUL || style == Style.WAIT_AT_DAWN
        val house = want is Action.BuyUpgrade && want.upgrade in HOUSE_UPGRADES
        if (careful && house && funds * 100 < price * state.tunables.carefulHouseCashPercent) return
        val short = price + reserve() - player.cash
        if (short > 0 && !withdrawForWant(short)) return
        if (atHardwareStore()) act(want)
    }

    /**
     * Withdraws [amount] at the cooperative for a want (CTL-884): waits for it to open if it hasn't yet, and goes only
     * when it is open and the Hardware Store still is after the errand. True when the cash is in hand.
     */
    private fun withdrawForWant(amount: Long): Boolean {
        val t = state.tunables
        val opens = maxOf(t.cooperativeOpens.minutes, t.hardwareOpens.minutes)
        if (player.clock.minutes < opens) act(Action.Wait(opens - player.clock.minutes))
        if (player.bedtime != null || !t.cooperativeOpen(player.clock)) return false
        // cooperativeOpen keeps the errand's end inside the day, so the clock after it is valid.
        if (!t.hardwareStoreOpen(Clock(player.clock.minutes + t.errandCost.minutes))) return false
        val before = player.cash
        act(Action.Withdraw(amount))
        return player.bedtime == null && player.cash >= before + amount
    }

    /** Every option the [PurchaseRule] allows today, quickest payback first, one of each. */
    private fun buyWhatPaysBack() {
        val pass = Purchase.QuarryPass.takeIf { miner && !player.mining.pass }
        val options = (purchaseOptions() + listOfNotNull(pass)).map { it to expectedGain(it) }.filter { it.second > 0 }
        options.sortedBy { (purchase, gain) -> purchase.price(state) / gain }.forEach { (purchase, gain) ->
            if (player.bedtime != null) return
            if (!wouldBuy(purchase, gain)) return@forEach
            if (purchase.atHardwareStore && !atHardwareStore()) return@forEach
            act(purchase.action)
        }
    }

    /**
     * Whether the [PurchaseRule] buys [purchase] now at [gainPerDay]: within the payback limit, with a week of costs,
     * the bills coming, a new plot's own rent and a week of feed left in cash.
     */
    protected fun wouldBuy(purchase: Purchase, gainPerDay: Double): Boolean {
        val t = state.tunables
        if (!t.brainPurchaseRule) return false
        val ownRent = if (purchase == Purchase.Plot) t.plotRentPerSeason else 0L
        val limit = PurchaseRule.paybackLimitDays(t, difficulty, state.date)
        return PurchaseRule.shouldBuy(
            purchase.price(state),
            gainPerDay,
            player.cash,
            reserve(purchase) + ownRent,
            limit,
        )
    }

    /**
     * Savings for idle cash: keeps [Tunables.savingsKeepDays] days of costs (plus the costliest remembered day and
     * the [upcomingBills]) in cash, deposits what is a week of costs or more beyond that, and withdraws when cash falls below it. Only once a
     * full history is remembered.
     */
    private fun save() {
        val t = state.tunables
        if (days.size < t.brainHistoryDays || costsPerDay <= 0) return
        val keep = costsPerDay * t.savingsKeepDays + days.maxOf { it.costs } + upcomingBills
        val excess = player.cash - keep
        val amount = when {
            excess >= costsPerDay * t.reserveCostDays -> excess
            excess < 0 && player.savings > 0 -> -minOf(player.savings, -excess)
            else -> return
        }
        if (player.clock < t.cooperativeOpens) act(Action.Wait(t.cooperativeOpens.minutes - player.clock.minutes))
        if (!t.cooperativeOpen(player.clock)) return
        act(if (amount > 0) Action.Deposit(amount) else Action.Withdraw(-amount))
    }

    /** Today's last minute for actions: the style's bedtime, or the end of the day. */
    protected var dayEnds: Clock = Clock.DAY_END
        private set

    /** Plays [days] days alone at the table and reports each one. */
    fun play(days: Int): List<DayReport> = List(days) {
        val date = state.date
        val weather = state.weather
        val before = player.cash
        styledDay()
        evening()
        act(Action.Sleep)
        wake()
        DayReport(date, before, player.cash, weather, state.lastNight!!)
    }

    /** Minutes the bot waits on its own clock before its first action of the day (a player who starts later). */
    var startDelayMinutes: Int = 0

    /** The day in a shared world: the start delay, everything the bot does, then bed (unless it already passed out). */
    fun playDay() {
        playDayAwake()
        evening()
        toBed()
    }

    /**
     * The day in a shared world up to bed: the start delay and everything the bot does. A world whose brains run an
     * evening errand after every player's day ([evening], CTL-883) plays each bot's [playDayAwake] first, then each
     * bot's [evening] and [toBed].
     */
    fun playDayAwake() {
        if (startDelayMinutes > 0 && player.bedtime == null) act(Action.Wait(startDelayMinutes))
        styledDay()
    }

    /**
     * The role's evening errand ([eveningErrand], CTL-883), while the bot is awake: not for [Style.CASUAL] (in bed by
     * [Tunables.casualBedtime]) nor [Style.IDLE] (a short session, or none).
     */
    fun evening() {
        if (player.bedtime != null || style == Style.CASUAL || style == Style.IDLE) return
        eveningErrand()
    }

    /** Bed, unless the bot already passed out or went. */
    fun toBed() {
        if (player.bedtime == null) act(Action.Sleep)
    }

    /** What a role does after every player's day and before bed (CTL-883: the vendor's afternoon board run); nothing by default. */
    protected open fun eveningErrand() = Unit

    /** The brain's day as the [style] plays it (see the class doc). */
    private fun styledDay() {
        remember()
        val t = state.tunables
        val dayIndex = state.date.day - 1
        when (style) {
            Style.CAREFUL, Style.WAIT_AT_DAWN -> dayPlan()

            Style.CASUAL -> if (dayIndex % t.casualSkipOneDayIn != styleDay) until(t.casualBedtime)

            Style.IDLE -> if (dayIndex % t.idlePlaysOneDayIn == styleDay) {
                until(t.idleSessionEnds)
            } else {
                giveUpIdleStall() // an off day: the one thing it does (CTL-412)
            }

            Style.GREEDY -> {
                val amount = if (player.loan == null) t.loanLimit(player.creditScore) else 0L
                val gain = if (amount > 0) extraDailyProfit(amount) else 0L
                dayPlan()
                if (amount > 0 && player.bedtime == null) borrowIfWorthIt(amount, gain)
            }
        }
    }

    /** Plays the brain's day until the first action that would end after [bedtime]. */
    private fun until(bedtime: Clock) {
        dayEnds = bedtime
        try {
            dayPlan()
        } catch (_: DayOver) {
            // In bed: the rest of the brain's plan waits for another day.
        } finally {
            dayEnds = Clock.DAY_END
        }
    }

    /** A loan of [amount] when [gainPerDay] beats its interest per day; walks to the cooperative if it isn't open yet. */
    private fun borrowIfWorthIt(amount: Long, gainPerDay: Long) {
        val t = state.tunables
        val interestPerDay = (t.loanDailyPayment(amount) * t.loanDays - amount + t.loanDays - 1) / t.loanDays
        if (gainPerDay <= interestPerDay) return
        if (player.clock < t.cooperativeOpens) act(Action.Walk(t.cooperativeOpens.minutes - player.clock.minutes))
        if (player.bedtime == null && t.cooperativeOpen(player.clock)) act(Action.TakeLoan(amount))
    }

    /**
     * What [extraCash] more would earn the brain a day, by its own plan for today (0 when cash isn't what holds it
     * back). [Style.GREEDY] borrows on it.
     */
    protected open fun extraDailyProfit(extraCash: Long): Long = 0

    /** The morning after a night: a player who passed out rests (the healer costs money). */
    fun wake() {
        if (player.mustChooseWake) act(Action.ChooseWake(WakeChoice.REST))
    }

    /** Everything the bot does between waking and going to bed. */
    protected abstract fun planDay()

    /**
     * Side jobs (the [WorkerBrain]'s day, and a role's day when its market can't be reached, CTL-412): from its clock
     * the bot walks to the next start time of any job, works it, and repeats up to the daily limit while the stamina
     * and the 02:00 limit allow. A [miner] with the pass stops when a shift would cost its trip more than it pays
     * ([Miner.ratherMine]).
     */
    protected fun workShifts() {
        while (true) {
            val (job, at) = nextShift() ?: return
            if (miner) {
                val level = player.level(Skill.LABOR)
                val pay = state.tunables.shiftPay(level, player.role, state.wageIndexPermille)
                if (minerPlan.ratherMine(at, state.tunables.shiftCost(level), pay)) return
            }
            if (at > player.clock) act(Action.Walk(at.minutes - player.clock.minutes))
            act(Action.WorkShift(job))
        }
    }

    /** The earliest shift from now that fits the stamina left and ends by 02:00, leaving the bot awake. */
    private fun nextShift(): Pair<Job, Clock>? {
        if (player.shiftsToday >= state.tunables.maxShiftsADay) return null // the day's shifts are done
        val level = player.level(Skill.LABOR)
        val cost = state.tunables.shiftCost(level)
        if (cost.stamina >= player.stamina) return null // ending at 0 stamina would pass out
        return state.tunables.shiftStarts.flatMap { (job, starts) -> starts.map { job to it } }
            .filter { (_, at) -> at >= player.clock && at.minutes + cost.minutes < Clock.DAY_END.minutes }
            .filter { (_, at) -> at.minutes + cost.minutes <= dayEnds.minutes }
            .minByOrNull { (_, at) -> at }
    }

    protected val player: Player get() = state.players.first { it.id == playerId }

    protected fun act(action: Action) {
        val date = state.date
        val at = player.clock
        // A stall given up (CTL-412) is taken again when there is stock to list.
        if (action is Action.StockStall && player.stall == null) {
            act(Action.TakeStall)
            if (player.stall == null || player.bedtime != null) return
        }
        val styled = if (action is Action.StockStall) mistaken(action) else action
        if (dayEnds < Clock.DAY_END) {
            val preview = reduce(state, PlayerAction(playerId, styled))
            val after = preview.state.players.first { it.id == playerId }
            if (preview.accepted && (preview.state.date != date || after.clock > dayEnds)) throw DayOver()
        }
        val outcome = table.apply(PlayerAction(playerId, styled))
        if (outcome.rejection == null) log += Logged(date, at, styled, playerId)
        outcome.rejection?.let { rejections += styled to it }
    }

    /** The share of listings, in percent, listed one tier off: the casual style's, else the difficulty's. */
    private val mistakePercent: Int
        get() = when {
            style == Style.CASUAL -> state.tunables.casualTierMistakePercent
            difficulty == Difficulty.EASY -> state.tunables.easyTierMistakePercent
            difficulty == Difficulty.NORMAL -> state.tunables.normalTierMistakePercent
            else -> 0
        }

    /** A mistaken listing: one tier off on [mistakePercent] of them, Cheap or Premium alike. */
    private fun mistaken(action: Action.StockStall): Action.StockStall {
        if (mistakePercent == 0) return action
        if (random.nextDouble() * 100 >= mistakePercent) return action
        val off = random.nextDouble() < 0.5
        val tier = when (action.tier) {
            Tier.CHEAP -> Tier.FAIR
            Tier.FAIR -> if (off) Tier.CHEAP else Tier.PREMIUM
            Tier.PREMIUM -> Tier.FAIR
        }
        return action.copy(tier = tier)
    }

    /**
     * Puts part of [itemId] up as a sell order on the marketplace board (CTL-408, CTL-411): [boardShare] units at
     * [price] (the middle of the wholesale quotes, [wholesaleMidPrice]) for [Tunables.brainOrderDays] days, while the
     * cash left after the fee stays at [keep] or more, at most [most] units. With [Tunables.brainOrderDays] 0 it
     * posts nothing (CTL-409). [supplied] units the vendors already got today (the buy orders filled, CTL-501) come
     * off what they want; [days] is how many days of the vendors' sales it covers (CTL-611, [boardShare]). With
     * [fillOn], only units a vendor could still fill on that day count: those that keep past its night (CTL-882, the
     * fill rule of CTL-853 with a sell order's no extra days). [orderDays] is how long the order stays up (the
     * butcher's 1 day while the vendors' afternoon run is on, CTL-885).
     */
    protected fun postToBoard(
        itemId: String,
        since: GameDate = state.date,
        keep: Long = 0,
        price: Long = state.wholesaleMidPrice(playerId, itemId),
        most: Long = Long.MAX_VALUE,
        supplied: Long = 0,
        days: Int = 1,
        fillOn: GameDate? = null,
        orderDays: Int = state.tunables.brainOrderDays,
    ) {
        val t = state.tunables
        val units = minOf(boardShare(itemId, since, days, fillOn) - supplied, player.inventory.count(itemId), most)
        if (t.brainOrderDays > 0 && units > 0 && player.cash - t.boardFee(units, price) >= keep) {
            act(Action.PostOrder(itemId, units, price, orderDays))
        }
    }

    /**
     * What the other players who are vendors sold of each good on each of the last [VENDOR_WEEK] days, oldest first
     * (CTL-611), noted each morning ([remember]). A vendor lists two goods a day and turns them over, so yesterday alone
     * often says none of a good it sells most days.
     */
    private val vendorSales = ArrayDeque<Map<String, Long>>()

    /** What the other players who are vendors sold yesterday, per good. */
    private fun vendorsSoldYesterday(): Map<String, Long> =
        state.players.filter { it.id != playerId && it.role == Role.VENDOR }
            .flatMap { it.soldYesterday.entries }
            .groupBy({ it.key }, { it.value }).mapValues { (_, sold) -> sold.sum() }

    /**
     * How much of [itemId] goes on the board: its normal-quality units that came in on [since] or later (silver and
     * gold pay more at the wholesale market, the board pays one price a unit), at most [days] of what the other
     * players who are vendors sold of it on their best day of the last week ([vendorSales], CTL-611; yesterday's when
     * it remembers none), less what is already up for sale on the board. With [fillOn], only the units that keep past
     * that day's night ([Inventory.keeping], no extra days: a sell order's goods age on the board).
     */
    private fun boardShare(itemId: String, since: GameDate, days: Int, fillOn: GameDate? = null): Long {
        val batches = player.inventory.batches[itemId].orEmpty()
            .filter { it.acquiredOn >= since && it.quality == Quality.NORMAL }
        val fresh = if (fillOn == null) {
            batches.sumOf { it.quantity }
        } else {
            Inventory(mapOf(itemId to batches)).keeping(itemId, fillOn, extraDays = 0)
        }
        val yesterday = vendorsSoldYesterday()[itemId] ?: 0L
        val wanted = days * maxOf(yesterday, vendorSales.maxOfOrNull { it[itemId] ?: 0L } ?: 0L)
        val up = state.boardOrders(itemId, OrderSide.SELL).sumOf { it.quantity }
        return minOf(fresh, wanted - up).coerceAtLeast(0)
    }

    /**
     * Puts a buy order for [itemId] on the board (CTL-501, Design Review E4 choice b): what the brain expects to
     * [need] over the next [Tunables.brainOrderDays] days, less what it holds (and [held] besides) and what its own
     * open buy orders for it still want, at [price] (the board's middle price, [wholesaleMidPrice]) for
     * [Tunables.brainOrderDays] days, as far as the cash covers the money held and the fee with [keep] left. With
     * [Tunables.brainOrderDays] 0 it posts nothing. An order no one fills lapses on its last night, its money back.
     */
    protected fun postBuyOrder(
        itemId: String,
        need: Long,
        keep: Long,
        held: Long = 0,
        price: Long = state.wholesaleMidPrice(playerId, itemId),
    ) {
        val t = state.tunables
        if (t.brainOrderDays <= 0) return
        val open = state.boardOrders(itemId, OrderSide.BUY).filter { it.playerId == playerId }.sumOf { it.quantity }
        var units = need - player.inventory.count(itemId) - held - open
        // The order holds its money on the board and the fee is paid now: both come out of the cash above [keep].
        units = minOf(units, ((player.cash - keep) / price).coerceAtLeast(0))
        while (units > 0 && units * price + t.boardFee(units, price) > player.cash - keep) units--
        if (units > 0) act(Action.PostOrder(itemId, units, price, t.brainOrderDays, OrderSide.BUY))
    }

    /**
     * Fills other players' buy orders for [itemId] from the inventory (CTL-501), dearest first, while an order pays
     * more a unit than [worthIt] says the brain's other way to sell gets, at most [most] units, only units that keep
     * at the buyer ([keepingForFill], CTL-853). Returns the units sold.
     */
    protected fun sellToBuyOrders(itemId: String, most: Long = Long.MAX_VALUE, worthIt: (Long) -> Boolean): Long {
        var sold = 0L
        for (order in state.boardOrders(itemId, OrderSide.BUY)) {
            if (player.inventory.count(itemId) <= 0 || sold >= most || player.bedtime != null) break
            if (order.playerId == playerId || state.salesBlocked(playerId, itemId)) continue
            // Only units that keep at the buyer change hands (CTL-853).
            val units = minOf(state.keepingForFill(playerId, order), most - sold)
            if (units <= 0) continue
            if (!worthIt(order.price)) break
            val before = player.inventory.count(itemId)
            act(Action.FillOrder(order.id, units))
            val gone = before - player.inventory.count(itemId)
            if (gone <= 0) break
            sold += gone
        }
        return sold
    }

    /** What the wholesale market pays a unit of [itemId] now (normal quality, at today's event prices). */
    protected fun wholesaleSellQuote(itemId: String): Double = state.wholesaleSellQuote(itemId)

    /**
     * What the cheapest [quantity] units of [itemId] on other players' sell orders cost, counting only orders below
     * [maxPrice] a unit: the units on offer that keep past tonight (up to [quantity]; [keepingForFill], CTL-853) and
     * their pesos. What [buyFromBoard] would buy.
     */
    protected fun boardOffer(itemId: String, quantity: Long, maxPrice: Double): Pair<Long, Long> {
        var units = 0L
        var pesos = 0L
        for (order in state.boardOrders(itemId, OrderSide.SELL)) {
            if (units >= quantity || order.price >= maxPrice) break
            if (order.playerId == playerId || state.salesBlocked(order.playerId, itemId)) continue
            val take = minOf(quantity - units, state.keepingForFill(playerId, order))
            units += take
            pesos += take * order.price
        }
        return units to pesos
    }

    /**
     * Buys up to [quantity] units of [itemId] from other players' sell orders on the marketplace board (CTL-408),
     * cheapest first, while [worthIt] says a lot (units, pesos) beats the brain's other way to get them and cash
     * stays at [keep] or more, only units that keep past tonight ([keepingForFill], CTL-853). Returns the units bought.
     */
    protected fun buyFromBoard(itemId: String, quantity: Long, keep: Long = 0, worthIt: (Long, Long) -> Boolean): Long {
        var left = quantity
        for (order in state.boardOrders(itemId, OrderSide.SELL)) {
            if (left <= 0 || player.bedtime != null) break
            if (order.playerId == playerId || state.salesBlocked(order.playerId, itemId)) continue
            val fresh = state.keepingForFill(playerId, order)
            if (fresh <= 0) continue
            val units = minOf(left, fresh, ((player.cash - keep) / order.price).coerceAtLeast(0))
            if (units <= 0 || !worthIt(units, units * order.price)) break
            val before = player.inventory.count(itemId)
            act(Action.FillOrder(order.id, units))
            val got = player.inventory.count(itemId) - before
            if (got <= 0) break
            left -= got
        }
        return quantity - left
    }

    /** This player's signed supply contracts on [side] (CTL-511): [OrderSide.SELL] as the seller. */
    protected fun signedContracts(side: OrderSide): List<Contract> =
        state.contractsOf(playerId, side).filter { it.signed }

    /**
     * Offers to buy [kgPerDay] of [itemId] a night for [contractNights] nights (by default
     * [Tunables.brainContractDays]) at the board's middle price (CTL-511), the first [startsIn] nights after it is
     * signed (none when that is past [Tunables.contractMaxStartDays]: a crop that slow can't be grown for it), to [to]
     * or open on the board, while it has a slot for it ([contractSlots]) and the cash covers the fee due at signing
     * with [keep] left. With [Tunables.brainContractDays] 0 no brain offers one.
     */
    protected fun offerContract(itemId: String, kgPerDay: Long, startsIn: Int, keep: Long, to: String? = null) {
        val t = state.tunables
        if (t.brainContractDays <= 0 || kgPerDay < 1 || player.bedtime != null) return
        if (startsIn > t.contractMaxStartDays) return
        if (state.contractsOf(playerId, OrderSide.BUY).size >= contractSlots()) return
        val price = state.wholesaleMidPrice(playerId, itemId)
        val nights = contractNights(itemId, kgPerDay, price, startsIn.coerceAtLeast(1)) ?: return
        if (player.cash - t.contractFee(kgPerDay, price, nights) < keep) return
        act(Action.OfferContract(itemId, kgPerDay, price, nights, to, OrderSide.BUY, startsIn.coerceAtLeast(1)))
    }

    /** How many contracts this brain may buy on at once: [Tunables.maxContractsPerPlayer] unless a role keeps one free. */
    protected open fun contractSlots(): Int = state.tunables.maxContractsPerPlayer

    /**
     * The nights an offer for [kgPerDay] of [itemId] at [price], starting [startsIn] nights on, runs for, or null to
     * offer none: [Tunables.brainContractDays] unless a role shortens or skips it.
     */
    protected open fun contractNights(itemId: String, kgPerDay: Long, price: Long, startsIn: Int): Int? =
        state.tunables.brainContractDays

    /**
     * Renews each contract this brain buys on that has delivered at least [Tunables.brainContractRenewPercent] of its
     * units so far (CTL-511), once it is within [lead] days of its end (what a new offer for the good would give the
     * farmer to plant): the same amount to the same seller, starting the night after it ends, unless that seller
     * already brings that good after it (a renewal signed) or an offer for it waits for that seller (a renewal or an
     * open offer). Each part of an offer signed in parts (CTL-513) renews on its own. Only goods [renewable] says
     * (CTL-848: a vendor's, those it listed last week).
     */
    protected fun renewContracts(keep: Long, lead: (String) -> Int, renewable: (String) -> Boolean = { true }) {
        val t = state.tunables
        val today = state.date.day
        val mine = state.contractsOf(playerId, OrderSide.BUY)
        mine.filter { it.signed && renewable(it.itemId) && it.lastDay - today < lead(it.itemId) }.forEach { ending ->
            val due = ending.delivered + ending.missed
            if (due == 0L || ending.delivered * 100 < due * t.brainContractRenewPercent) return@forEach
            val follows = mine.any {
                it.id != ending.id && it.itemId == ending.itemId && if (it.signed) {
                    it.seller == ending.seller && it.lastDay > ending.lastDay
                } else {
                    it.to == null || it.to == ending.seller
                }
            }
            if (follows) return@forEach
            offerContract(ending.itemId, ending.kgPerDay, ending.lastDay + 1 - today, keep = keep, to = ending.seller)
        }
    }

    /** Units of [itemId] this brain's signed contracts bring on the next [nights] nights, tonight's included. */
    protected fun contractIncoming(itemId: String, nights: Int): Long {
        val today = state.date.day
        return signedContracts(OrderSide.BUY).filter { it.itemId == itemId }.sumOf { contract ->
            val from = maxOf(today, contract.firstDay)
            val to = minOf(today + nights - 1, contract.lastDay)
            (to - from + 1).coerceAtLeast(0) * contract.kgPerDay
        }
    }

    /** Thrown by [act] when the next action would end after today's [dayEnds]: the style goes to bed. */
    private class DayOver : RuntimeException()

    private companion object {
        /** One-off purchases (furniture too, CTL-854) and the season's land tax (an [upcomingBills] item), left out of the running costs. */
        val ONE_OFF =
            setOf(MoneyFlow.UPGRADES, MoneyFlow.FURNITURE, MoneyFlow.VEHICLES, MoneyFlow.ANIMALS, MoneyFlow.LAND_TAX)

        /** Days of the vendors' sales a seller's board orders look back on ([vendorSales]). */
        const val VENDOR_WEEK = 7
    }
}
