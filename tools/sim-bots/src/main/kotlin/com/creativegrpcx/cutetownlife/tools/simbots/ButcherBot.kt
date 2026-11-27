package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.marketClosedByStorm

/**
 * A butcher. It buys the livestock permit, fills the coop with chicks and, from Livestock 2, the pen with piglets;
 * feeds everything every day (buying a week of feed when the stock runs short) and keeps the hens laying. A ready
 * pig is butchered only on a day the market is open, so the pork (2 days' shelf) goes straight onto the stall.
 * Every morning it puts its eggs and meat on the stall at Fair, but only goods the stall market takes
 * ([Balance.VILLAGE_DEMAND]); on a super typhoon day the market is closed and it only feeds. A typhoon day lays no
 * eggs, which needs nothing from the bot.
 */
class ButcherBot(table: Table, playerId: String) : Bot(table, playerId) {
    constructor(seed: Int, start: GameState = GameState.newButcher(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Butcher"

    override fun planDay() {
        val open = !state.marketClosedByStorm
        if (open) {
            player.animals.filter { it.kind == AnimalKind.PIG && it.grown }.forEach { act(Action.Butcher(it.id)) }
            sell()
        }
        buyAnimals()
        feed()
    }

    private fun sell() {
        PRODUCTS.forEach { itemId ->
            val units = player.inventory.count(itemId)
            if (units == 0L) return@forEach
            when {
                itemId in Balance.VILLAGE_DEMAND && !player.stallSuspended ->
                    act(Action.StockStall(itemId, units, Tier.FAIR))

                itemId in Wholesale.goods && Wholesale.isOpen(player.clock) ->
                    act(Action.SellWholesale(itemId, units))
            }
        }
    }

    private fun buyAnimals() {
        if (!player.livestockPermit) {
            if (player.cash < Balance.LIVESTOCK_PERMIT_PRICE + CASH_BUFFER) return
            act(Action.BuyPermit)
        }
        while (player.animals.count { it.kind == AnimalKind.CHICKEN } < player.coopCapacity &&
            player.cash >= Balance.CHICK_PRICE + CASH_BUFFER
        ) {
            act(Action.BuyAnimal(AnimalKind.CHICKEN))
        }
        while (player.level(Skill.LIVESTOCK) >= Balance.PIGLET_LIVESTOCK_LEVEL &&
            player.animals.count { it.kind == AnimalKind.PIG } < player.penCapacity &&
            player.cash >= Balance.PIGLET_PRICE + CASH_BUFFER
        ) {
            act(Action.BuyAnimal(AnimalKind.PIG))
        }
    }

    private fun feed() {
        if (player.animals.isEmpty()) return
        val daily = player.animals.sumOf { it.feedGrams }
        if (player.feedGrams < daily) {
            val kg = (daily * FEED_DAYS - player.feedGrams + 999) / 1_000
            if (feedPrice(player, kg) <= player.cash) act(Action.BuyFeed(kg))
        }
        if (player.feedGrams >= daily) act(Action.FeedAnimals)
    }

    private companion object {
        val PRODUCTS = listOf(ItemIds.EGG, ItemIds.CHICKEN_MEAT, ItemIds.PORK)

        /** Cash kept back for the night's stall rent. */
        const val CASH_BUFFER = 200L

        /** Feed bought at a time, in days of the herd's need. */
        const val FEED_DAYS = 7L
    }
}
