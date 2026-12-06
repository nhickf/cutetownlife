package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.ButcherBrain
import com.creativegrpcx.cutetownlife.core.ai.DayReport
import com.creativegrpcx.cutetownlife.core.ai.FarmerBrain
import com.creativegrpcx.cutetownlife.core.ai.FisherBrain
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.ai.WorkerBrain
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BotsTest {
    @Test
    fun botsAreDeterministicPerSeed() {
        SEEDS.forEach { seed ->
            assertEquals(FarmerBrain(seed).play(30), FarmerBrain(seed).play(30), "farmer seed $seed")
            assertEquals(VendorBrain(seed).play(30), VendorBrain(seed).play(30), "vendor seed $seed")
            assertEquals(ButcherBrain(seed).play(30), ButcherBrain(seed).play(30), "butcher seed $seed")
            assertEquals(WorkerBrain(seed).play(30), WorkerBrain(seed).play(30), "worker seed $seed")
            assertEquals(FisherBrain(seed).play(30), FisherBrain(seed).play(30), "fisher seed $seed")
        }
    }

    @Test
    fun botsNeverTryAnActionTheEngineRefuses() {
        SEEDS.forEach { seed ->
            bots(seed).forEach { bot ->
                bot.play(60)
                assertEquals(emptyList(), bot.rejections, "${bot.name} seed $seed")
            }
        }
    }

    @Test
    fun theFarmerPlantsTheBestInSeasonCrop() {
        assertEquals(ItemIds.TOMATO, FarmerBrain.bestCrop(Season.DRY, Role.FARMER).id)
        assertEquals(Season.RAINY, FarmerBrain.bestCrop(Season.RAINY, Role.FARMER).crop!!.bestSeason)
        assertEquals(ItemIds.CABBAGE, FarmerBrain.bestCrop(Season.COOL, Role.FARMER).id)

        val bot = FarmerBrain(seed = 1).apply { play(1) }
        assertTrue(bot.state.players.single().plots.all { it is Plot.Growing && it.cropId == ItemIds.TOMATO })
    }

    @Test
    fun theFarmerSellsEveryHarvestBeforeEight() {
        val bot = FarmerBrain(seed = 1).apply { play(30) }
        val sales = bot.log.filter { it.action is Action.SellWholesale }
        assertTrue(sales.isNotEmpty())
        assertTrue(sales.all { it.at < Clock.at(8, 0) }, "$sales")
        val harvested = bot.log.filter { it.action is Action.Harvest }.map { it.date }.toSet()
        assertEquals(harvested, sales.map { it.date }.toSet())
    }

    @Test
    fun theFarmerOnlyWatersWhatTheRainDidnt() {
        val bot = FarmerBrain(seed = 3).apply { play(GameDate.DAYS_PER_SEASON * 2) }
        val rainyDays = bot.log.map { it.date }.distinct().filter { day ->
            bot.log.none { it.date == day && it.action is Action.Water }
        }
        assertTrue(rainyDays.isNotEmpty(), "seed 3 should have rain in Dry or Rainy")
    }

    @Test
    fun theVendorStocksAtFairByTheTimeBuyersArrive() {
        val bot = VendorBrain(seed = 1).apply { play(30) }
        val morning = bot.log.filter { it.action is Action.StockStall && it.at < Clock.at(12, 0) }
        assertTrue(morning.isNotEmpty())
        // Stocking takes 15 minutes, so a listing started by 05:45 is on display at 06:00.
        assertTrue(morning.all { it.at <= Clock.at(5, 45) }, "$morning")
        assertTrue(morning.all { (it.action as Action.StockStall).tier == Tier.FAIR })
        val buys = bot.log.filter { it.action is Action.BuyWholesale }
        assertTrue(buys.all { it.at < Clock.at(6, 0) }, "$buys")
    }

    @Test
    fun theVendorRestocksAtThreeWhenTheMorningSoldOut() {
        // With little cash the vendor lists a few units, which are (nearly) gone by 15:00. A wide display leaves it
        // room for the reserve (Design Review B2).
        val wide = GameState.newVendor(seed = 1, Balance.DEFAULT.copy(displayAllowance = 200, stallCap = 200))
        val poor = wide.let { it.copy(players = listOf(it.players.single().copy(cash = 900))) }
        val bot = VendorBrain(seed = 1, start = poor).apply { play(1) }
        val restocks = bot.log.filter { it.action is Action.StockStall && it.at == Clock.at(14, 45) }
        assertTrue(restocks.isNotEmpty(), "${bot.log}")
    }

    @Test
    fun theReportHasEveryBotAndSeedWithTheTargets() {
        val text = report(runAll())
        SEEDS.forEach { seed ->
            listOf("Farmer", "Vendor", "Butcher", "Worker", "Fisher").forEach { bot ->
                assertTrue(Regex("""$bot\s+$seed\s""").containsMatchIn(text), text)
            }
        }
        listOf("P300–P500", "P1,800–P2,500", "P400–P700", "P2,000–P2,800", "-P10 or more", "P350–P500", "P700–P900")
            .forEach { assertTrue(it in text, "$it\n$text") }
    }

    @Test
    fun theReportFlagsNegativeCash() {
        val night = NightSummary(GameDate(1), emptyList(), Weather.CLEAR)
        val days = List(30) { DayReport(GameDate(it + 1), 0, if (it == 3) -50 else 100, Weather.CLEAR, night) }
        val text = report(listOf(BotRun("Vendor", seed = 9, days = days, rejections = 0)))
        assertTrue("-P50  NEGATIVE" in text, text)
        assertTrue("Vendor seed 9" in text, text)
    }

    @Test
    fun aDayWithAnUpgradeCountsItsNetWithoutThePurchase() {
        // CTL-834: the cash report leaves upgrades out (operating income), so a P25,000 house doesn't sink the week.
        val flows = mapOf(MoneyFlow.TOWN_BUYERS to 1_500L, MoneyFlow.UPGRADES to -25_000L)
        val night =
            NightSummary(
                GameDate(1),
                listOf(PlayerNight("p", emptyList(), 0, emptyMap(), flows = flows)),
                Weather.CLEAR,
            )
        val day = DayReport(GameDate(1), cashBefore = 30_000, cashAfter = 6_500, Weather.CLEAR, night)
        assertEquals(-23_500, day.net)
        assertEquals(1_500, day.operatingNet)
        val quiet =
            DayReport(GameDate(2), 6_500, 8_000, Weather.CLEAR, NightSummary(GameDate(2), emptyList(), Weather.CLEAR))
        val run = BotRun("Fisher", seed = 1, days = List(30) { if (it == 0) day else quiet }, rejections = 0)
        assertEquals(1_500, run.week1Average)
    }
}
