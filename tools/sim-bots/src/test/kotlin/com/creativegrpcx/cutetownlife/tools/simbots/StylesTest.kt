package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Brain
import com.creativegrpcx.cutetownlife.core.ai.FarmerBrain
import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.ai.WorkerBrain
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Tier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

class StylesTest {
    private fun vendor(style: Style, start: GameState = GameState.newVendor(seed = 1), seed: Int = 1) =
        VendorBrain(Table(start), SOLO_PLAYER_ID, style, seed)

    /** A worker allowed 3 shifts a day, so a careful one works past 14:00 (the styles are tested, not the cap). */
    private fun worker(style: Style, seed: Int = 1, overrides: Map<String, Int> = emptyMap()) = WorkerBrain(
        Table(
            GameState.newWorker(
                seed = 1,
                Balance.DEFAULT.withOverrides(
                    (mapOf("maxShiftsADay" to 3) + overrides).mapValues {
                        JsonPrimitive(it.value)
                    },
                ),
            ),
        ),
        SOLO_PLAYER_ID,
        style,
        seed,
    )

    /** Each day's bedtime: when the bot's Sleep started. */
    private fun Brain.bedtimes(): Map<GameDate, Clock> = log.filter { it.action == Action.Sleep }.associate {
        it.date to
            it.at
    }

    /**
     * The days on which the bot did something besides going to bed; giving an empty stall up (CTL-412, an idle off
     * day's one errand) doesn't count.
     */
    private fun Brain.activeDays(): Set<GameDate> =
        log.filter { it.action != Action.Sleep && it.action != Action.GiveUpStall }.map { it.date }.toSet()

    @Test
    fun casualIsInBedByTwoAndSkipsADayAWeek() {
        val casual = worker(Style.CASUAL).apply { play(7) }
        val bedtimes = casual.bedtimes()
        assertEquals(7, bedtimes.size)
        bedtimes.values.forEach { assertTrue(it <= Clock.at(14, 0), "in bed at $it") }
        // The last action of every day ends by 14:00 (a 4-hour shift from 10:00 does, one from 13:00 wouldn't).
        casual.log.filter { it.action != Action.Sleep }.groupBy { it.date }.forEach { (date, actions) ->
            assertTrue(actions.last().at < Clock.at(14, 0), "$date: ${actions.last()}")
        }
        assertEquals(6, casual.activeDays().size)
        assertEquals(0, casual.rejections.size)

        // A careful worker works into the evening on the same days.
        val careful = worker(Style.CAREFUL).apply { play(7) }
        assertTrue(careful.bedtimes().values.all { it > Clock.at(14, 0) }, "${careful.bedtimes()}")
        assertEquals(7, careful.activeDays().size)
    }

    @Test
    fun casualListsAQuarterOfItsGoodsAtTheWrongTier() {
        val casual = vendor(Style.CASUAL).apply { play(56) }
        val tiers = casual.log.mapNotNull { (it.action as? Action.StockStall)?.tier }
        val off = tiers.count { it != Tier.FAIR }
        assertTrue(tiers.size >= 50, "${tiers.size} listings")
        assertTrue(off in tiers.size * 10 / 100..tiers.size * 40 / 100, "$off of ${tiers.size} off tier")
        assertTrue(Tier.CHEAP in tiers && Tier.PREMIUM in tiers, "$tiers")
        assertEquals(
            listOf(Tier.FAIR),
            vendor(Style.CAREFUL).apply { play(56) }.log.mapNotNull {
                (it.action as? Action.StockStall)?.tier
            }.distinct(),
        )
    }

    @Test
    fun idleActsOnOneDayInSevenForAShortMorning() {
        val idle = vendor(Style.IDLE).apply { play(7) }
        assertEquals(1, idle.activeDays().size)
        assertTrue(idle.bedtimes().values.all { it <= Clock.at(10, 0) }, "${idle.bedtimes()}")
        val onDays = vendor(Style.IDLE).apply { play(28) }.activeDays().map { (it.day - 1) % 7 }
        assertEquals(4, onDays.size)
        assertEquals(1, onDays.distinct().size)

        // The farmer keeps the business ticking in that morning: it plants.
        val farmer = FarmerBrain(Table(GameState.newFarmer(seed = 1)), SOLO_PLAYER_ID, Style.IDLE, 1).apply { play(7) }
        assertTrue(farmer.log.any { it.action is Action.Plant }, "${farmer.log}")
    }

    @Test
    fun greedyBorrowsWhenTheLoanPaysForItself() {
        // Cash holds the vendor back: ₱1,500 buys a small morning, and ₱5,000 more would earn far more than the
        // loan's interest a day (₱250 over 28 days, about ₱9).
        val poor = GameState.newVendor(seed = 1).let { it.copy(players = it.players.map { p -> p.copy(cash = 1_500) }) }
        val greedy = vendor(Style.GREEDY, poor).apply { play(7) }
        val loans = greedy.log.filter { it.action is Action.TakeLoan }
        assertEquals(1, loans.size, "${greedy.log}")
        assertEquals(Action.TakeLoan(Balance.DEFAULT.maxLoan), loans.single().action)
        assertEquals(GameDate(1), loans.single().date)
        assertEquals(0, greedy.rejections.size)

        assertTrue(vendor(Style.CAREFUL, poor).apply { play(7) }.log.none { it.action is Action.TakeLoan })
        // A farmer's plots, not its cash, hold it back: more cash earns nothing, so no loan.
        val farmer = FarmerBrain(Table(GameState.newFarmer(seed = 1)), SOLO_PLAYER_ID, Style.GREEDY, 1).apply {
            play(7)
        }
        assertTrue(farmer.log.none { it.action is Action.TakeLoan })
        // With interest made dear, the same vendor doesn't borrow.
        val dear = poor.copy(tunables = poor.tunables.copy(loanInterestPercent = 2_000))
        assertTrue(vendor(Style.GREEDY, dear).apply { play(7) }.log.none { it.action is Action.TakeLoan })
    }

    @Test
    fun theSameSeedAndStyleGiveTheSameActions() {
        val scenario = Scenarios.named("styles-vendor")
        fun actions(seed: Int) = World(scenario.actors, seed).apply { play(28) }.seats.map { it.bot.log.toList() }
        assertEquals(actions(1), actions(1))
        assertNotEquals(actions(1), actions(2))
        // The style stream is the actor's own: the world's weather is the same whatever the styles. Harvest quality
        // rolls on the world's stream too (CTL-310), so a farmer whose harvests the styled vendors' market moves would
        // shift the weather through its own harvests, not through a style roll: the farmer stays out of this world.
        val noHarvests = scenario.actors.filter { it.role != Role.FARMER }
        val careful = noHarvests.map { it.copy(style = Style.CAREFUL) }
        fun weather(actors: List<ActorSpec>) = World(actors, 1).let { world ->
            List(28) {
                world.play(1)
                world.state.weather
            }
        }
        assertEquals(weather(noHarvests), weather(careful))
    }

    @Test
    fun styleNumbersAreTunables() {
        val bot = worker(Style.CASUAL, overrides = mapOf("casualBedtime" to Clock.at(18, 0).minutes)).apply { play(7) }
        assertTrue(bot.bedtimes().values.any { it > Clock.at(14, 0) }, "${bot.bedtimes()}")
        assertTrue(bot.bedtimes().values.all { it <= Clock.at(18, 0) }, "${bot.bedtimes()}")
    }

    @Test
    fun theNewScenariosRunAYear() {
        listOf("styles-farmer", "styles-vendor", "idle-server", "one-role", "la-nina").forEach { name ->
            val run = runWorld(Scenarios.named(name), seeds = 1, years = 1).single()
            assertEquals(GameDate.DAYS_PER_YEAR + 1, run.world.state.date.day, name)
            val rejections = run.world.seats.flatMap { it.bot.rejections }
            assertEquals(0, rejections.size, "$name: $rejections")
        }
        val laNina = Scenarios.named("la-nina")
        assertEquals(Scenarios.named("solo").actors, laNina.actors)
        val tunables = Balance.DEFAULT.withOverrides(laNina.overrides)
        Balance.DEFAULT.rainChancePercent.forEach { (season, percent) ->
            assertTrue(tunables.rainChancePercent.getValue(season) > percent, "$season")
        }
        assertEquals(6, Scenarios.named("idle-server").actors.count { it.style == Style.IDLE })
    }
}
