package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.DramaTunables
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Scorch
import com.creativegrpcx.cutetownlife.core.sim.Sickness
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Theft
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.kitchenRepairPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.FIRE_PREVENTION
import com.creativegrpcx.cutetownlife.core.ui.REPAIRED_TOAST
import com.creativegrpcx.cutetownlife.core.ui.SCORCHED_LINE
import com.creativegrpcx.cutetownlife.core.ui.THEFT_PREVENTION
import com.creativegrpcx.cutetownlife.core.ui.fireMorningLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.scorchedStaminaLine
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

/**
 * Fire on screen (CTL-966): the morning card's fire lines, the Scorched chip and its card, the Kitchen sheet while
 * scorched, the extinguisher and the kitchen repair at the Hardware Store, and the scorched counter's tint, on the
 * real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FireViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun drama(change: (DramaTunables) -> DramaTunables) = fake.update {
        it.copy(tunables = it.tunables.copy(drama = change(it.tunables.drama)))
    }

    /** A kitchen counter placed in the house, Cooking 4 and a bag with a fried egg rice's eggs and rice. */
    private fun kitchen() = human {
        it.copy(
            furniture = it.furniture.copy(
                placed = it.furniture.placed + Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4),
            ),
            skillMilliXp = mapOf(Skill.COOKING to 1_000_000L),
            inventory = it.inventory.add(ItemIds.EGG, 4, engine.date).add(ItemIds.RICE, 4, engine.date),
        )
    }

    private fun scorch(cash: Long = 5_000) = human { it.copy(cash = cash, scorched = Scorch(since = 1)) }

    private fun card() = MorningCard("Dry 3 · Wed", WeatherIcon.Clear, "Clear", listOf("Chore line", "Other line"))

    // ---- The morning card ----

    @Test
    fun aFiresLinesComeFirstAndAfterATheftsOrAColds() {
        val drama = DramaTunables()
        val fire = card().withIncidents(null, null, drama, fire = true)
        assertEquals(listOf(fireMorningLine(), FIRE_PREVENTION, "Chore line"), fire.today)
        assertEquals("A kitchen fire in the night. Nobody was hurt.", fire.today[0])

        // The engine gives one incident a night; were there more, the fire's lines would follow the others.
        val after = card().withIncidents(Theft(ItemIds.TOMATO, 4, fromChest = true), null, drama, fire = true)
        assertEquals(THEFT_PREVENTION, after.today[1])
        assertEquals(fireMorningLine(), after.today[2])
        val cold = card().withIncidents(null, Sickness(since = 3, until = 4), drama, fire = true)
        assertTrue(cold.today[0].startsWith("You caught a cold."))
        assertEquals(fireMorningLine(), cold.today[1])
        assertEquals(card(), card().withIncidents(null, null, drama, fire = false))
    }

    @Test
    fun aNightsFireIsOnTheMorningCardAndTheChipShows() = runTest {
        val world = world()
        kitchen()
        drama {
            it.copy(theftChancePercent = 0, sickChancePercent = 0, sickSkippedMealsPercent = 0, fireChancePercent = 100)
        }
        human { it.copy(joinedDay = -20) }
        assertFalse(world.ui.hud!!.scorched)
        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        val at = morning.today.indexOf(fireMorningLine())
        assertTrue(at >= 0, morning.today.toString())
        assertEquals(FIRE_PREVENTION, morning.today[at + 1])
        assertNotNull(player.scorched)
        assertTrue(world.ui.hud!!.scorched)
    }

    // ---- The Scorched chip and its card ----

    @Test
    fun theChipOpensTheCardWhichHoldsWalkingAndBackCloses() = runTest {
        val world = world()
        assertFalse(world.ui.hud!!.scorched)
        world.onAction(WorldAction.OpenScorchedCard)
        assertNull(world.ui.scorchedCard, "nothing opens while the kitchen is fine")

        scorch()
        assertTrue(world.ui.hud!!.scorched)
        world.onAction(WorldAction.OpenScorchedCard)
        val card = assertNotNull(world.ui.scorchedCard)
        assertEquals(listOf(SCORCHED_LINE, scorchedStaminaLine(engine.tunables.drama)), card.lines)
        assertEquals("−10 max stamina until the kitchen is repaired.", card.lines[1])
        assertEquals("Not now", card.dismiss)
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.scorchedCard)
        assertFalse(world.ui.holdsWalking)

        world.onAction(WorldAction.OpenScorchedCard)
        world.onAction(WorldAction.CloseScorchedCard)
        assertNull(world.ui.scorchedCard)
        assertTrue(game.sent.none { it is Action.RepairKitchen })
    }

    // ---- The Kitchen sheet ----

    @Test
    fun aScorchedKitchenOpensTheSheetWithItsLineAndCookDisabled() = runTest {
        kitchen()
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        world.onAction(WorldAction.Moved(BESIDE_COUNTER))
        assertNull(world.ui.inReach?.blocked)
        world.onAction(WorldAction.Use)
        val fine = assertNotNull(world.ui.cook)
        assertNull(fine.scorched)
        assertTrue(fine.rows.single { it.recipeId == "fried_egg_rice" }.canCook)
        world.onAction(WorldAction.CloseSheet)

        scorch()
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Cook, reach.verb)
        assertNull(reach.blocked, "the sheet still opens to say why")
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.cook)
        assertEquals(SCORCHED_LINE, sheet.scorched)
        sheet.rows.filterNot { it.locked }.forEach {
            assertFalse(it.canCook, it.recipeId)
            assertEquals(SCORCHED, it.why, it.recipeId)
        }
    }

    // ---- The Hardware Store ----

    private fun WorldViewModel.openTools() {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(clock = Clock.at(8, 0)) else it }) }
        onAction(WorldAction.Moved(Tile(4, 0)))
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
    }

    @Test
    fun theExtinguisherIsAToolsRowWithItsPictureUntilOwned() = runTest {
        human { it.copy(cash = 5_000) }
        val world = world()
        world.openTools()
        val row = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.Buy(Upgrade.FIRE_EXTINGUISHER) }
        assertEquals("Fire extinguisher", row.name)
        assertEquals(pesos(engine.tunables.drama.extinguisherPrice), row.price)
        assertEquals("₱800", row.price)
        assertEquals("Buy", row.action)
        assertTrue(row.enabled)
        assertEquals(EXTINGUISHER_SPRITE, row.sprite)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.FIRE_EXTINGUISHER)))
        assertTrue(player.extinguisher)
        val owned = assertNotNull(world.ui.store).rows.single { it.item == row.item }
        assertEquals("Owned", owned.action)
        assertFalse(owned.enabled)
    }

    @Test
    fun theRepairRowShowsOnlyWhileScorched() = runTest {
        human { it.copy(cash = 5_000) }
        val world = world()
        world.openTools()
        assertTrue(assertNotNull(world.ui.store).rows.none { it.item == StoreItem.RepairKitchen })

        scorch()
        val row = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.RepairKitchen }
        assertEquals("Kitchen repair", row.name)
        assertEquals(pesos(engine.kitchenRepairPrice()), row.price)
        assertEquals("Repair · ₱500", row.action)
        assertTrue(row.enabled)
    }

    @Test
    fun repairingThroughTheStoreClearsTheScorchAndToasts() = runTest {
        human { it.copy(cash = 5_000) }
        val world = world()
        world.openTools()
        scorch()
        assertTrue(world.ui.hud!!.scorched)
        val cash = player.cash
        val clock = player.clock.minutes

        world.onAction(WorldAction.BuyAtStore(StoreItem.RepairKitchen))

        assertEquals(listOf<Action>(Action.RepairKitchen), game.sent.filterIsInstance<Action.RepairKitchen>())
        assertNull(player.scorched)
        assertEquals(cash - engine.kitchenRepairPrice(), player.cash)
        assertEquals(clock + engine.tunables.drama.fireRepairMinutes, player.clock.minutes)
        assertEquals(REPAIRED_TOAST, world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertFalse(world.ui.hud!!.scorched)
        assertTrue(assertNotNull(world.ui.store).rows.none { it.item == StoreItem.RepairKitchen })
    }

    @Test
    fun theRepairRowIsDisabledWithTheRefusal() = runTest {
        scorch(cash = 100)
        val world = world()
        world.openTools()
        val short = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.RepairKitchen }
        assertEquals("Need ₱400 more", short.action)
        assertFalse(short.enabled)

        human { it.copy(cash = 5_000, clock = Clock.at(17, 40)) }
        val late = assertNotNull(world.ui.store).rows.single { it.item == StoreItem.RepairKitchen }
        assertEquals("Too late", late.action)
        assertFalse(late.enabled)

        val closed = engine.storeSheet(player.copy(clock = Clock.at(6, 0)), StoreTab.Tools).rows
            .single { it.item == StoreItem.RepairKitchen }
        assertEquals("Closed", closed.action)
        assertFalse(closed.enabled)
    }

    // ---- The counter's tint ----

    @Test
    fun onlyAScorchedKitchenCounterIsDimmed() = runTest {
        val map = TiledMap.parse("house-1", TestMaps.read("files/maps/house-1.tmj").decodeToString())
        val placed = listOf(Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4), Placement(FurnitureKind.TABLE, 6, 5))
        val fine = map.withFurniture(placed)
        assertTrue(fine.sprites.all { it.dim == 0f })
        val scorched = map.withFurniture(placed, scorched = true)
        val counter = scorched.sprites.single { it.sprite == FurnitureKind.KITCHEN_COUNTER.sprite }
        assertEquals(SCORCHED_DIM, counter.dim)
        assertEquals(0.3f, SCORCHED_DIM)
        assertTrue(scorched.sprites.filter { it !== counter }.all { it.dim == 0f })
    }

    @Test
    fun theHouseRedrawsTheCounterWhenScorchedAndRepaired() = runTest {
        kitchen()
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        fun counterDim() = world.ui.map!!.sprites.single { it.sprite == FurnitureKind.KITCHEN_COUNTER.sprite }.dim
        assertEquals(0f, counterDim())
        scorch()
        assertEquals(SCORCHED_DIM, counterDim())
        human { it.copy(scorched = null) }
        assertEquals(0f, counterDim())
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
        val BESIDE_COUNTER = Tile(4, 5)
    }
}
