package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.coursePrice
import com.creativegrpcx.cutetownlife.core.sim.furnitureSellPrice
import com.creativegrpcx.cutetownlife.core.sim.isTradesCertified
import com.creativegrpcx.cutetownlife.core.sim.materialPrice
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.workbenchRepairPrice
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.BUILT_BY_YOU
import com.creativegrpcx.cutetownlife.core.ui.CERTIFIED_TOAST
import com.creativegrpcx.cutetownlife.core.ui.MATERIALS_HEADING
import com.creativegrpcx.cutetownlife.core.ui.NOT_CERTIFIED_LINE
import com.creativegrpcx.cutetownlife.core.ui.NO_TOOLS_TO_REPAIR
import com.creativegrpcx.cutetownlife.core.ui.NO_WORKBENCH_LINE
import com.creativegrpcx.cutetownlife.core.ui.benchRepairedToast
import com.creativegrpcx.cutetownlife.core.ui.boughtMaterialToast
import com.creativegrpcx.cutetownlife.core.ui.buildButton
import com.creativegrpcx.cutetownlife.core.ui.builtToast
import com.creativegrpcx.cutetownlife.core.ui.buyMaterialButton
import com.creativegrpcx.cutetownlife.core.ui.cantSellLine
import com.creativegrpcx.cutetownlife.core.ui.classDoneToast
import com.creativegrpcx.cutetownlife.core.ui.classesLine
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.enrolButton
import com.creativegrpcx.cutetownlife.core.ui.enrolledToast
import com.creativegrpcx.cutetownlife.core.ui.finishByLine
import com.creativegrpcx.cutetownlife.core.ui.haveLine
import com.creativegrpcx.cutetownlife.core.ui.materialPriceLine
import com.creativegrpcx.cutetownlife.core.ui.noClassLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.sellFurnitureButton
import com.creativegrpcx.cutetownlife.core.ui.soldFurnitureToast
import com.creativegrpcx.cutetownlife.core.ui.tradesLevelLine
import com.creativegrpcx.cutetownlife.core.ui.workbenchHeader
import com.creativegrpcx.cutetownlife.core.ui.workbenchRepairLine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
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
 * CTL-1019: the Trades course, the evening class, the workbench, the Hardware Store's materials and its sell rows on
 * screen, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TradesViewModelTest {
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

    /** A worker on day 40, 10:00, Labor 2, with cash and stamina. */
    @BeforeTest
    fun aWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.copy(date = GameDate(40)) }
        human {
            it.copy(
                clock = Clock.at(10, 0),
                stamina = 500,
                cash = 30_000,
                skillMilliXp = it.skillMilliXp + (Skill.LABOR to 100_000L),
            )
        }
    }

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

    private fun certified() = human {
        it.copy(trades = TradesCourse(enrolledOn = 30, classesDone = 3, lastClassOn = 36, certifiedOn = 36))
    }

    private fun tradesXp(xp: Long) = human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.TRADES to xp * 1_000)) }

    private fun WorldViewModel.toDesk() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
    }

    private fun WorldViewModel.atTheStore(tab: StoreTab) {
        onAction(WorldAction.Moved(STORE_DOOR))
        assertEquals(Verb.Talk, ui.inReach?.verb)
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseStoreTab(tab))
    }

    private fun WorldViewModel.besideTheBench() {
        onAction(WorldAction.Moved(HOUSE_DOOR))
        onAction(WorldAction.Moved(BESIDE_BENCH))
    }

    private fun bench(placed: Boolean = true) = human {
        it.copy(
            furniture = if (placed) {
                it.furniture.copy(placed = it.furniture.placed + Placement(FurnitureKind.WORKBENCH, 3, 4))
            } else {
                it.furniture.copy(box = mapOf(FurnitureKind.WORKBENCH to 1))
            },
        )
    }

    // ---- The Hardware Store ----

    @Test
    fun theToolsTabListsLumberAndSparePartsWithTheirSteppers() = runTest {
        val world = world()
        world.atTheStore(StoreTab.Tools)
        val rows = assertNotNull(world.ui.store).rows.filter { it.item is StoreItem.Material }
        assertEquals(listOf(ItemIds.LUMBER, ItemIds.SPARE_PARTS), rows.map { (it.item as StoreItem.Material).itemId })
        assertEquals(MATERIALS_HEADING, rows[0].heading)
        assertNull(rows[1].heading)
        assertEquals("Lumber", rows[0].name)
        assertEquals(materialPriceLine(engine.materialPrice(ItemIds.LUMBER)), rows[0].line)
        assertEquals(buyMaterialButton(engine.materialPrice(ItemIds.LUMBER)), rows[0].action)
        assertEquals(1, rows[0].amount?.value)
        assertNotNull(rows[0].sprite)
    }

    @Test
    fun buyingMaterialsSendsBuyMaterialAtTheStepperAmount() = runTest {
        val world = world()
        world.atTheStore(StoreTab.Tools)
        val price = engine.materialPrice(ItemIds.LUMBER)
        world.onAction(WorldAction.SetMaterialAmount(ItemIds.LUMBER, 3))
        val row = assertNotNull(world.ui.store).rows.first { it.item == StoreItem.Material(ItemIds.LUMBER) }
        assertEquals(3, row.amount?.value)
        assertEquals(buyMaterialButton(price * 3), row.action)

        val before = player.cash
        world.onAction(WorldAction.BuyAtStore(StoreItem.Material(ItemIds.LUMBER)))

        assertTrue(Action.BuyMaterial(ItemIds.LUMBER, 3) in game.sent)
        assertEquals(3L, player.inventory.count(ItemIds.LUMBER))
        assertEquals(before - price * 3, player.cash)
        assertEquals(boughtMaterialToast(3, "Lumber", price * 3), world.ui.toast?.message)
    }

    @Test
    fun aMaterialRowSaysWhyItCantBeBought() = runTest {
        human { it.copy(cash = 10) }
        val world = world()
        world.atTheStore(StoreTab.Tools)
        val price = engine.materialPrice(ItemIds.LUMBER)
        val row = assertNotNull(world.ui.store).rows.first { it.item is StoreItem.Material }
        assertFalse(row.enabled)
        assertEquals("Need ${pesos(price - 10)} more", row.action)
    }

    @Test
    fun theFurnitureTabListsTheWorkbenchAndSellsWhatYouBuilt() = runTest {
        human {
            it.copy(
                furniture = it.furniture.copy(
                    box = mapOf(FurnitureKind.TABLE to 1, FurnitureKind.CHAIR to 1),
                    built = mapOf(FurnitureKind.TABLE to 1),
                ),
            )
        }
        val world = world()
        world.atTheStore(StoreTab.Furniture)
        val rows = assertNotNull(world.ui.store).rows
        assertTrue(rows.any { it.item == StoreItem.Furniture(FurnitureKind.WORKBENCH) }, "the workbench is for sale")
        val sells = rows.filter { it.item is StoreItem.SellBuilt }
        assertEquals(listOf(StoreItem.SellBuilt(FurnitureKind.TABLE)), sells.map { it.item }, "only the built table")
        val price = engine.furnitureSellPrice(FurnitureKind.TABLE)!!
        assertEquals(BUILT_BY_YOU, sells[0].line)
        assertEquals(sellFurnitureButton(price), sells[0].action)
        assertTrue(sells[0].enabled)

        val cash = player.cash
        world.onAction(WorldAction.BuyAtStore(StoreItem.SellBuilt(FurnitureKind.TABLE)))

        assertTrue(Action.SellFurniture(FurnitureKind.TABLE) in game.sent)
        assertEquals(cash + price, player.cash)
        assertNull(player.furniture.box[FurnitureKind.TABLE])
        assertEquals(soldFurnitureToast("Table", price), world.ui.toast?.message)
        assertTrue(assertNotNull(world.ui.store).rows.none { it.item is StoreItem.SellBuilt }, "sold: no row")
    }

    @Test
    fun theLastChestIsntSoldBack() = runTest {
        human {
            it.copy(
                furniture = it.furniture.copy(
                    placed = it.furniture.placed.filter { p -> p.kind != FurnitureKind.CHEST },
                    box = mapOf(FurnitureKind.CHEST to 1),
                    built = mapOf(FurnitureKind.CHEST to 1),
                ),
            )
        }
        val world = world()
        world.atTheStore(StoreTab.Furniture)
        val row = assertNotNull(world.ui.store).rows.single { it.item is StoreItem.SellBuilt }
        assertFalse(row.enabled)
        assertEquals(cantSellLine("Storage chest"), row.note)
    }

    // ---- The course at the Hall ----

    @Test
    fun theDeskButtonShowsUntilCertified() = runTest {
        val world = world()
        assertFalse(world.ui.tradesButton, "not at the desk")
        world.toDesk()
        assertTrue(world.ui.tradesButton)
        world.onAction(WorldAction.OpenTradesCourse)
        assertNotNull(world.ui.tradesCourse)
        assertFalse(world.ui.tradesButton, "the buttons go while the card is open")
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.CloseTradesCourse)
        assertNull(world.ui.tradesCourse)
        assertTrue(world.ui.tradesButton)
        assertFalse(world.ui.holdsWalking)

        certified()
        assertFalse(world.ui.tradesButton, "gone once certified")
        world.onAction(WorldAction.OpenTradesCourse)
        assertNull(world.ui.tradesCourse, "the action needs the button")
    }

    @Test
    fun theCardNamesTheTermsAndEnrolSendsEnrolCourse() = runTest {
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.OpenTradesCourse)
        val card = assertNotNull(world.ui.tradesCourse)
        val price = engine.coursePrice()
        assertEquals("Trades course", card.title)
        assertEquals(
            listOf(
                "Learn a trade. ${pesos(price)}, then three evening classes at the Hall,",
                "18:00 to 20:00, within 14 days. Needs Labor 2.",
            ),
            card.lines,
        )
        assertEquals(enrolButton(price), card.enrolButton)
        assertNull(card.blocked)

        world.onAction(WorldAction.EnrolTradesCourse)

        assertTrue(Action.EnrolCourse in game.sent)
        assertEquals(TradesCourse(enrolledOn = 40), player.trades)
        assertEquals(30_000 - price, player.cash)
        assertEquals(enrolledToast(18), world.ui.toast?.message)
        val enrolled = assertNotNull(world.ui.tradesCourse)
        assertNull(enrolled.enrolButton)
        assertEquals(
            listOf(classesLine(0, 3, true, 18), finishByLine(GameDate(53).dayLabel)),
            enrolled.lines,
        )
    }

    @Test
    fun theEnrolButtonIsDisabledWithTheEnginesWords() = runTest {
        human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.LABOR to 0L)) }
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.OpenTradesCourse)
        assertEquals("That needs Labor 2.", world.ui.tradesCourse?.blocked)

        human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.LABOR to 100_000L), cash = 100) }
        assertTrue(assertNotNull(world.ui.tradesCourse?.blocked).startsWith("That costs"))
    }

    // ---- The class ----

    private fun enrolled(done: Int = 0, lastOn: Int? = null) =
        human { it.copy(trades = TradesCourse(enrolledOn = 39, classesDone = done, lastClassOn = lastOn)) }

    @Test
    fun theClassVerbIsOnlyInTheEveningWindowWhileEnrolled() = runTest {
        enrolled()
        val world = world()
        world.toDesk()
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "10:00")

        human { it.copy(clock = Clock.at(17, 59)) }
        world.onAction(WorldAction.Moved(Tile(6, 3)))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "17:59")

        human { it.copy(clock = Clock.at(18, 0)) }
        world.onAction(WorldAction.Moved(Tile(6, 3)))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Class, reach.verb)
        assertNull(reach.blocked)
        assertEquals("2 h · 5 stamina", reach.cost)

        human { it.copy(clock = Clock(Clock.at(18, 0).minutes + 30)) }
        world.onAction(WorldAction.Moved(Tile(6, 3)))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "18:30")
    }

    @Test
    fun noClassVerbWithoutTheCourseOrAfterTodaysClass() = runTest {
        human { it.copy(clock = Clock.at(18, 0)) }
        val world = world()
        world.toDesk()
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "not enrolled")

        enrolled(done = 1, lastOn = 40)
        world.onAction(WorldAction.Moved(Tile(6, 3)))
        world.onAction(WorldAction.Moved(BY_THE_DESK))
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "one class a day")
    }

    @Test
    fun attendingAClassSendsAttendClassAndToastsTheXp() = runTest {
        enrolled()
        human { it.copy(clock = Clock.at(18, 0)) }
        val world = world()
        world.toDesk()
        assertEquals(Verb.Class, world.ui.inReach?.verb)

        world.onAction(WorldAction.Use)

        assertTrue(Action.AttendClass in game.sent)
        assertEquals(1, player.trades?.classesDone)
        assertEquals(40L, player.xp(Skill.TRADES))
        assertEquals(classDoneToast(40), world.ui.toast?.message)
        assertEquals(Verb.Pass, world.ui.inReach?.verb, "the next class is tomorrow")
    }

    @Test
    fun theThirdClassCertifiesAndToastsIt() = runTest {
        enrolled(done = 2, lastOn = 39)
        human { it.copy(clock = Clock.at(18, 0)) }
        val world = world()
        world.toDesk()
        world.onAction(WorldAction.Use)

        assertTrue(player.isTradesCertified)
        assertEquals(CERTIFIED_TOAST, world.ui.toast?.message)
    }

    @Test
    fun aTiredPlayerSeesTheClassDisabled() = runTest {
        enrolled()
        human { it.copy(clock = Clock.at(18, 0), stamina = 2) }
        val world = world()
        world.toDesk()
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Class, reach.verb)
        assertEquals("Too tired", reach.blocked?.label)
        world.onAction(WorldAction.Use)
        assertTrue(Action.AttendClass !in game.sent, "a blocked button sends nothing")
    }

    @Test
    fun todayInTheVillageNamesTheClassWhileOneIsLeft() = runTest {
        enrolled()
        assertContains(engine.villageToday(player), "Trades class at 18:00")

        human { it.copy(clock = Clock.at(18, 45)) }
        assertTrue("Trades class at 18:00" !in engine.villageToday(player), "the window closed")

        human {
            it.copy(clock = Clock.at(9, 0), trades = TradesCourse(enrolledOn = 39, classesDone = 1, lastClassOn = 40))
        }
        assertTrue("Trades class at 18:00" !in engine.villageToday(player), "attended today")

        certified()
        assertTrue("Trades class at 18:00" !in engine.villageToday(player), "certified")
    }

    // ---- The workbench ----

    @Test
    fun theBenchIsBuildAndNotCertifiedBeforeTheCourse() = runTest {
        bench()
        val world = world()
        world.besideTheBench()
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Build, reach.verb)
        assertEquals("Not certified", reach.blocked?.label)
        assertEquals(NOT_CERTIFIED_LINE, reach.blocked?.detail)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.workbench)
    }

    @Test
    fun aBenchOnlyInTheBoxIsNoBuildVerb() = runTest {
        bench(placed = false)
        val world = world()
        world.besideTheBench()
        assertTrue(world.ui.inReach?.verb != Verb.Build)
    }

    @Test
    fun theSheetListsEachPieceWithItsLocksAndHaveLines() = runTest {
        bench()
        certified()
        tradesXp(100)
        human { it.copy(inventory = it.inventory.add(ItemIds.LUMBER, 5, engine.date)) }
        val world = world()
        world.besideTheBench()
        assertNull(world.ui.inReach?.blocked)
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.workbench)
        assertTrue(world.ui.sheetOpen)
        assertEquals("Workbench", sheet.title)
        assertEquals(workbenchHeader(2, 3), sheet.header)
        assertEquals(
            listOf(
                FurnitureKind.CHAIR,
                FurnitureKind.PET_BED,
                FurnitureKind.TABLE,
                FurnitureKind.CHEST,
                FurnitureKind.CHILD_BED,
                FurnitureKind.WARDROBE,
            ),
            sheet.rows.map { it.kind },
        )
        val table = sheet.rows.first { it.kind == FurnitureKind.TABLE }
        assertEquals("4 lumber · 90 min · 10 stamina", table.costLine)
        assertEquals(listOf(HaveLine(haveLine("Lumber", 5, 4), true)), table.lines)
        assertEquals(buildButton(90), table.button)
        assertTrue(table.canBuild)
        val chest = sheet.rows.first { it.kind == FurnitureKind.CHEST }
        assertTrue(chest.locked)
        assertEquals(tradesLevelLine(3), chest.lockLine)
        assertEquals(listOf("Lumber 5 / 5", "Iron bar 0 / 1"), chest.lines.map { it.text })
        assertFalse(chest.lines[1].enough)
        assertEquals(tradesLevelLine(4), sheet.rows.first { it.kind == FurnitureKind.WARDROBE }.lockLine)
        assertEquals(NO_TOOLS_TO_REPAIR, sheet.noRepairs)

        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.workbench)
    }

    @Test
    fun buildingSendsBuildFurnitureAndKeepsTheSheetOpen() = runTest {
        bench()
        certified()
        tradesXp(100)
        human { it.copy(inventory = it.inventory.add(ItemIds.LUMBER, 5, engine.date)) }
        val world = world()
        world.besideTheBench()
        world.onAction(WorldAction.Use)

        world.onAction(WorldAction.BuildPiece(FurnitureKind.TABLE))

        assertTrue(Action.BuildFurniture(FurnitureKind.TABLE) in game.sent)
        assertEquals(1L, player.inventory.count(ItemIds.LUMBER))
        assertEquals(1, player.furniture.box[FurnitureKind.TABLE])
        assertEquals(builtToast("Table", 60), world.ui.toast?.message)
        val sheet = assertNotNull(world.ui.workbench, "the sheet stays open")
        val table = sheet.rows.first { it.kind == FurnitureKind.TABLE }
        assertFalse(table.canBuild)
        assertEquals("You have only 1 lumber.", table.why)
    }

    @Test
    fun aBuildThatIsRefusedSendsNothingUseful() = runTest {
        bench()
        certified()
        tradesXp(100)
        val world = world()
        world.besideTheBench()
        world.onAction(WorldAction.Use)
        val chair = assertNotNull(world.ui.workbench).rows.first { it.kind == FurnitureKind.CHAIR }
        assertFalse(chair.canBuild)
        assertEquals("You have only 0 lumber.", chair.why)

        world.onAction(WorldAction.BuildPiece(FurnitureKind.CHAIR))
        assertEquals(0, player.furniture.box[FurnitureKind.CHAIR] ?: 0)
        assertEquals("You have only 0 lumber.", world.ui.toast?.message)
    }

    @Test
    fun aWornToolIsRepairedAtTheBench() = runTest {
        bench()
        certified()
        human { it.copy(tools = it.tools + (Tool.HOE to HeldTool(condition = 40))) }
        val world = world()
        world.besideTheBench()
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.workbench)
        assertNull(sheet.noRepairs)
        val row = sheet.repairs.single()
        assertEquals(Tool.HOE, row.tool)
        val price = engine.workbenchRepairPrice(Tool.HOE, HeldTool(condition = 40))
        assertEquals(workbenchRepairLine(40, price, 30), row.line)
        assertTrue(row.canRepair)

        val cash = player.cash
        world.onAction(WorldAction.RepairAtBench(Tool.HOE))

        assertTrue(Action.RepairTool(Tool.HOE, atWorkbench = true) in game.sent)
        assertEquals(HeldTool.MAX_CONDITION, player.tool(Tool.HOE).condition)
        assertEquals(cash - price, player.cash)
        assertEquals(benchRepairedToast("Hoe", 20), world.ui.toast?.message)
        assertTrue(assertNotNull(world.ui.workbench).repairs.isEmpty())
    }

    // ---- Skills and words ----

    @Test
    fun theTradesRowStopsReadingNotStartedOnceItHasXp() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.ChooseBagTab(BagTab.Skills))
        assertFalse(assertNotNull(world.ui.skills).rows.first { it.skill == Skill.TRADES }.started)

        tradesXp(40)
        val row = assertNotNull(world.ui.skills).rows.first { it.skill == Skill.TRADES }
        assertTrue(row.started)
        assertEquals("Lv 1", row.level)
        assertNotNull(row.next)
    }

    @Test
    fun theNewRefusalsReadInWords() {
        assertEquals(NOT_CERTIFIED_LINE, Rejection.NotCertified.message())
        assertEquals(NO_WORKBENCH_LINE, Rejection.NoWorkbench.message())
        assertEquals(
            noClassLine(18, tomorrow = true),
            Rejection.NoClassNow(Clock.at(18, 0), tomorrow = true).message(),
        )
        assertEquals(
            noClassLine(18, tomorrow = false),
            Rejection.NoClassNow(Clock.at(18, 0), tomorrow = false).message(),
        )
        assertEquals(cantSellLine("Bed"), Rejection.CantSell(FurnitureKind.BED).message())
        for (r in listOf(
            Rejection.NotEnrolled,
            Rejection.AlreadyEnrolled,
            Rejection.AlreadyCertified,
            Rejection.ClassToday,
        )) {
            assertTrue(r.message() != "You can't do that now.", "$r has words")
        }
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
        val STORE_DOOR = Tile(4, 0)
        val HOUSE_DOOR = Tile(6, 2)
        val BESIDE_BENCH = Tile(4, 5)
    }
}
