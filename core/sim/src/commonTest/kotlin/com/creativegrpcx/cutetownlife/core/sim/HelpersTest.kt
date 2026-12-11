package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-980: helpers while a player is away from a server world. */
class HelpersTest {
    private val tomato = "tomato"

    /**
     * A server world with two humans, `p1` (a farmer on device "a", the host) and `p2` (a butcher on device "b") with
     * plenty of cash, and the AI neighbours of the other core roles in bed, as core:ai's Neighbors leaves them.
     */
    private fun world(): GameState {
        val world = GameState.newServer(seed = 11, humans = listOf(Role.FARMER, Role.BUTCHER))
        val devices = mapOf("p1" to "a", "p2" to "b")
        var state = world.copy(
            players = world.players.map {
                it.copy(deviceId = devices[it.id], cash = if (it.id == "p2") 10_000 else it.cash)
            },
        )
        state = reduce(state, Action.SetHost("a")).state
        return state.neighboursAsleep()
    }

    private fun GameState.neighboursAsleep(): GameState {
        var state = this
        players.filter { !it.human && it.bedtime == null }.forEach { state = state.acted(it.id, Action.Sleep) }
        return state
    }

    private fun GameState.acted(playerId: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(playerId, action))
        assertNull(outcome.rejection, "$action by $playerId")
        return outcome.state
    }

    private fun GameState.world(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** `p2` hires [helpers] and leaves. */
    private fun GameState.leaves(helpers: Action.HireHelpers): GameState =
        acted("p2", helpers).world(Action.SetAway("b", away = true))

    /** One night: the neighbours and `p1` go to bed while `p2` is away. */
    private fun GameState.night(): GameState {
        val asleep = neighboursAsleep().acted("p1", Action.Sleep)
        assertEquals(date.next(), asleep.date)
        return asleep
    }

    private fun GameState.p2(): Player = player("p2")

    private fun GameState.p2Night(): PlayerNight = lastNight!!.players.single { it.playerId == "p2" }

    private val farmhand = Action.HireHelpers(farmhand = true, animalKeeper = false, stallKeeper = false)
    private val keeper = Action.HireHelpers(farmhand = false, animalKeeper = true, stallKeeper = false)
    private val stallKeeper = Action.HireHelpers(farmhand = false, animalKeeper = false, stallKeeper = true)

    private fun growing(daysGrown: Int = 0) = Plot.Growing(
        cropId = tomato,
        daysGrown = daysGrown,
        wateredToday = false,
        daysNeeded = 4,
        yieldUnits = 25,
        regrowsLeft = 0,
    )

    private val ready = Plot.Ready(tomato, daysNeeded = 4, yieldUnits = 25, regrowsLeft = 0)

    private fun GameState.withP2(change: (Player) -> Player): GameState = updatePlayer("p2", change)

    @Test
    fun hiringSetsTheHelpersAndNoneClearsThem() {
        val hired = world().acted("p2", Action.HireHelpers(farmhand = true, animalKeeper = true, stallKeeper = false))
        assertEquals(Helpers(farmhand = true, animalKeeper = true), hired.p2().helpers)
        assertEquals(world().p2().clock, hired.p2().clock) // no clock
        val none = hired.acted("p2", Action.HireHelpers(farmhand = false, animalKeeper = false, stallKeeper = false))
        assertNull(none.p2().helpers)
    }

    @Test
    fun aiNeighboursDontHire() {
        val state = GameState.newServer(seed = 11, humans = listOf(Role.FARMER))
        val neighbour = state.players.first { !it.human }
        val refused = reduce(state, PlayerAction(neighbour.id, Action.HireHelpers(true, true, true)))
        assertEquals(Rejection.HumansOnly, refused.rejection)
        assertNull(refused.state.player(neighbour.id).helpers)
    }

    @Test
    fun theFarmhandWatersAndHarvestsIntoStorage() {
        val start = world().withP2 { it.copy(plots = listOf(growing(), ready, Plot.Empty)) }
        val after = start.leaves(farmhand).night()
        val p2 = after.p2()
        // Watered: it grew a night. Harvested: the plot is empty and the 25 kg are in the chest, not the bag.
        assertEquals(1, assertIs<Plot.Growing>(p2.plots[0]).daysGrown)
        assertEquals(Plot.Empty, p2.plots[1])
        assertEquals(Plot.Empty, p2.plots[2]) // never plants
        assertEquals(25L, p2.storage.count(tomato))
        assertEquals(0L, p2.inventory.count(tomato))
        val wages = 120L
        val night = after.p2Night()
        assertEquals(-wages, night.flows[MoneyFlow.HELPER_WAGES])
        assertEquals(FlowClass.SINK, MoneyFlow.HELPER_WAGES.flowClass)
        val helped = assertNotNull(night.helpers)
        assertEquals(1, helped.awayDay)
        assertEquals(1, helped.watered)
        assertEquals(mapOf(tomato to 25L), helped.harvested)
        assertEquals(wages, helped.wages)
        assertEquals(listOf(night), p2.awayNights)
    }

    @Test
    fun withoutAChestTheHarvestGoesIntoTheBag() {
        val start = world().withP2 {
            it.copy(
                plots = listOf(ready),
                furniture = it.furniture.copy(
                    placed = it.furniture.placed.filter { p ->
                        p.kind !=
                            FurnitureKind.CHEST
                    },
                ),
            )
        }
        val p2 = start.leaves(farmhand).night().p2()
        assertEquals(0L, p2.storage.count(tomato))
        assertEquals(25L, p2.inventory.count(tomato))
    }

    @Test
    fun theAnimalKeeperFeedsFromTheStockAndTheEggsComeIn() {
        val hens = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 7), Animal(2, AnimalKind.CHICKEN, fedDays = 7))
        val start = world().withP2 { it.copy(animals = hens, feedGrams = 1_000, inventory = Inventory()) }
        val after = start.leaves(keeper).night()
        val p2 = after.p2()
        assertEquals(600L, p2.feedGrams) // 2 × 200 g
        assertTrue(p2.animals.all { it.fedDays == 8 })
        assertEquals(2L, p2.inventory.count("egg"))
        val helped = assertNotNull(after.p2Night().helpers)
        assertEquals(2, helped.fed)
        assertEquals(2L, helped.eggs)
        assertEquals(100L, helped.wages)
    }

    @Test
    fun withoutAKeeperTheAnimalsGoHungry() {
        val hens = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 7))
        val start = world().withP2 { it.copy(animals = hens, feedGrams = 1_000, inventory = Inventory()) }
        val p2 = start.leaves(farmhand).night().p2()
        assertEquals(1_000L, p2.feedGrams)
        assertEquals(7, p2.animals.single().fedDays)
        assertEquals(0L, p2.inventory.count("egg"))
    }

    @Test
    fun theStallKeeperListsWhatWasLastListedFromTheBagAndStorage() {
        val start = world().withP2 {
            it.copy(
                stall = Stall(),
                lastListed = LastListed(0, mapOf(tomato to Tier.CHEAP)),
                inventory = Inventory.of(tomato to 8L),
                storage = Inventory.of(tomato to 30L),
            )
        }
        val listed = start.leaves(stallKeeper).helpersAtWork()
        val p2 = listed.state.player("p2")
        val listing = p2.stall!!.listings.single()
        assertEquals(Tier.CHEAP, listing.tier)
        assertEquals(20L, listing.quantity) // the display allowance: 8 from the bag, 12 from the chest
        assertEquals(0L, p2.inventory.count(tomato))
        assertEquals(18L, p2.storage.count(tomato))
        assertEquals(mapOf(tomato to 20L), listed.nights.getValue("p2").listed)
    }

    @Test
    fun stockingTheStallRemembersTheDaysListings() {
        val start = world().withP2 { it.copy(stall = Stall(), inventory = Inventory.of(tomato to 10L, "egg" to 10L)) }
        val stocked = start.acted("p2", Action.StockStall(tomato, 5, Tier.FAIR))
            .acted("p2", Action.StockStall("egg", 5, Tier.PREMIUM))
            .acted("p2", Action.StockStall(tomato, 5, Tier.CHEAP))
        assertEquals(LastListed(1, mapOf(tomato to Tier.CHEAP, "egg" to Tier.PREMIUM)), stocked.p2().lastListed)
    }

    @Test
    fun theStallKeepersBuyersTake70PercentAndItTakesItsCut() {
        val listing = StallListing(tomato, listOf(Batch(20, GameDate.FIRST)), Tier.FAIR, stockedAt = Clock.DAY_START)
        val base = world().withP2 { it.copy(stall = Stall(listOf(listing))) }
        val alone = StallSales.resolve(base).sales.single { it.playerId == "p2" }
        assertTrue(alone.sold > 0)
        val kept = base.withP2 { it.copy(away = AwaySince(1), helpers = Helpers(stallKeeper = true)) }
        val sale = StallSales.resolve(kept).sales.single { it.playerId == "p2" }
        assertEquals(alone.sold * 70 / 100, sale.sold)
        assertEquals(0, sale.haggles) // never haggles
        // The night: the wage and 5% of the gross sales.
        val start = world().withP2 {
            it.copy(
                stall = Stall(),
                lastListed = LastListed(0, mapOf(tomato to Tier.FAIR)),
                inventory = Inventory.of(tomato to 20L),
            )
        }
        val after = start.leaves(stallKeeper).night()
        val night = after.p2Night()
        val gross = night.sales.sumOf { it.income }
        assertTrue(gross > 0)
        val cut = (gross * 5 + 50) / 100
        assertEquals(-(150L + cut), night.flows[MoneyFlow.HELPER_WAGES])
        assertEquals(150L + cut, night.helpers!!.wages)
    }

    @Test
    fun noMoneyLeftStopsTheHelpersWithANote() {
        val start = world().withP2 { it.copy(cash = 100, plots = listOf(growing())) }
        val after = start.leaves(farmhand).night()
        val p2 = after.p2()
        assertNull(p2.helpers)
        assertEquals(0, assertIs<Plot.Growing>(p2.plots[0]).daysGrown) // not watered
        assertNull(after.p2Night().flows[MoneyFlow.HELPER_WAGES]) // nothing paid
        assertEquals(HelpersStopped.NO_MONEY, after.p2Night().helpers!!.stopped)
        val note = p2.inbox.single { it.kind == NoticeKind.HELPERS_STOPPED }
        assertEquals(listOf("1"), note.args)
        assertEquals(NoticeFrom.VILLAGE_HALL, note.from)
    }

    @Test
    fun fromThe8thAwayDayThePlayerIsOnHold() {
        val hens = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 7))
        var state = world().withP2 {
            it.copy(plots = listOf(growing()), animals = hens, feedGrams = 100_000, inventory = Inventory())
        }.leaves(Action.HireHelpers(farmhand = true, animalKeeper = true, stallKeeper = false))
        // A 30-day crop, so it doesn't ripen while we watch.
        state = state.withP2 { it.copy(plots = listOf(growing().copy(daysNeeded = 30))) }
        repeat(7) { state = state.night() }
        val day7 = state.p2()
        assertEquals(7, assertIs<Plot.Growing>(day7.plots[0]).daysGrown)
        assertEquals(14, day7.animals.single().fedDays)
        assertNotNull(day7.helpers)
        // The 8th away night: the helpers stop, nothing grows or eats.
        state = state.night()
        val held = state.p2()
        assertNull(held.helpers)
        assertEquals(7, assertIs<Plot.Growing>(held.plots[0]).daysGrown)
        assertEquals(day7.animals, held.animals)
        assertEquals(day7.feedGrams, held.feedGrams)
        val night = assertNotNull(state.p2Night().helpers)
        assertTrue(night.onHold)
        assertEquals(HelpersStopped.AWAY_TOO_LONG, night.stopped)
        assertEquals(listOf("7 days"), held.inbox.single { it.kind == NoticeKind.HELPERS_STOPPED }.args)
        // The 9th: still frozen, no second note.
        state = state.night()
        assertEquals(7, assertIs<Plot.Growing>(state.p2().plots[0]).daysGrown)
        assertEquals(1, state.p2().inbox.count { it.kind == NoticeKind.HELPERS_STOPPED })
        assertEquals(day7.animals.single().happiness, state.p2().animals.single().happiness) // no hunger
        // At most maxAwayDays + 1 nights kept, oldest dropped; back hands them over and clears them.
        assertEquals(8, state.p2().awayNights.size)
        assertEquals((2..9).toList(), state.p2().awayNights.map { it.helpers!!.awayDay })
        val back = reduce(state, Action.SetAway("b", away = false))
        assertEquals(state.p2().awayNights, back.awayNights)
        assertTrue(back.state.p2().awayNights.isEmpty())
        assertNull(back.state.p2().away)
    }

    @Test
    fun offlineHelpersNeverWork() {
        // One human, never away: hiring changes nothing at night.
        val solo = GameState.newFarmer(seed = 3)
        val planted = solo.copy(players = solo.players.map { it.copy(plots = listOf(growing(), ready)) })
        // Hiring counts as the day's activity (lastActiveDay), as any accepted action does.
        val hired = reduce(planted, Action.HireHelpers(true, true, true)).state
            .updatePlayer(SOLO_PLAYER_ID) { it.copy(lastActiveDay = 0) }
        val plain = reduce(planted, Action.Sleep).state
        val withHelpers = reduce(hired, Action.Sleep).state
        assertEquals(plain.lastNight, withHelpers.lastNight)
        assertEquals(
            plain.player(SOLO_PLAYER_ID).copy(helpers = null),
            withHelpers.player(SOLO_PLAYER_ID).copy(helpers = null),
        )
        assertTrue(withHelpers.player(SOLO_PLAYER_ID).awayNights.isEmpty())
        assertNull(withHelpers.lastNight!!.players.single().helpers)
    }

    @Test
    fun aVersion62SaveLoadsWithNoHelpers() {
        assertEquals(72, SaveCodec.CURRENT_VERSION)
        val state = world()
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":62")
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(62, loaded.fromVersion)
        assertTrue(loaded.state.players.all { it.helpers == null && it.awayNights.isEmpty() && it.lastListed == null })
        assertEquals(HelperTunables(), loaded.state.tunables.helpers)
        assertEquals(state, loaded.state)
    }
}
