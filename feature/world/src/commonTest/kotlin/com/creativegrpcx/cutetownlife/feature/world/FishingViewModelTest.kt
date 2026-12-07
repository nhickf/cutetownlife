package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.CastTiming
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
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

/** Fishing through the world screen on the real engine (CTL-705): spots, the cast, the catch card, the traps. */
@OptIn(ExperimentalCoroutinesApi::class)
class FishingViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun aNewFisher() = runTest { fake.newGame(1, NewGame(role = Role.FISHER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val casts get() = game.sent.filterIsInstance<Action.Cast>()

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun fishingLevel(level: Int) = human {
        val xp = Balance.XP_FOR_LEVEL[level - 1] * 1_000
        it.copy(skillMilliXp = it.skillMilliXp + (Skill.FISHING to xp))
    }

    /** Casts at the pond with [send] until something bites (at most 10 casts); the casts are recorded. */
    private fun WorldViewModel.castUntilABite(send: WorldAction): CatchCard {
        repeat(10) {
            onAction(WorldAction.Use)
            assertNotNull(ui.casting, "a cast starts")
            onAction(send)
            assertNull(ui.casting, "the cast went to the engine")
            ui.catchCard?.let { return it }
            assertEquals("Nothing bit. +1 XP", ui.toast?.message)
            onAction(WorldAction.ToastShown)
        }
        error("nothing bit in 10 casts")
    }

    @Test
    fun thePondOffersFishAndTheCastWaitsForTheBar() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_POND))
        val fish = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Fish, fish.verb)
        assertNull(fish.blocked)
        assertEquals("20 min · 8 stamina", fish.cost)
        assertEquals(Tile(18, 4), world.ui.map?.tileAt(fish.interactable!!.rect.let { r -> pointOf(r.x, r.y) }))
        assertEquals(16, fish.interactable!!.rect.w, "the cursor outlines one water tile, not the pond")

        val clock = player.clock
        world.onAction(WorldAction.Use)
        val casting = assertNotNull(world.ui.casting)
        assertEquals(FishingSpot.POND, casting.spot)
        assertEquals("The pond", casting.place)
        assertEquals(90, casting.perfectScore)
        assertTrue(casts.isEmpty(), "nothing reaches the engine before Reel in or Auto")
        assertEquals(clock, player.clock)

        // Esc calls it off: nothing sent, the clock never moved.
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.casting)
        assertTrue(casts.isEmpty())
    }

    @Test
    fun aPerfectTimingScoreSendsThePerfectCast() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_POND))
        val card = world.castUntilABite(WorldAction.ReelIn(95))

        assertTrue(casts.all { it == Action.Cast(FishingSpot.POND, CastTiming.Score(95)) }, "$casts")
        assertEquals("Perfect catch!", card.title)
        assertEquals(ItemIds.TILAPIA, card.itemId)
        assertTrue(
            card.quality == Quality.SILVER || card.quality == Quality.GOLD,
            "a perfect cast lands silver or gold",
        )
        assertEquals(player.fishing.lastCast?.quality, card.quality)
        assertTrue(XP.matches(card.xp), card.xp)
        assertEquals("Keeps 2 days: sell it by tomorrow.", card.keeps)
        assertTrue(card.bag.startsWith("In your bag: "), card.bag)
        assertEquals(casts.size * 20, player.clock.minutes - Clock.DAY_START.minutes, "each cast is 20 min")

        // Cast again starts the next cast at the same spot; a tap closes the card.
        world.onAction(WorldAction.CastAgain)
        assertNull(world.ui.catchCard)
        assertEquals(FishingSpot.POND, world.ui.casting?.spot)
    }

    @Test
    fun aMissOrAutoLandsNormalQuality() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_POND))
        val auto = world.castUntilABite(WorldAction.AutoCast)
        assertTrue(casts.all { it == Action.Cast(FishingSpot.POND, CastTiming.Auto) }, "Auto sends AUTO: $casts")
        assertEquals(Quality.NORMAL, auto.quality)
        assertEquals("You caught a tilapia!", auto.title)
        assertTrue(XP.matches(auto.xp), auto.xp)
        world.onAction(WorldAction.CloseCatch)
        assertNull(world.ui.catchCard)

        game.sent.clear()
        val miss = world.castUntilABite(WorldAction.ReelIn(40))
        assertTrue(casts.all { it.timing == CastTiming.Score(40) })
        assertEquals(Quality.NORMAL, miss.quality, "below the gold zone the fish still lands, at normal quality")
    }

    @Test
    fun aClosedSpotShowsWhy() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_RIVER))
        val low = assertNotNull(world.ui.inReach?.blocked)
        assertEquals(Verb.Fish, world.ui.inReach?.verb)
        assertEquals(Blocked("Fishing 2", "That needs Fishing 2."), low)

        // A tap on the disabled button toasts the reason; nothing is sent.
        world.onAction(WorldAction.Use)
        assertEquals("That needs Fishing 2.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertNull(world.ui.casting)

        fishingLevel(2)
        assertNull(world.ui.inReach?.blocked, "the river opens at Fishing 2 (the fisher has the bangka)")

        // A cast must end by 19:00.
        game.act(Action.Wait(Clock.at(18, 45).minutes - player.clock.minutes))
        assertEquals(Blocked("Closed", "The river is open 05:00–19:00."), world.ui.inReach?.blocked)

        // Without a rod (a farmer's day): the pond says so.
        human { it.copy(tools = it.tools - Tool.ROD) }
        world.onAction(WorldAction.Moved(BY_THE_POND))
        assertEquals("No rod", world.ui.inReach?.blocked?.label)
        assertTrue(casts.isEmpty())
    }

    @Test
    fun tooTiredToCast() = runTest {
        val world = world()
        human { it.copy(stamina = 5) }
        world.onAction(WorldAction.Moved(BY_THE_POND))
        assertEquals(
            Blocked("Too tired", "Casting needs 8 stamina, you have 5."),
            world.ui.inReach?.blocked,
        )
    }

    @Test
    fun crabTrapsFromFishingFive() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_TRAPS))
        assertEquals(Verb.Traps, world.ui.inReach?.verb)
        assertEquals("Fishing 5", world.ui.inReach?.blocked?.label)

        fishingLevel(5)
        human { it.copy(fishing = it.fishing.copy(traps = 2)) }
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.traps)
        assertEquals("Traps: 2 of 4 · 0 set today", sheet.lines.first())
        assertEquals("Set trap (2 left)", sheet.setLabel)
        assertTrue(sheet.canSet)
        assertFalse(sheet.canCollect)

        world.onAction(WorldAction.SetTrap)
        assertEquals(1, player.fishing.trapsSet)
        assertEquals("Trap set: 1 of 2 in the river. Check them tomorrow morning.", world.ui.toast?.message)
        assertEquals("Set trap (1 left)", world.ui.traps?.setLabel)

        // The night's catch waits in the traps; Collect lands it.
        human { it.copy(fishing = it.fishing.copy(trapGrams = 2_000)) }
        assertTrue(world.ui.traps!!.canCollect)
        world.onAction(WorldAction.CollectTraps)
        assertEquals(2, player.inventory.count(ItemIds.CRAB))
        assertEquals("The traps held 2 kg of crab.", world.ui.toast?.message)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.traps)
    }

    @Test
    fun theFishersRodAndTrapsAtTheHardwareStore() = runTest {
        val world = world()
        assertEquals("Rod", world.ui.hotbar[2].short, "the rod joins the hotbar")
        val engine = fake.game.value!!.state
        val tools = engine.storeSheet(player, StoreTab.Tools).rows
        assertTrue(tools.any { it.name == "Tier 2 rod" && it.price == "₱800" }, tools.map { it.name }.toString())
        assertTrue(tools.any { it.name == "Repair rod" })
        val trap = tools.single { it.item == StoreItem.Trap }
        assertEquals("Fishing 5", trap.action)
        assertFalse(trap.enabled)
    }

    @Test
    fun fishSellLikeProduce() = runTest {
        world()
        human { it.copy(inventory = it.inventory.add(ItemIds.TILAPIA, 3, fake.game.value!!.state.date)) }
        val engine = fake.game.value!!.state
        val wholesale = engine.marketSheet(player, MarketTab.Sell, ItemIds.TILAPIA, null)
        assertEquals(ItemIds.TILAPIA, wholesale.selected)
        assertTrue(wholesale.canTrade)
        val stall = engine.stallSheet(player, null, null, Tier.FAIR)
        assertTrue(stall.goods.any { it.itemId == ItemIds.TILAPIA })
    }

    @Test
    fun theTimingBarsScore() {
        assertEquals(100, timingScore(0.5f))
        assertEquals(90, timingScore(0.45f), "the gold zone's edge")
        assertEquals(90, timingScore(0.55f))
        assertEquals(0, timingScore(0f))
        assertEquals(0, timingScore(1f))
        assertEquals(90, timingScore(0.4f, relaxed = true), "Relaxed doubles the zones")
    }

    private fun pointOf(x: Int, y: Int) = PixelPoint(x, y)

    private companion object {
        val BY_THE_POND = Tile(17, 4)
        val BY_THE_RIVER = Tile(0, 4)
        val BY_THE_TRAPS = Tile(1, 4)

        /** The card's XP line: the engine's catch XP (with a new player's bonus), and the perfect bonus. */
        val XP = Regex("""\+\d+ Fishing XP""")
    }
}
