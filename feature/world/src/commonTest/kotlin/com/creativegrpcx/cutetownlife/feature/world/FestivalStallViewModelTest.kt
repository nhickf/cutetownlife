package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.FestivalStall
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.StallSale
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.festivalStallOf
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The festival stalls on screen (CTL-927, D-904): the slots, Rent and its refusals, the sheet, the night's lines. */
@OptIn(ExperimentalCoroutinesApi::class)
class FestivalStallViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        // No stray at the door (CTL-908): its card would wait over the night summary.
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(strayAnswered = true) else it }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = fake, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun dayOf(festival: String): GameDate = Calendar.festivals.first { it.name == festival }.let { f ->
        (0 until 4 * GameDate.DAYS_PER_SEASON).map { GameDate(it + 1) }.first { Calendar.festivalOn(it) == f }
    }

    /** Today is [festival]'s day, [at] on the clock, with pork and tomatoes in the bag. */
    private suspend fun festivalDay(festival: String = FIESTA, at: Clock = Clock.at(13, 0)) {
        fake.update { it.copy(date = dayOf(festival)) }
        fake.act(Action.Wait(at.minutes - player.clock.minutes))
        human {
            it.copy(
                inventory = it.inventory.add(ItemIds.PORK, 6, engine.date).add(ItemIds.TOMATO, 10, engine.date),
            )
        }
    }

    private fun WorldViewModel.bySlot0(): WorldViewModel {
        onAction(WorldAction.Moved(BY_SLOT_0))
        return this
    }

    private fun WorldViewModel.slots() = ui.map!!.interactables.filter { it.kind == FESTIVAL_STALL }

    private fun WorldViewModel.rentSlot0() {
        bySlot0().onAction(WorldAction.Use)
        onAction(WorldAction.ConfirmRentStall(rent = true))
    }

    // ---- The slots on the plaza ---------------------------------------------------------------------------------

    @Test
    fun theSlotsStandWhileTheFoodCartsDoDrawnAsTheStall() = runTest {
        val world = world()
        assertTrue(world.slots().isEmpty(), "an ordinary day")
        festivalDay(at = Clock.at(11, 0))
        assertTrue(world.slots().isEmpty(), "the morning")
        fake.act(Action.Wait(60))
        assertEquals(listOf(0, 1), world.slots().map { it.festivalSlot })
        val drawn = world.ui.map!!.sprites.filter { it.properties["festival"] == "stall" }
        assertEquals(listOf(FESTIVAL_STALL_SPRITE, FESTIVAL_STALL_SPRITE), drawn.map { it.sprite })
        assertEquals(world.slots().map { it.rect }, drawn.map { it.rect }, "on the slot's rectangle")
        fake.act(Action.Wait(9 * 60))
        assertEquals(Clock.at(21, 0), player.clock)
        assertTrue(world.slots().isEmpty(), "gone at 21:00")
    }

    @Test
    fun nobodysSlotsHaveAnNpcVendorAndARentedOneNone() = runTest {
        val world = world()
        festivalDay()
        assertEquals(listOf(0, 1), world.ui.festivalVendors.map { it.slot })
        val slot0 = world.slots().first { it.festivalSlot == 0 }
        assertEquals(slot0.rect.x + slot0.rect.w / 2, world.ui.festivalVendors.first().at.x)
        assertEquals(slot0.rect.y, world.ui.festivalVendors.first().at.y, "behind the stall")
        world.rentSlot0()
        assertEquals(listOf(1), world.ui.festivalVendors.map { it.slot })
    }

    // ---- Rent ---------------------------------------------------------------------------------------------------

    @Test
    fun aFreeSlotReadsRentAndAsksFirst() = runTest {
        val world = world()
        festivalDay()
        world.bySlot0()
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Rent, reach.verb)
        assertNull(reach.blocked)
        world.onAction(WorldAction.Use)
        val ask = assertNotNull(world.ui.rentStall)
        assertEquals("Rent this stall for ₱150? Unsold goods come home tonight.", ask.message)
        assertEquals("Rent · ₱150", ask.confirm)
        assertNull(engine.festivalStallOf(player.id), "nothing sent yet")

        world.onAction(WorldAction.Back)
        assertNull(world.ui.rentStall, "Back says not now")
        assertNull(engine.festivalStallOf(player.id))

        val cash = player.cash
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmRentStall(rent = true))
        assertEquals(0, engine.festivalStallOf(player.id)?.slot)
        assertEquals(cash - 150, player.cash)
        assertEquals("Festival stall 1 is yours today for ₱150.", world.ui.toast?.message)
        assertNotNull(world.ui.festivalStall, "the sheet opens")
        world.onAction(WorldAction.CloseSheet)
        assertEquals(Verb.Stall, world.ui.inReach?.verb, "your slot")
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.festivalStall)
        assertNull(world.ui.stall, "not the morning stall's sheet")
    }

    @Test
    fun aTapBesideAFreeSlotAsksToo() = runTest {
        val world = world()
        festivalDay()
        world.onAction(WorldAction.Moved(BY_SLOT_0))
        world.onAction(WorldAction.UseAt(Tile(11, 5)))
        assertEquals(0, world.ui.rentStall?.slot)
    }

    @Test
    fun rentRefusalsDisableTheButtonWithTheEnginesWords() = runTest {
        val world = world()
        festivalDay()
        val neighbour = engine.players.first { it.isNeighbor }

        // Another player's slot: an AI neighbour's reads its name.
        fake.update { it.copy(festivalStalls = listOf(FestivalStall(0, neighbour.id))) }
        world.bySlot0()
        var blocked = assertNotNull(world.ui.inReach?.blocked)
        assertEquals(neighbour.name, blocked.label)
        assertEquals("${neighbour.name} rented this stall today.", blocked.detail)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.rentStall)
        assertEquals(blocked.detail, world.ui.toast?.message)

        // A human's slot reads Taken.
        val other = engine.copy(festivalStalls = listOf(FestivalStall(0, "someone-else"))).festivalStallVerb(player, 0)
        assertEquals("Taken", other.blocked?.label)

        // One a player a day: your stall is slot 1, slot 0 reads Rented one.
        fake.update { it.copy(festivalStalls = listOf(FestivalStall(1, player.id))) }
        world.onAction(WorldAction.Moved(Tile(11, 3)))
        world.bySlot0()
        blocked = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Rented one", blocked.label)
        assertEquals("You rented a festival stall today already.", blocked.detail)

        // Short of cash: the rent.
        fake.update { it.copy(festivalStalls = emptyList()) }
        human { it.copy(cash = 100) }
        world.onAction(WorldAction.Moved(Tile(11, 3)))
        world.bySlot0()
        blocked = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("₱150", blocked.label)
        assertEquals("That costs ₱150; you have ₱100.", blocked.detail)
    }

    @Test
    fun aRefusalAtConfirmToasts() = runTest {
        val world = world()
        festivalDay()
        world.bySlot0().onAction(WorldAction.Use)
        assertNotNull(world.ui.rentStall)
        // Someone takes it while the confirm is open.
        val neighbour = engine.players.first { it.isNeighbor }
        fake.update { it.copy(festivalStalls = listOf(FestivalStall(0, neighbour.id))) }
        world.onAction(WorldAction.ConfirmRentStall(rent = true))
        assertEquals("Someone rented this stall today.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertNull(engine.festivalStallOf(player.id))
    }

    // ---- The festival stall sheet -------------------------------------------------------------------------------

    @Test
    fun theSheetListsTheBagsSellableGoodsWithTheOwnGoodsTag() = runTest {
        val world = world()
        festivalDay()
        world.rentSlot0()
        val sheet = assertNotNull(world.ui.festivalStall)
        assertEquals("Festival stall 1", sheet.title)
        assertEquals("Open 12:00 to 21:00 · unsold goods come home tonight.", sheet.hours)
        assertTrue(sheet.onDisplay.isEmpty())
        val ids = sheet.goods.map { it.itemId }
        assertTrue(ItemIds.PORK in ids && ItemIds.TOMATO in ids)
        assertTrue(sheet.goods.none { it.itemId == ItemIds.HALO_HALO }, "snacks never")
        val pork = sheet.goods.first { it.itemId == ItemIds.PORK }
        assertTrue(pork.own, "the Fiesta's meat")
        assertTrue(pork.have.startsWith("Have 6 · ≈ "))
        assertFalse(sheet.goods.first { it.itemId == ItemIds.TOMATO }.own)
        assertEquals(sheet.goods.first().itemId, sheet.selected)
        assertEquals(Tier.FAIR, sheet.tier)
        assertEquals(Tier.entries.toSet(), sheet.prices.keys)
        assertTrue(sheet.canStock)
        assertNull(sheet.blocked)
    }

    @Test
    fun stockThenTakeBack() = runTest {
        val world = world()
        festivalDay()
        world.rentSlot0()
        world.onAction(WorldAction.SelectFestivalGood(ItemIds.PORK))
        world.onAction(WorldAction.SetFestivalQuantity(4))
        world.onAction(WorldAction.ChooseFestivalTier(Tier.PREMIUM))
        val sheet = assertNotNull(world.ui.festivalStall)
        assertEquals(ItemIds.PORK, sheet.selected)
        assertEquals(4, sheet.quantity)
        assertEquals(Tier.PREMIUM, sheet.tier)
        world.onAction(WorldAction.StockFestivalStall)
        assertEquals("4 pork on the festival stall at Premium.", world.ui.toast?.message)
        assertEquals(2, player.inventory.count(ItemIds.PORK))
        val shown = assertNotNull(world.ui.festivalStall).onDisplay.single()
        assertEquals(ItemIds.PORK, shown.itemId)
        assertEquals(Tier.PREMIUM, shown.tier)
        assertEquals("4 kg on display", shown.line)
        assertTrue(shown.own)

        world.onAction(WorldAction.TakeBackFestivalGood(ItemIds.PORK))
        assertEquals(6, player.inventory.count(ItemIds.PORK))
        assertTrue(assertNotNull(world.ui.festivalStall).onDisplay.isEmpty())
        assertEquals("4 pork back in the bag.", world.ui.toast?.message)
    }

    @Test
    fun theSheetSaysWhyNothingGoesOnOutOfHours() = runTest {
        festivalDay()
        fake.update { it.copy(festivalStalls = listOf(FestivalStall(0, player.id))) }
        fake.act(Action.Wait(Clock.at(20, 58).minutes - player.clock.minutes))
        val sheet = engine.festivalStallSheet(player, FestivalStallView())
        assertEquals("The festival stalls open from 12:00 to 21:00.", sheet.blocked)
        assertFalse(sheet.canStock)
    }

    // ---- The night ----------------------------------------------------------------------------------------------

    @Test
    fun theNightSummaryHasFestivalStallLinesAndTheRent() = runTest {
        val world = world()
        festivalDay()
        world.rentSlot0()
        world.onAction(WorldAction.SelectFestivalGood(ItemIds.TOMATO))
        world.onAction(WorldAction.StockFestivalStall)
        fake.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        val line = night.stall.single { it.label.startsWith("Festival stall · Tomato · ") }
        assertTrue(line.label.endsWith(" of 10"))
        assertEquals(LineKind.Income, line.kind)
        assertTrue((line.amount ?: 0) > 0)
        assertTrue(night.stall.none { it.label == "Other stall sales" }, "the sale lines carry the income")
        assertEquals(-150L, night.today.single { it.label == "Festival stall rent" }.amount)
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0 })
    }

    @Test
    fun festivalSaleLinesGroupAGoodsTiers() {
        val lines = festivalSaleLines(
            listOf(
                StallSale(
                    "me",
                    ItemIds.PORK,
                    Tier.FAIR,
                    4,
                    3,
                    900,
                    45,
                    festival = true,
                ),
                StallSale(
                    "me",
                    ItemIds.PORK,
                    Tier.PREMIUM,
                    2,
                    2,
                    800,
                    40,
                    festival = true,
                ),
            ),
        )
        assertEquals(listOf(SummaryLine("Festival stall · Pork · 5 of 6", 1700, LineKind.Income)), lines)
    }

    // ---- Calendar and Today -------------------------------------------------------------------------------------

    @Test
    fun todayAndTheCalendarSayRentAStall() = runTest {
        festivalDay()
        assertTrue("Village Fiesta today · rent a festival stall from 12:00" in engine.villageToday(player))
        val entry = engine.calendarEntries(player, engine.date).first { it.kind == CalendarEntryKind.Festival }
        assertTrue(assertNotNull(entry.detail).endsWith("\nRent a festival stall from 12:00"))
    }

    private companion object {
        const val FIESTA = "Village Fiesta"

        /** Above festival stall slot 0 (tiles (11..12, 5)). */
        val BY_SLOT_0 = Tile(11, 4)
    }
}
