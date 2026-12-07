package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.displayRoom
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-885: with [Tunables.butcherPostsSellOrders] a butcher posts on the board only its [butcherSurplus], what its
 * stall won't sell today or tomorrow (less what buy orders took), never its contracts' units nor the eggs held for the
 * next pork day; for 1 day while the vendors' afternoon run is on, else [Tunables.brainOrderDays].
 */
class ButcherSurplusPostsTest {
    private val t: Tunables = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap(), butcherPostsSellOrders = true)
    private val run: Tunables = t.copy(boardBrains = t.boardBrains.copy(vendorAfternoonBoard = true))
    private val today = GameDate(20)
    private val yesterday = GameDate(19)

    private fun butcher(inventory: Inventory, hens: Int = 2, tunables: Tunables = t): Player {
        val player = GameState.newButcher(seed = 1, tunables).players.single()
        return player.copy(
            inventory = inventory,
            animals = List(hens) {
                Animal(it + 1, AnimalKind.CHICKEN, fedDays = tunables.livestock.chickenAdultFedDays)
            },
            stall = Stall(),
            livestockPermit = true,
            feedGrams = 100_000,
        )
    }

    private fun vendor(sold: Map<String, Long>, tunables: Tunables = t): Player =
        GameState.newVendor(seed = 1, tunables).players.single().copy(id = "p2", soldYesterday = sold)

    private fun world(vararg players: Player, tunables: Tunables = t, contracts: List<Contract> = emptyList()) =
        GameState(date = today, players = players.toList(), rngState = 1, tunables = tunables, contracts = contracts)
            .copy(nextContractId = 10)

    /** The pork stall's display room today (the same tomorrow: no pork sold yesterday). */
    private val room: Long = world(butcher(Inventory())).displayRoom("p1", ItemIds.PORK)

    /** The butcher's sell orders for [itemId] on the board after its day. */
    private fun ButcherBrain.posted(itemId: String): List<BoardOrder> =
        state.board.filter { it.itemId == itemId && it.playerId == "p1" && it.side == OrderSide.SELL }

    private fun play(start: GameState): ButcherBrain = ButcherBrain(Table(start), "p1").apply { playDay() }

    @Test
    fun aButcherWhoseStallCanShowAllItsPorkTodayAndTomorrowPostsNone() {
        listOf(room + 3, 2 * room).forEach { pork ->
            val start = world(
                butcher(Inventory().add(ItemIds.PORK, pork, today)),
                vendor(mapOf(ItemIds.PORK to 50L)),
            )
            assertEquals(0, start.butcherSurplus("p1", ItemIds.PORK))
            val brain = play(start)
            assertTrue(brain.posted(ItemIds.PORK).isEmpty(), "$pork kg: ${brain.state.board}")
            assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
        }
    }

    @Test
    fun beyondTodaysAndTomorrowsRoomItPostsTheRest() {
        val start = world(
            butcher(Inventory().add(ItemIds.PORK, 2 * room + 7, today)),
            vendor(mapOf(ItemIds.PORK to 50L)),
        )
        val brain = play(start)
        assertEquals(7, brain.posted(ItemIds.PORK).single().quantity)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun porkThatSpoilsTonightBeyondTodaysRoomIsPostedExactly() {
        val start = world(
            butcher(Inventory().add(ItemIds.PORK, room + 5, yesterday)),
            vendor(mapOf(ItemIds.PORK to 50L)),
        )
        assertEquals(5, start.butcherSurplus("p1", ItemIds.PORK), "what spoils tonight beyond today's room")
        val brain = play(start)
        assertEquals(5, brain.posted(ItemIds.PORK).single().quantity)
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aContractsUnitsAreNeverPosted() {
        fun posted(contracts: List<Contract>): Long {
            val price = world(butcher(Inventory()), vendor(emptyMap())).wholesaleMidPrice("p2", ItemIds.EGG)
            val signed = contracts.map { it.copy(price = price) }
            val start = world(
                butcher(Inventory().add(ItemIds.EGG, 60, today), hens = 8),
                vendor(mapOf(ItemIds.EGG to 200L)),
                contracts = signed,
            )
            val brain = play(start)
            assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
            return brain.posted(ItemIds.EGG).sumOf { it.quantity }
        }
        // Signed for 5 eggs a night from tonight: those 5 stay home for the delivery.
        val contract = Contract(
            id = 1,
            offeredBy = "p2",
            side = OrderSide.BUY,
            itemId = ItemIds.EGG,
            kgPerDay = 5,
            price = 0,
            days = 14,
            startsIn = 1,
            offeredOn = today.day - 1,
            signedBy = "p1",
            firstDay = today.day,
        )
        val free = posted(emptyList())
        assertTrue(free > 0, "eggs beyond the stall are posted")
        assertEquals(free - 5, posted(listOf(contract)))
    }

    @Test
    fun eggsHeldForAPorkDayAreNeverPosted() {
        val ready = t.livestock.pigReadyFedDays
        val start = world(
            butcher(Inventory().add(ItemIds.EGG, 30, yesterday)).let {
                it.copy(
                    animals = it.animals + Animal(id = 99, kind = AnimalKind.PIG, fedDays = ready - 3),
                    tally = it.tally.copy(animalsButchered = 1),
                )
            },
            vendor(mapOf(ItemIds.EGG to 100L)),
        )
        val forPork = start.eggsHeldForPork("p1")
        assertTrue(forPork > 0, "fresh eggs wait for the pork day")
        val brain = play(start)
        assertEquals(30 - forPork, brain.posted(ItemIds.EGG).sumOf { it.quantity }, "only the rest goes up")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun ordersLastOneDayWhileTheAfternoonRunIsOn() {
        fun lastDay(tunables: Tunables): Int {
            val start = world(
                butcher(Inventory().add(ItemIds.PORK, 2 * room + 7, today), tunables = tunables),
                vendor(mapOf(ItemIds.PORK to 50L), tunables),
                tunables = tunables,
            )
            return play(start).posted(ItemIds.PORK).single().lastDay
        }
        assertEquals(today.day, lastDay(run), "1 day: the vendors fill it this evening")
        assertEquals(today.day + t.brainOrderDays - 1, lastDay(t), "brainOrderDays while the run is off")
    }
}
