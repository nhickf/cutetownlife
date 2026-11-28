package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/** A day's weather. Rain waters every plot that day. Storms are rolled on top of it ([Storm]). */
@Serializable
enum class Weather {
    /** No rain: crops need watering. */
    CLEAR,

    /** Every growing plot is watered for the day. */
    RAIN,
}

/**
 * One player's night: stall [sales], the [rent] charged, the units [spoiled] per item, and the [debt] owed to the
 * Village Fund afterwards (rent or loan payments the player couldn't pay). [loanPayment] is the loan payment due
 * tonight (paid or added to debt) and [interest] the savings interest paid on the season's last night. [flows] are
 * the day's money totals by [MoneyFlow] (the night's included) and [activeMinutes] the clock time spent on actions.
 */
@Serializable
data class PlayerNight(
    val playerId: String,
    val sales: List<StallSale>,
    val rent: Long,
    val spoiled: Map<String, Long>,
    val debt: Long = 0,
    val loanPayment: Long = 0,
    val interest: Long = 0,
    val flows: Map<MoneyFlow, Long> = emptyMap(),
    val activeMinutes: Int = 0,
)

/**
 * What happened on the night of [night], for the UI and the bots. [weatherTomorrow] is the next day's weather,
 * [stormWarnings] the storms announced so far and still to land, and [landfall] the storm landing tomorrow morning.
 * [goods] is the day's stall market, one entry per good the village buys.
 */
@Serializable
data class NightSummary(
    val night: GameDate,
    val players: List<PlayerNight>,
    val weatherTomorrow: Weather,
    val stormWarnings: List<Storm> = emptyList(),
    val landfall: Storm? = null,
    val goods: List<GoodDay> = emptyList(),
)

/**
 * The night, in the design doc's order: 1. stall sales, 2. rent and permits, then loan payments and savings
 * interest, 3. crops grow and animals grow and
 * lay, 4. goods age and spoil,
 * 5. wholesale stock drifts, 6. tomorrow's weather is rolled, then the storms for the coming days. Then the date
 * moves on, a storm landing that morning makes landfall, the clock goes back to 05:00, and rain waters the plots for
 * the new day. The [NightSummary] is kept on the state.
 */
internal fun GameState.endDay(): GameState {
    // 1. Stall sales: income less tax paid, unsold goods back to the inventory (still aging), stalls cleared.
    val stallDay = StallSales.resolve(this, withGoods = true)
    var state = stallDay.state

    // 2. Rent (wages join later). What cash can't cover becomes debt; cash never goes negative. On the last night
    // of a season the livestock permit is renewed for the next one (feed is bought ahead, at the cooperative).
    // After rent, the loan payment (unpaid: debt and a credit point), then savings: tonight's balance counts towards
    // the season's lowest, and the season's last night pays interest on it.
    val rent = state.players.associate { it.id to if (it.stall != null) tunables.stallRent else 0L }
    val newSeason = date.next().season != date.season
    state = state.copy(
        players = state.players.map { player ->
            val renewed = if (newSeason && player.livestockPermit) {
                player.charge(tunables.livestockPermitRenewal, unpaidRent = false)
                    .flow(MoneyFlow.PERMITS, -tunables.livestockPermitRenewal)
            } else {
                player
            }
            renewed.charge(rent.getValue(player.id)).flow(MoneyFlow.RENT, -rent.getValue(player.id))
                .loanPaid(tunables)
                .savingsOvernight(tunables, date)
        },
    )
    val loanPayment = players.associate { it.id to (it.loan?.dailyPayment ?: 0L) }
    val interest = state.players.associate { player -> player.id to player.savings - player(player.id).savings }

    // 3. Crops grow if they were watered (or it rained); fed animals grow, and adult chickens lay (not on a
    // typhoon day).
    val lay = stormToday?.strength != StormStrength.TYPHOON
    state = state.copy(
        players = state.players.map { p ->
            p.copy(plots = p.plots.map { it.grownOvernight() }).animalsOvernight(tunables, date, lay)
        },
    )

    // 4. Goods age; spoiled batches are removed.
    val spoiled = mutableMapOf<String, Map<String, Long>>()
    state = state.copy(
        players = state.players.map { player ->
            val extra = if (player.iceBox) tunables.iceBoxExtraDays else 0
            val (kept, gone) = player.inventory.spoil(date, extra)
            spoiled[player.id] = gone
            player.copy(inventory = kept)
        },
    )

    // 5. Wholesale stock drifts back toward normal.
    state =
        state.copy(
            wholesaleStock = state.wholesaleStock.mapValues { (id, stock) ->
                Wholesale.drifted(tunables, id, stock)
            },
        )

    // 6. Tomorrow's weather, from the game's own random stream.
    val tomorrow = date.next()
    val random = SeededRandom(rngState)
    val rain = random.nextDouble() * 100 < tunables.rainChancePercent.getValue(tomorrow.season)
    val weather = if (rain) Weather.RAIN else Weather.CLEAR

    // Then storms: one roll for a landing day a few days out; a storm landing tomorrow makes landfall below.
    val storms = state.storms + listOfNotNull(rollStorm(tunables, random, tomorrow))
    val landfall = storms.firstOrNull { it.landsOn == tomorrow }

    val summary = NightSummary(
        night = date,
        players = state.players.map { player ->
            PlayerNight(
                playerId = player.id,
                sales = stallDay.sales.filter { it.playerId == player.id },
                rent = rent.getValue(player.id),
                spoiled = spoiled.getValue(player.id),
                debt = player.debt,
                loanPayment = loanPayment.getValue(player.id),
                interest = interest.getValue(player.id),
                flows = player.flowsToday,
                activeMinutes = player.activeMinutesToday,
            )
        },
        weatherTomorrow = weather,
        stormWarnings = storms.filter { it.announcedOn <= date && it.landsOn > tomorrow },
        landfall = landfall,
        goods = stallDay.goods,
    )
    val landed = if (landfall != null) state.landfall(landfall) else state
    return landed.copy(
        date = tomorrow,
        rngState = random.state,
        weather = weather,
        lastNight = summary,
        storms = storms.filter { it.landsOn > tomorrow },
        stormToday = landfall,
        players = landed.players.map { player ->
            val plots = if (rain) player.plots.map { it.rainedOn() } else player.plots
            player.copy(clock = Clock.DAY_START, plots = plots, bedtime = null, actionsToday = emptyMap())
                .wokenUp(tunables, player.bedtime)
                .ledgerOvernight(newSeason)
        },
    )
}

/**
 * The morning after [bedtime]: full stamina after a night that started before midnight, less after a late one,
 * and a pending wake choice (stamina 0) after passing out. No bedtime (a night forced on a player still awake)
 * counts as passing out at 02:00.
 */
private fun Player.wokenUp(t: Tunables, bedtime: Bedtime?): Player = when {
    bedtime == null || bedtime.passedOut -> copy(stamina = 0, mustChooseWake = true)
    bedtime.at.isAfterMidnight -> copy(stamina = t.lateSleepStamina)
    else -> copy(stamina = Balance.MAX_STAMINA)
}

/**
 * Charges [amount] from cash; the part cash can't cover becomes debt. For rent ([unpaidRent]) it also counts as an
 * unpaid night towards suspending the stall.
 */
internal fun Player.charge(amount: Long, unpaidRent: Boolean = true): Player {
    if (amount <= 0) return this
    val paid = minOf(cash.coerceAtLeast(0), amount)
    val unpaid = amount - paid
    if (unpaid == 0L) return copy(cash = cash - paid)
    val nights = if (unpaidRent) unpaidRentDays + 1 else unpaidRentDays
    return copy(cash = cash - paid, debt = debt + unpaid, unpaidRentDays = nights)
}

/** The day's ledger is in the [NightSummary]; a new day starts at 0, and a new season moves the season's totals. */
private fun Player.ledgerOvernight(newSeason: Boolean): Player = copy(
    flowsToday = emptyMap(),
    activeMinutesToday = 0,
    flowsSeason = if (newSeason) emptyMap() else flowsSeason,
    lastSeasonFlows = if (newSeason) flowsSeason else lastSeasonFlows,
)
