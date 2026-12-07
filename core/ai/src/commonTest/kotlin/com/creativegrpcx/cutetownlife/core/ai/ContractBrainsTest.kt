package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.growDays
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-511 (Design Review E4, choice a): vendors offer supply contracts, farmers sign, grow for them and deliver.
 * CTL-513: farmers sign parts, lease plots for contract demand and decline what the next season can't grow.
 */
class ContractBrainsTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    private fun farmer(inventory: Inventory = Inventory()): Player =
        GameState.newFarmer(seed = 1, t).players.single().copy(inventory = inventory)

    private fun vendor(): Player = GameState.newVendor(seed = 1, t).players.single().copy(id = "p2")

    private fun world(vararg players: Player, tunables: Tunables = t, contracts: List<Contract> = emptyList()) =
        GameState(players = players.toList(), rngState = 1, tunables = tunables, contracts = contracts)

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id $action")
        return outcome.state
    }

    /** Tomato's grow days for a farmer in the dry season (day 1), what a vendor's offer gives it to plant. */
    private val tomatoGrow = t.growDays(Catalog.item(ItemIds.TOMATO), GameState.newFarmer(1).date.season, Role.FARMER)

    @Test
    fun aFarmerSignsAnOfferItCanGrowInTimeAndPlantsForItFirst() {
        val start = world(farmer(), vendor()).let {
            val price = it.wholesaleMidPrice("p2", ItemIds.TOMATO)
            it.act("p2", Action.OfferContract(ItemIds.TOMATO, 10, price, 14, startsIn = tomatoGrow + 2))
        }
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        val contract = brain.state.contracts.single()
        assertEquals("p1", contract.signedBy)
        val accept = brain.log.indexOfFirst { it.action is Action.AcceptContract }
        val planted = brain.log.filter { (it.action as? Action.Plant)?.cropId == ItemIds.TOMATO }
        assertTrue(accept >= 0 && planted.isNotEmpty(), "${brain.log.map { it.action }}")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aFarmerTurnsDownAnOfferThatStartsBeforeItsCropCouldBeReady() {
        val start = world(farmer(), vendor()).let {
            val price = it.wholesaleMidPrice("p2", ItemIds.TOMATO)
            it.act("p2", Action.OfferContract(ItemIds.TOMATO, 10, price, 14, startsIn = tomatoGrow - 1))
        }
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        assertNull(brain.state.contracts.single().signedBy)
    }

    @Test
    fun aFarmerKeepsTheContractsKgBackFromTheMarketForTheNightsUntilItsNextHarvest() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // Signed, delivering 5 kg a night from tonight for 14 nights; the farmer holds 40 kg.
        val contract =
            Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 14, 1, 1, signedBy = "p1", firstDay = 1)
        val start = world(farmer(Inventory.of(ItemIds.TOMATO to 40L)), vendor(), contracts = listOf(contract))
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        val kept = 5L * minOf(tomatoGrow, Catalog.item(ItemIds.TOMATO).shelfDays!!)
        assertEquals(kept, brain.state.players.first { it.id == "p1" }.inventory.count(ItemIds.TOMATO))
    }

    /** Pesos the farmer's contract deliveries earned over the last [play]. */
    private var contractSales = 0L

    /** Plays [days] days of a farmer and a vendor brain at one table; returns the vendor's brain. */
    private fun play(days: Int, tunables: Tunables = t): VendorBrain {
        val table = Table(world(farmer(), vendor(), tunables = tunables))
        val farmer = FarmerBrain(table, "p1")
        val vendor = VendorBrain(table, "p2")
        contractSales = 0
        repeat(days) {
            farmer.playDay()
            vendor.playDay()
            farmer.wake()
            vendor.wake()
            contractSales += table.state.lastNight!!.players.first { it.playerId == "p1" }.contractSales
        }
        return vendor
    }

    @Test
    fun aVendorOffersForTheCropsItSoldMostOnceItRemembersAWeekAndTheFarmerDelivers() {
        val vendor = play(days = 8)
        val offers = vendor.log.mapNotNull { it.action as? Action.OfferContract }
        assertTrue(offers.isNotEmpty(), "no offer after a week")
        offers.forEach { offer ->
            assertEquals(t.brainContractDays, offer.days)
            assertEquals(OrderSide.BUY, offer.side)
            assertEquals(null, offer.to)
            val grow = t.growDays(Catalog.item(offer.itemId), vendor.state.date.season, Role.FARMER)
            assertEquals(grow + t.brainContractSlackDays, offer.startsIn)
        }
        assertTrue(vendor.log.none { it.action is Action.OfferContract && it.date.day < 8 }, "a week first")

        val later = play(days = 40)
        assertTrue(contractSales > 0, "the farmer grew for it and delivered: ${later.state.contracts}")
        assertTrue(later.rejections.isEmpty(), "${later.rejections}")
    }

    @Test
    fun theSameSeedGivesTheSameContracts() {
        assertEquals(play(days = 40).state, play(days = 40).state)
    }

    @Test
    fun withBrainContractDaysZeroNoBrainOffersOne() {
        val vendor = play(days = 10, tunables = t.copy(brainContractDays = 0))
        assertEquals(emptyList(), vendor.state.contracts)
    }

    /** The vendor's offer of [kgPerDay] tomato a night for 14 nights, made on the world's day, that a farmer can plant for. */
    private fun tomatoOffer(kgPerDay: Long, world: GameState = world(farmer(), vendor())): GameState {
        val price = world.wholesaleMidPrice("p2", ItemIds.TOMATO)
        return world.act("p2", Action.OfferContract(ItemIds.TOMATO, kgPerDay, price, 14, startsIn = tomatoGrow + 2))
    }

    @Test
    fun aFarmerSignsPartOfAnOfferTooBigForItsPlots() {
        // 40 kg a night needs more than the 4 starting plots; no plot leased for it (the purchase rule is off).
        val start = tomatoOffer(40, world(farmer(), vendor(), tunables = t.copy(brainPurchaseRule = false)))
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        val accept = brain.log.map { it.action }.filterIsInstance<Action.AcceptContract>().single()
        val part = checkNotNull(accept.kgPerDay) { "signed all of it" }
        assertTrue(part in t.contractMinPartKg until 40, "part $part")
        val (open, signed) = brain.state.contracts.partition { !it.signed }
        assertEquals(40 - part, open.single().kgPerDay, "the rest stays open")
        assertEquals("p1" to part, signed.single().let { it.signedBy to it.kgPerDay })
        // What it signed fits its 4 plots: a harvest covers the nights until the next one.
        val tomato = Catalog.item(ItemIds.TOMATO)
        val fourPlots = 4 * t.yieldUnits(tomato, brain.state.date.season)
        assertTrue(part * minOf(tomatoGrow, tomato.shelfDays!!) <= fourPlots, "part $part fits 4 plots")
        assertTrue(brain.rejections.isEmpty(), "${brain.rejections}")
    }

    @Test
    fun aFarmerLeasesAPlotForContractDemand() {
        val rich = farmer().copy(cash = 20_000)
        val price = world(rich, vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // Signed for 40 kg a night: more plots than the 4 it leases.
        val contract = Contract(
            1, "p2", OrderSide.BUY, ItemIds.TOMATO, 40, price, 14, tomatoGrow + 2, 1,
            signedBy = "p1", firstDay = 1 + tomatoGrow + 2,
        )
        fun leases(contracts: List<Contract>): Int {
            val start = world(rich, vendor(), contracts = contracts).copy(nextContractId = 2)
            val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
            return brain.log.count { it.action == Action.LeasePlot }
        }
        assertEquals(1, leases(listOf(contract)), "one plot a day for the contract's demand")
        assertEquals(0, leases(emptyList()), "no history yet, no contract: nothing to lease for")
    }

    @Test
    fun aFarmerDeclinesAContractItCantGrowForInTheNextSeason() {
        // Offered on day 20 of the dry season, it runs into the rainy one, where tomato is off-season and pays less a
        // plot-day than eggplant, the rainy season's best crop. The same offer on day 1 is signed (above).
        val late = world(farmer(), vendor()).copy(date = GameDate(20))
        val start = tomatoOffer(10, late)
        val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
        assertNull(brain.state.contracts.single().signedBy)
        assertTrue(brain.log.none { it.action is Action.AcceptContract })
    }

    @Test
    fun aFarmerSaysWhyItLeftEachOfferUnsigned() {
        // CTL-861: the findings read the reason; signing is unchanged (the tests above).
        fun declined(start: GameState): ContractDecline? {
            val brain = FarmerBrain(Table(start), "p1").apply { playDay() }
            return brain.declines[start.contracts.single().id]
        }
        assertNull(declined(tomatoOffer(10)), "signed: no reason")
        val soon = world(farmer(), vendor()).let {
            val price = it.wholesaleMidPrice("p2", ItemIds.TOMATO)
            it.act("p2", Action.OfferContract(ItemIds.TOMATO, 10, price, 14, startsIn = tomatoGrow - 1))
        }
        assertEquals(ContractDecline.TOO_SOON, declined(soon))
        assertEquals(
            ContractDecline.PAYS_LESS_NEXT_SEASON,
            declined(tomatoOffer(10, world(farmer(), vendor()).copy(date = GameDate(20)))),
        )
        // Corn at the board's middle price pays a farmer less a plot-day than the dry season's best crop.
        val corn = world(farmer(), vendor()).let {
            val grow = t.growDays(Catalog.item(ItemIds.CORN), it.date.season, Role.FARMER)
            val price = it.wholesaleMidPrice("p2", ItemIds.CORN)
            it.act("p2", Action.OfferContract(ItemIds.CORN, 5, price, 14, startsIn = grow + 2))
        }
        assertEquals(ContractDecline.PAYS_LESS, declined(corn))
    }

    /** The vendor listed tomato at its stall yesterday: what a renewal needs (CTL-848). */
    private fun VendorBrain.listedTomato(start: GameState) = noteListed(start.date.day - 1, setOf(ItemIds.TOMATO))

    @Test
    fun aVendorRenewsAContractThatDeliveredWellToTheSameFarmerFromTheNightAfterItEnds() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // Its last night is tonight + 2, every delivery so far made.
        val ending = Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 7, 1, 1, signedBy = "p1", firstDay = -3)
            .copy(delivered = 20)
        val start = world(farmer(), vendor(), contracts = listOf(ending)).copy(nextContractId = 2)
        val brain = VendorBrain(Table(start), "p2").apply {
            listedTomato(start)
            playDay()
        }
        val renewal = brain.state.contracts.single { it.id == 2 }
        assertEquals("p1", renewal.to)
        assertEquals(ending.lastDay + 1 - start.date.day, renewal.startsIn)
        assertEquals(5, renewal.kgPerDay)
    }

    @Test
    fun aVendorDoesntRenewForAGoodItHasntListedInTheLastWeek() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        val ending = Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 7, 1, 1, signedBy = "p1", firstDay = 6)
            .copy(delivered = 20) // its last night is day 12
        val start = world(farmer(), vendor(), contracts = listOf(ending)).copy(date = GameDate(10), nextContractId = 2)
        fun renewed(listedOn: Int?): Boolean {
            val brain = VendorBrain(Table(start), "p2").apply {
                if (listedOn != null) noteListed(listedOn, setOf(ItemIds.TOMATO))
                playDay()
            }
            return brain.state.contracts.any { it.id == 2 }
        }
        // CTL-848: listed 7 days ago it renews; 8 days ago, or never (its eggs or tomatoes would spoil at home), no.
        assertTrue(renewed(listedOn = 3))
        assertTrue(!renewed(listedOn = 2))
        assertTrue(!renewed(listedOn = null))
    }

    @Test
    fun aVendorOffersOnlyForGoodsItListedInTheWeekBefore() {
        val vendor = play(days = 40)
        val stocked = vendor.log.filter { it.action is Action.StockStall }
            .map { it.date.day to (it.action as Action.StockStall).itemId }
        val offers = vendor.log.filter { it.action is Action.OfferContract }
        assertTrue(offers.isNotEmpty())
        offers.forEach { offer ->
            val itemId = (offer.action as Action.OfferContract).itemId
            val day = offer.date.day
            assertTrue(stocked.any { (on, id) -> id == itemId && on in day - 7 until day }, "$itemId on day $day")
        }
    }

    /** What the vendor would offer 10 kg of tomato a night for on [day], starting when a farmer can deliver. */
    private fun tomatoNights(day: Int): Int? {
        val start = world(farmer(), vendor()).copy(date = GameDate(day))
        val grow = t.growDays(Catalog.item(ItemIds.TOMATO), start.date.season, Role.FARMER)
        val price = start.wholesaleMidPrice("p2", ItemIds.TOMATO)
        return VendorBrain(Table(start), "p2").offerNights(ItemIds.TOMATO, 10, price, grow + t.brainContractSlackDays)
    }

    @Test
    fun aVendorDoesntOfferACropThatPaysAFarmerLessThanTheSeasonsBestCrop() {
        // Day 1 (dry): tomato is in season, the whole 14 nights. Day 29 (rainy): off-season, less a plot-day than
        // eggplant, so not offered at all.
        assertEquals(t.brainContractDays, tomatoNights(day = 1))
        assertNull(tomatoNights(day = GameDate.DAYS_PER_SEASON + 1))
        // Without a farmer in the world no one would grow it.
        val alone = world(vendor())
        val price = alone.wholesaleMidPrice("p2", ItemIds.TOMATO)
        assertNull(VendorBrain(Table(alone), "p2").offerNights(ItemIds.TOMATO, 10, price, tomatoGrow + 2))
    }

    @Test
    fun aVendorShortensAnOfferThatWouldCrossIntoTheNextSeasonAndSkipsItUnderSevenNights() {
        val lead = tomatoGrow + t.brainContractSlackDays
        // CTL-882: counted from the farmer's signing, tomorrow. Signed the day after, the first night is dry 20:
        // nights 20..28 are dry, the rest would be rainy, where tomato doesn't pay.
        assertEquals(9, tomatoNights(day = 19 - lead))
        // First night on dry 23: 6 nights left, under the 7 a contract needs.
        assertNull(tomatoNights(day = 22 - lead))
        // First night on dry 22: exactly 7.
        assertEquals(t.contractMinDays, tomatoNights(day = 21 - lead))
    }

    @Test
    fun aShortenedOfferEndsOnTheSeasonsLastNightWhenTheFarmerSignsItTheNextDay() {
        // CTL-882: posted on the day whose signing day (tomorrow) puts the first night on dry 22, it runs 7 nights and
        // ends on dry 28; the farmer signs it, no PAYS_LESS_NEXT_SEASON.
        val lead = tomatoGrow + t.brainContractSlackDays
        val posted = 21 - lead
        val start = world(farmer(), vendor()).copy(date = GameDate(posted))
        val price = start.wholesaleMidPrice("p2", ItemIds.TOMATO)
        val nights = checkNotNull(VendorBrain(Table(start), "p2").offerNights(ItemIds.TOMATO, 10, price, lead))
        assertEquals(t.contractMinDays, nights)
        val offered = start.act("p2", Action.OfferContract(ItemIds.TOMATO, 10, price, nights, startsIn = lead))
        val next = offered.copy(date = GameDate(posted + 1))
        val farmer = FarmerBrain(Table(next), "p1").apply { playDay() }
        val signed = farmer.state.contracts.single()
        assertEquals("p1", signed.signedBy, "declined: ${farmer.declines}")
        assertEquals(GameDate.DAYS_PER_SEASON, GameDate(signed.lastDay).dayOfSeason)
        assertEquals(start.date.season, GameDate(signed.lastDay).season)
        assertTrue(ContractDecline.PAYS_LESS_NEXT_SEASON !in farmer.declines.values)
    }

    @Test
    fun anOfferPostedOnDay25EndsOnDay28WhenSignedOnDay26OrIsntOfferedUnderTheMinimum() {
        // The ticket's case (CTL-882): posted on dry 25, signed on dry 26, starting the night after: 2 nights, dry 27
        // and 28. With contractMinDays 7 that is too few, so no offer; with a minimum of 2 it ends on dry 28.
        fun nights(minDays: Int): Int? {
            val tunables = t.copy(contractMinDays = minDays)
            val start = world(farmer(), vendor(), tunables = tunables).copy(date = GameDate(25))
            val price = start.wholesaleMidPrice("p2", ItemIds.TOMATO)
            return VendorBrain(Table(start), "p2").offerNights(ItemIds.TOMATO, 10, price, startsIn = 1)
        }
        assertNull(nights(minDays = 7))
        val two = checkNotNull(nights(minDays = 2))
        val signedOn = 26
        assertEquals(GameDate.DAYS_PER_SEASON, signedOn + 1 + two - 1)
    }

    @Test
    fun aVendorShortensARenewalThatWouldCrossIntoTheNextSeason() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // On dry 15, a contract delivering well ends on dry 17: its renewal starts 3 nights on; signed on dry 16
        // (CTL-882: a farmer signs tomorrow), its first night is dry 19 and it stops on dry 28, 10 nights.
        val ending = Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 7, 1, 1, signedBy = "p1", firstDay = 11)
            .copy(delivered = 20)
        val start = world(farmer(), vendor(), contracts = listOf(ending)).copy(date = GameDate(15), nextContractId = 2)
        val brain = VendorBrain(Table(start), "p2").apply {
            listedTomato(start)
            playDay()
        }
        val renewal = brain.state.contracts.single { it.id == 2 }
        assertEquals(3, renewal.startsIn)
        assertEquals(10, renewal.days)
    }

    @Test
    fun aVendorWithAnOpenSplittableOfferKeepsAContractSlotFree() {
        val price = world(farmer(), vendor()).wholesaleMidPrice("p2", ItemIds.TOMATO)
        // A contract ending in 2 nights that delivered well (a renewal is due) and an open offer for cabbage.
        val ending = Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 5, price, 7, 1, 1, signedBy = "p1", firstDay = -3)
            .copy(delivered = 20)
        fun open(kgPerDay: Long) = Contract(2, "p2", OrderSide.BUY, ItemIds.CABBAGE, kgPerDay, 30, 14, 9, 1)
        fun play(open: Contract): VendorBrain {
            val start = world(farmer(), vendor(), contracts = listOf(ending, open)).copy(nextContractId = 3)
            return VendorBrain(Table(start), "p2").apply {
                listedTomato(start)
                playDay()
            }
        }
        val split = 2 * t.contractMinPartKg
        // 4 kg a night can be split into two parts of 2: the third slot stays free for a part, so no renewal.
        val keeping = play(open(split))
        assertEquals(t.maxContractsPerPlayer - 1, keeping.offerSlots())
        assertEquals(2, keeping.state.contracts.size, "${keeping.state.contracts}")
        // 3 kg can't be split: the renewal takes the third slot.
        val renewing = play(open(split - 1))
        assertEquals(3, renewing.state.contracts.size, "${renewing.state.contracts}")
        assertEquals(t.maxContractsPerPlayer, VendorBrain(Table(world(vendor())), "p2").offerSlots())
    }

    /** The first day of the cool season: tomato and cabbage pay a farmer as well as the season's best crop, eggplant doesn't. */
    private val cool = GameDate(2 * GameDate.DAYS_PER_SEASON + 1)

    /** A vendor on the cool season's first day that sold [weekSold] last week, offering for it. */
    private fun offering(weekSold: Map<String, Long>, vararg contracts: Contract, tunables: Tunables = t): VendorBrain {
        val start = world(farmer(), vendor(), tunables = tunables, contracts = contracts.toList())
            .copy(date = cool, nextContractId = 10)
        return VendorBrain(Table(start), "p2").apply { offerCrops(weekSold) }
    }

    private fun VendorBrain.offers(): List<Pair<String, Long>> =
        log.mapNotNull { it.action as? Action.OfferContract }.map { it.itemId to it.kgPerDay }

    /** Kg a night the vendor offers for [sold] units over a week: [Tunables.vendorContractSharePercent] of a day. */
    private fun kg(sold: Long) = sold * t.vendorContractSharePercent / 100 / 7

    private fun signed(id: Int, itemId: String, kgPerDay: Long) = Contract(
        id, "p2", OrderSide.BUY, itemId, kgPerDay, 30, 14, 1, cool.day - 1, signedBy = "p1", firstDay = cool.day,
    )

    @Test
    fun aVendorOffersForEachInSeasonCropItSoldLastWeekMostSoldFirst() {
        // Eggplant sold most, but a farmer wouldn't grow it in the cool season: skipped, the other two offered.
        val vendor = offering(mapOf(ItemIds.CABBAGE to 70L, ItemIds.TOMATO to 140L, ItemIds.EGGPLANT to 210L))
        assertEquals(listOf(ItemIds.TOMATO to kg(140), ItemIds.CABBAGE to kg(70)), vendor.offers())
        assertTrue(vendor.rejections.isEmpty(), "${vendor.rejections}")
    }

    @Test
    fun aVendorStillKeepsASlotFreeForASplittableOpenOfferWhenItOffersForSeveralCrops() {
        val rice = signed(1, ItemIds.RICE, 5)
        // Tomato's open offer can be split (≥ 4 kg): with rice signed, cabbage would take the last slot, so it waits.
        assertEquals(
            listOf(ItemIds.TOMATO to kg(140)),
            offering(mapOf(ItemIds.TOMATO to 140L, ItemIds.CABBAGE to 70L), rice).offers(),
        )
        // An open 3 kg tomato offer can't be split: cabbage gets the third slot (tomato waits for its offer).
        val tomato = Contract(2, "p2", OrderSide.BUY, ItemIds.TOMATO, 3, 30, 14, 9, cool.day - 1)
        assertEquals(
            listOf(ItemIds.CABBAGE to kg(70)),
            offering(mapOf(ItemIds.TOMATO to 140L, ItemIds.CABBAGE to 70L), rice, tomato).offers(),
        )
    }

    @Test
    fun aVendorTopsUpACropWhoseSignedContractsCoverTooLittle() {
        val sold = mapOf(ItemIds.TOMATO to 140L)
        // A 4 kg contract signed while tomato sales were rising: the rest of today's 20 kg is offered.
        assertEquals(listOf(ItemIds.TOMATO to kg(140) - 4), offering(sold, signed(1, ItemIds.TOMATO, 4)).offers())
        // Covered already, or an offer for it still open: nothing more.
        assertEquals(emptyList(), offering(sold, signed(1, ItemIds.TOMATO, kg(140))).offers())
        val open = Contract(1, "p2", OrderSide.BUY, ItemIds.TOMATO, 4, 30, 14, 9, cool.day - 1)
        assertEquals(emptyList(), offering(sold, open).offers())
        // A contract that ends before a new one would start covers nothing of it.
        val ending = signed(1, ItemIds.TOMATO, kg(140)).copy(firstDay = cool.day - 10)
        assertEquals(listOf(ItemIds.TOMATO to kg(140)), offering(sold, ending).offers())
        // brainContractTopUpPercent 0: one contract a crop at a time, as before CTL-518.
        val once = t.copy(brainContractTopUpPercent = 0)
        assertEquals(emptyList(), offering(sold, signed(1, ItemIds.TOMATO, 4), tunables = once).offers())
    }
}
