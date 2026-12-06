package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-308: eggs, chicken meat and pork in the village's demand, at the stall and the wholesale market. */
class AnimalProductsTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    @Test
    fun theVillageEatsAnimalProducts() {
        assertEquals(240, t.villageDemand[ItemIds.EGG])
        assertEquals(25, t.villageDemand[ItemIds.CHICKEN_MEAT])
        assertEquals(35, t.villageDemand[ItemIds.PORK])
        listOf(ItemIds.EGG, ItemIds.CHICKEN_MEAT, ItemIds.PORK).forEach { assertTrue(it in Wholesale.goods(t), it) }
    }

    @Test
    fun aStallSellsEggsAgainstEggDemand() {
        // 30 eggs on display from 06:00: the NPC vendors bring the rest of each wave's 240-a-day demand. No haggles
        // (HaggleTest), so the income is the market's price.
        val noHaggles = Balance.DEFAULT.copy(haggling = HaggleTunables(chancePercent = 0))
        val stall = GameState.new(seed = 1, noHaggles).withPlayer {
            it.copy(
                clock = Clock.at(5, 45),
                stall = Stall(),
                inventory = it.inventory.add(ItemIds.EGG, 30, GameDate.FIRST),
                soldYesterday = mapOf(ItemIds.EGG to 20), // room for all 30
            )
        }.act(Action.StockStall(ItemIds.EGG, 30, Tier.FAIR))
        val day = StallSales.resolve(stall, withGoods = true)
        val sale = day.sales.single()
        assertEquals(ItemIds.EGG, sale.itemId)
        assertEquals(30, sale.sold)
        val eggs = day.goods.single { it.itemId == ItemIds.EGG }
        assertEquals(240, eggs.demand)
        assertEquals(240 - 30, eggs.npcBrought) // the NPCs fill the gap the 30 eggs leave
        assertEquals(Catalog.item(ItemIds.EGG).basePrice.toDouble(), eggs.price, 1e-9) // 100% of D: base
        assertEquals(total(eggs.price, 30), sale.income)
    }

    @Test
    fun theWholesaleMarketBuysAndSellsEggsAndPork() {
        val trader = GameState.new(seed = 1).withPlayer {
            it.copy(cash = 50_000, inventory = it.inventory.add(ItemIds.PORK, 10, GameDate.FIRST))
        }
        val sold = trader.act(Action.SellWholesale(ItemIds.PORK, 10))
        assertEquals(trader.wholesaleStock.getValue(ItemIds.PORK) + 10, sold.wholesaleStock.getValue(ItemIds.PORK))
        assertTrue(sold.player.cash > trader.player.cash)
        val bought = sold.act(Action.BuyWholesale(ItemIds.EGG, 24))
        assertEquals(24, bought.player.inventory.count(ItemIds.EGG))
        assertEquals(sold.wholesaleStock.getValue(ItemIds.EGG) - 24, bought.wholesaleStock.getValue(ItemIds.EGG))
        assertEquals(mapOf(ItemIds.PORK to 10L), bought.wholesaleSoldToday)
    }

    @Test
    fun butcheringPaysFortyXpPerAnimal() {
        // Two grown animals, one butchering each: 40 Livestock XP per animal (no core bonus without a role; CTL-830).
        val barn = GameState.new(seed = 1).withPlayer {
            it.copy(
                animals = listOf(
                    Animal(1, AnimalKind.CHICKEN, fedDays = t.livestock.chickenAdultFedDays),
                    Animal(2, AnimalKind.PIG, fedDays = t.livestock.pigReadyFedDays),
                ),
            )
        }
        val one = barn.act(Action.Butcher(1))
        assertEquals(40_000L, one.player.skillMilliXp[Skill.LIVESTOCK])
        val two = one.act(Action.Butcher(2))
        assertEquals(80_000L, two.player.skillMilliXp[Skill.LIVESTOCK])
        assertEquals(40, t.xpPerAction.getValue(XpAction.BUTCHER)) // CTL-830 (was 60)
        assertEquals(t.livestock.porkYield, two.player.inventory.count(ItemIds.PORK))
    }

    @Test
    fun aHenLaysTheTunableEggsAFedDay() {
        val laying = t.copy(livestock = t.livestock.copy(eggsPerHenPerDay = 3), stormTenthsPerSeason = emptyMap())
        val hens = GameState.new(seed = 1, laying).withPlayer {
            it.copy(animals = List(2) { i -> Animal(i + 1, AnimalKind.CHICKEN, fedDays = 7, fedToday = true) })
        }
        assertEquals(6, hens.act(Action.Sleep).player.inventory.count(ItemIds.EGG))
    }
}
