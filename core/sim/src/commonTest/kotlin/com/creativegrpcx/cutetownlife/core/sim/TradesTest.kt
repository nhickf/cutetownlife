package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.BED
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CHAIR
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CHEST
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CRIB
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.KITCHEN_COUNTER
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.PHOTO_FRAME_SMALL
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.TABLE
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.WARDROBE
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.WORKBENCH
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.IRON_BAR
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.LUMBER
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SPARE_PARTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-1017: lumber and spare parts, the Trades course, the workbench, building and selling furniture. */
class TradesTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private val today = GameDate(5)

    private fun xpAt(skill: Skill, level: Int): Pair<Skill, Long> = skill to Balance.XP_FOR_LEVEL[level - 1] * 1_000

    /** Day 5, [clock], ₱10,000, 80 stamina, Labor 2, an empty bag. */
    private fun farmer(clock: Clock = Clock.at(9, 0)) = GameState.newFarmer(seed = 1).copy(date = today).withPlayer {
        it.copy(
            clock = clock,
            cash = 10_000,
            stamina = 80,
            inventory = Inventory(),
            skillMilliXp = mapOf(xpAt(Skill.LABOR, 2)),
        )
    }

    /** A certified player at Trades [level] at home at 12:00 with a workbench placed (or [inBox]) and [lumber]. */
    private fun bench(level: Int = 1, lumber: Long = 10, bars: Long = 0, inBox: Boolean = false) =
        farmer(Clock.at(12, 0)).withPlayer {
            val f = it.furniture
            it.copy(
                trades = TradesCourse(enrolledOn = 1, classesDone = 3, lastClassOn = 3, certifiedOn = 3),
                skillMilliXp = it.skillMilliXp + xpAt(Skill.TRADES, level),
                inventory = Inventory().add(LUMBER, lumber, today).let { bag ->
                    if (bars > 0) bag.add(IRON_BAR, bars, today) else bag
                },
                furniture = if (inBox) {
                    f.copy(box = mapOf(WORKBENCH to 1))
                } else {
                    f.copy(placed = f.placed + Placement(WORKBENCH, 1, 4))
                },
            )
        }

    @Test
    fun theCatalogRowsAreTheTicket() {
        val lumber = Catalog.item(LUMBER)
        assertEquals(listOf(ItemCategory.CRAFTED, ItemUnit.PIECE), listOf(lumber.category, lumber.unit))
        assertEquals(60, lumber.basePrice)
        assertNull(lumber.shelfDays)
        val parts = Catalog.item(SPARE_PARTS)
        assertEquals(listOf(ItemCategory.CRAFTED, ItemUnit.PIECE), listOf(parts.category, parts.unit))
        assertEquals(120, parts.basePrice)
        assertNull(parts.shelfDays)
        // Never traded: not in the village demand.
        assertFalse(LUMBER in t.villageDemand || SPARE_PARTS in t.villageDemand)
    }

    @Test
    fun buyingMaterialsAtTheHardwareStore() {
        val state = farmer()
        val bought = state.act(Action.BuyMaterial(LUMBER, 4)).act(Action.BuyMaterial(SPARE_PARTS, 1))
        assertEquals(4L, bought.player.inventory.count(LUMBER))
        assertEquals(1L, bought.player.inventory.count(SPARE_PARTS))
        assertEquals(10_000L - 240 - 120, bought.player.cash)
        assertEquals(-360L, bought.player.flowsToday[MoneyFlow.MATERIALS])
        assertEquals(FlowClass.SINK, MoneyFlow.MATERIALS.flowClass)
        assertEquals(state.player.clock + t.errandCost.minutes * 2, bought.player.clock)
        // After inflation.
        val inflated = state.copy(priceIndexPermille = 1_100)
        assertEquals(66L, inflated.materialPrice(LUMBER))
        assertEquals(10_000L - 132, inflated.act(Action.BuyMaterial(LUMBER, 2)).player.cash)
    }

    @Test
    fun buyingMaterialsRefusalsInOrder() {
        assertEquals(Rejection.NotOnMenu(RICE), farmer(Clock.at(7, 0)).refused(Action.BuyMaterial(RICE, 0)))
        assertEquals(Rejection.InvalidQuantity(0), farmer(Clock.at(7, 0)).refused(Action.BuyMaterial(LUMBER, 0)))
        assertEquals(Rejection.HardwareStoreClosed, farmer(Clock.at(7, 0)).refused(Action.BuyMaterial(LUMBER, 999)))
        assertEquals(
            Rejection.NotEnoughCash(needed = 60L * 999, available = 10_000),
            farmer().refused(Action.BuyMaterial(LUMBER, 999)),
        )
    }

    @Test
    fun enrollingRefusalsInOrder() {
        val certified = TradesCourse(enrolledOn = 1, classesDone = 3, certifiedOn = 3)
        val worst = farmer(Clock.at(18, 0)).withPlayer {
            it.copy(
                mining = it.mining.copy(atQuarry = true),
                skillMilliXp = emptyMap(),
                trades = TradesCourse(enrolledOn = 2),
                cash = 100,
            )
        }
        assertEquals(Rejection.NotHere(VILLAGE_HALL_PLACE), worst.refused(Action.EnrolCourse))
        val inVillage = worst.withPlayer { it.copy(mining = it.mining.copy(atQuarry = false)) }
        assertEquals(
            Rejection.HallClosed(t.government.hallOpens, t.government.hallCloses),
            inVillage.refused(Action.EnrolCourse),
        )
        val open = inVillage.withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertEquals(Rejection.SkillTooLow(Skill.LABOR, 2), open.refused(Action.EnrolCourse))
        val labor = open.withPlayer { it.copy(skillMilliXp = mapOf(xpAt(Skill.LABOR, 2))) }
        assertEquals(Rejection.AlreadyEnrolled, labor.refused(Action.EnrolCourse))
        assertEquals(
            Rejection.AlreadyCertified,
            labor.withPlayer {
                it.copy(trades = certified)
            }.refused(Action.EnrolCourse),
        )
        assertEquals(
            Rejection.NotEnoughCash(needed = 1_500, available = 100),
            labor.withPlayer { it.copy(trades = null) }.refused(Action.EnrolCourse),
        )
    }

    @Test
    fun enrollingPaysTheFeeNow() {
        val state = farmer()
        val enrolled = state.act(Action.EnrolCourse)
        assertEquals(TradesCourse(enrolledOn = 5), enrolled.player.trades)
        assertTrue(enrolled.player.isTradesEnrolled)
        assertFalse(enrolled.player.isTradesCertified)
        assertEquals(10_000L - 1_500, enrolled.player.cash)
        assertEquals(-1_500L, enrolled.player.flowsToday[MoneyFlow.COURSES])
        assertEquals(FlowClass.SINK, MoneyFlow.COURSES.flowClass)
        assertEquals(state.player.clock + t.errandCost.minutes, enrolled.player.clock)
        val inflated = state.copy(priceIndexPermille = 1_100)
        assertEquals(1_650L, inflated.coursePrice())
        assertEquals(10_000L - 1_650, inflated.act(Action.EnrolCourse).player.cash)
    }

    /** [state] on [day] at [clock] with 80 stamina (a new day, without playing the night). */
    private fun on(state: GameState, day: Int, clock: Clock = Clock.at(18, 0)) =
        state.copy(date = GameDate(day)).withPlayer { it.copy(clock = clock, stamina = 80) }

    @Test
    fun threeClassesOnThreeDaysCertify() {
        val enrolled = farmer().act(Action.EnrolCourse)
        val first = on(enrolled, 5).act(Action.AttendClass)
        assertEquals(Clock.at(20, 0), first.player.clock)
        assertEquals(75, first.player.stamina)
        assertEquals(40L, first.player.xp(Skill.TRADES))
        assertEquals(TradesCourse(enrolledOn = 5, classesDone = 1, lastClassOn = 5), first.player.trades)
        assertEquals(Rejection.ClassToday, on(first, 5).refused(Action.AttendClass))
        val second = on(first, 6, Clock.at(18, 29)).act(Action.AttendClass)
        assertFalse(second.player.isTradesCertified)
        val third = on(second, 9).act(Action.AttendClass)
        assertEquals(TradesCourse(5, classesDone = 3, lastClassOn = 9, certifiedOn = 9), third.player.trades)
        assertTrue(third.player.isTradesCertified)
        assertEquals(120L, third.player.xp(Skill.TRADES))
        assertEquals(2, third.player.level(Skill.TRADES))
        assertEquals(Rejection.AlreadyCertified, on(third, 10).refused(Action.AttendClass))
        assertEquals(Rejection.AlreadyCertified, on(third, 10, Clock.at(9, 0)).refused(Action.EnrolCourse))
    }

    @Test
    fun classRefusals() {
        assertEquals(Rejection.NotEnrolled, on(farmer(), 5).refused(Action.AttendClass))
        val enrolled = farmer().act(Action.EnrolCourse)
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            on(enrolled, 5).withPlayer {
                it.copy(mining = it.mining.copy(atQuarry = true))
            }.refused(Action.AttendClass),
        )
        // The 18:30 cut-off: 17:59 waits for today's, 18:30 is too late for it.
        assertEquals(
            Rejection.NoClassNow(Clock.at(18, 0), tomorrow = false),
            on(enrolled, 5, Clock.at(17, 59)).refused(Action.AttendClass),
        )
        assertEquals(
            Rejection.NoClassNow(Clock.at(18, 0), tomorrow = true),
            on(enrolled, 5, Clock.at(18, 30)).refused(Action.AttendClass),
        )
        assertNull(on(enrolled, 5, Clock.at(18, 29)).refused(Action.AttendClass))
        assertEquals(
            Rejection.TooTired(5, 4),
            on(enrolled, 5).withPlayer { it.copy(stamina = 4) }.refused(Action.AttendClass),
        )
    }

    @Test
    fun anUnfinishedCourseLapsesTheNightOfItsLastDay() {
        val enrolled = farmer().act(Action.EnrolCourse)
        val class1 = on(enrolled, 5).act(Action.AttendClass)
        // Day 17's night: still running (5 + 14 − 1 = 18 is its last day).
        val day17 = on(class1, 17, Clock.at(21, 0)).act(Action.Sleep)
        assertEquals(1, day17.player.trades?.classesDone)
        assertTrue(day17.player.inbox.none { it.kind == NoticeKind.COURSE_LAPSED })
        val lapsed = on(day17, 18, Clock.at(21, 0)).act(Action.Sleep)
        assertNull(lapsed.player.trades)
        assertEquals(40L, lapsed.player.xp(Skill.TRADES), "the class stays as XP")
        val notice = lapsed.player.inbox.single { it.kind == NoticeKind.COURSE_LAPSED }
        assertEquals(Notice(19, NoticeFrom.VILLAGE_HALL, NoticeKind.COURSE_LAPSED), notice)
        // Enrolling again pays again.
        val again = on(lapsed, 19, Clock.at(9, 0)).act(Action.EnrolCourse)
        assertEquals(TradesCourse(enrolledOn = 19), again.player.trades)
        assertEquals(lapsed.player.cash - 1_500, again.player.cash)
    }

    @Test
    fun aCertificateNeverLapses() {
        val certified = bench()
        val night = on(certified, 40, Clock.at(21, 0)).act(Action.Sleep)
        assertTrue(night.player.isTradesCertified)
        assertTrue(night.player.inbox.none { it.kind == NoticeKind.COURSE_LAPSED })
    }

    @Test
    fun theWorkbenchIsSoldAtTheHardwareStore() {
        assertEquals(2_500L, farmer().furniturePrice(WORKBENCH))
        assertEquals(listOf(2, 1), listOf(WORKBENCH.width, WORKBENCH.depth))
        assertTrue(WORKBENCH.hasUse)
        assertEquals("interior/table-wood", WORKBENCH.sprite)
        val bought = farmer().act(Action.BuyFurniture(WORKBENCH))
        assertEquals(1, bought.player.furniture.box[WORKBENCH])
        assertFalse(bought.player.hasWorkbench())
    }

    @Test
    fun buildRefusalsInOrder() {
        assertEquals(Rejection.NotOnMenu(KITCHEN_COUNTER.name), bench().refused(Action.BuildFurniture(KITCHEN_COUNTER)))
        assertEquals(Rejection.NoWorkbench, bench(inBox = true).refused(Action.BuildFurniture(CHAIR)))
        assertEquals(
            Rejection.NotCertified,
            bench().withPlayer { it.copy(trades = TradesCourse(enrolledOn = 4)) }.refused(Action.BuildFurniture(CHAIR)),
        )
        assertEquals(Rejection.SkillTooLow(Skill.TRADES, 3), bench(level = 2).refused(Action.BuildFurniture(CHEST)))
        assertEquals(
            Rejection.NotEnoughGoods(LUMBER, 4),
            bench(level = 3, lumber = 4).refused(Action.BuildFurniture(CHEST)),
        )
        assertEquals(Rejection.NotEnoughGoods(IRON_BAR, 0), bench(level = 3).refused(Action.BuildFurniture(CHEST)))
        assertEquals(
            Rejection.TooTired(10, 9),
            bench().withPlayer { it.copy(stamina = 9) }.refused(Action.BuildFurniture(CHAIR)),
        )
        val late = Clock(Clock.DAY_LENGTH - 30)
        assertEquals(
            Rejection.TooLate(late.minutes + 60),
            bench().withPlayer { it.copy(clock = late) }.refused(Action.BuildFurniture(CHAIR)),
        )
    }

    @Test
    fun aBuildTakesItsLumberBarMinutesAndStaminaAndGivesXp() {
        val state = bench(level = 3, lumber = 7, bars = 2)
        val built = state.act(Action.BuildFurniture(CHEST))
        val p = built.player
        assertEquals(2L, p.inventory.count(LUMBER))
        assertEquals(1L, p.inventory.count(IRON_BAR))
        assertEquals(state.player.clock + 120, p.clock)
        assertEquals(70, p.stamina)
        assertEquals(state.player.xp(Skill.TRADES) + 75, p.xp(Skill.TRADES))
        assertEquals(1, p.furniture.box[CHEST])
        assertEquals(mapOf(CHEST to 1), p.furniture.built)
        // A table: 4 lumber, 90 minutes, 60 XP.
        val table = bench(level = 2).act(Action.BuildFurniture(TABLE)).player
        assertEquals(6L, table.inventory.count(LUMBER))
        assertEquals(Clock.at(13, 30), table.clock)
        assertEquals(Balance.XP_FOR_LEVEL[1] + 60, table.xp(Skill.TRADES))
        assertEquals(t.furniture.trades.builds, TradesTunables.DEFAULT_BUILDS)
        assertEquals(BuildSpec(lumber = 8, ironBars = 0, minutes = 150, level = 4), t.furniture.trades.builds[WARDROBE])
    }

    @Test
    fun sellingABuiltAndABoughtPiece() {
        val built = bench(level = 2).act(Action.BuildFurniture(TABLE))
        val shop = built.withPlayer {
            it.copy(clock = Clock.at(14, 0), furniture = it.furniture.copy(box = it.furniture.box + (CHAIR to 1)))
        }
        val soldTable = shop.act(Action.SellFurniture(TABLE))
        assertEquals(shop.player.cash + 480, soldTable.player.cash)
        assertEquals(480L, soldTable.player.flowsToday[MoneyFlow.SHOP_SALES])
        assertEquals(emptyMap(), soldTable.player.furniture.built)
        assertNull(soldTable.player.furniture.box[TABLE])
        assertEquals(shop.player.clock + t.errandCost.minutes, soldTable.player.clock)
        val soldChair = soldTable.act(Action.SellFurniture(CHAIR))
        assertEquals(soldTable.player.cash + 180, soldChair.player.cash)
        // A wardrobe ₱900; after inflation.
        assertEquals(900L, shop.furnitureSellPrice(WARDROBE))
        assertEquals(528L, shop.copy(priceIndexPermille = 1_100).furnitureSellPrice(TABLE))
    }

    @Test
    fun sellRefusals() {
        val shop = farmer().withPlayer {
            it.copy(furniture = it.furniture.copy(box = mapOf(BED to 1, CRIB to 1, CHEST to 0)))
        }
        assertEquals(Rejection.CantSell(BED), shop.refused(Action.SellFurniture(BED)))
        assertEquals(Rejection.CantSell(CRIB), shop.refused(Action.SellFurniture(CRIB)))
        assertEquals(Rejection.CantSell(PHOTO_FRAME_SMALL), shop.refused(Action.SellFurniture(PHOTO_FRAME_SMALL)))
        // The starter chest is the last one.
        assertEquals(Rejection.CantSell(CHEST), shop.refused(Action.SellFurniture(CHEST)))
        assertEquals(Rejection.NotInBox(TABLE), shop.refused(Action.SellFurniture(TABLE)))
        val boxed = farmer(Clock.at(7, 0)).withPlayer {
            it.copy(furniture = it.furniture.copy(box = mapOf(CHEST to 1)))
        }
        assertEquals(Rejection.HardwareStoreClosed, boxed.refused(Action.SellFurniture(CHEST)))
        assertNull(boxed.withPlayer { it.copy(clock = Clock.at(9, 0)) }.refused(Action.SellFurniture(CHEST)))
    }

    @Test
    fun aBuiltPieceCountsInNetWorthAtTheSellShare() {
        val bench = bench(level = 2)
        val before = bench.netWorth(SOLO_PLAYER_ID)
        val placed = bench.player.furniture
        val built = bench.act(Action.BuildFurniture(TABLE))
        // The workbench counts as bought (₱2,500 at the resale share) on both sides; the lumber isn't traded.
        assertEquals(before + 480, built.netWorth(SOLO_PLAYER_ID))
        assertEquals(480L, built.player.furniture.builtValue(t))
        assertEquals(placed.bought(t), built.player.furniture.bought(t))
        val bought = bench.withPlayer { it.copy(furniture = it.furniture.copy(box = mapOf(TABLE to 1))) }
        assertEquals(before + 800L * t.assetResalePercent / 100, bought.netWorth(SOLO_PLAYER_ID))
    }

    @Test
    fun aTradesPlayerRepairsToolsAtTheWorkbench() {
        val worn = bench().withPlayer {
            it.copy(clock = Clock.at(20, 0), tools = it.tools + (Tool.WATERING_CAN to HeldTool(condition = 40)))
        }
        assertEquals(40L, worn.repairPrice(Tool.WATERING_CAN, HeldTool(condition = 40)))
        assertEquals(20L, worn.workbenchRepairPrice(Tool.WATERING_CAN, HeldTool(condition = 40)))
        // The Hardware Store is shut at 20:00; the workbench isn't.
        assertEquals(Rejection.HardwareStoreClosed, worn.refused(Action.RepairTool(Tool.WATERING_CAN)))
        val fixed = worn.act(Action.RepairTool(Tool.WATERING_CAN, atWorkbench = true)).player
        assertEquals(HeldTool.MAX_CONDITION, fixed.tool(Tool.WATERING_CAN).condition)
        assertEquals(worn.player.cash - 20, fixed.cash)
        assertEquals(-20L, fixed.flowsToday[MoneyFlow.REPAIRS])
        assertEquals(Clock.at(20, 30), fixed.clock)
        assertEquals(worn.player.stamina, fixed.stamina)
        assertEquals(worn.player.xp(Skill.TRADES) + 20, fixed.xp(Skill.TRADES))

        val action = Action.RepairTool(Tool.WATERING_CAN, atWorkbench = true)
        assertEquals(Rejection.NoWorkbench, bench(inBox = true).refused(action))
        assertEquals(Rejection.NotCertified, worn.withPlayer { it.copy(trades = null) }.refused(action))
        assertEquals(Rejection.NothingToRepair(Tool.WATERING_CAN), bench().refused(action))
    }

    @Test
    fun tradesSurviveASave() {
        val played = bench(level = 3, bars = 1).act(Action.BuildFurniture(CHEST))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        val enrolled = farmer().act(Action.EnrolCourse)
        assertEquals(DecodeResult.Ok(enrolled, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(enrolled)))
    }

    @Test
    fun aVersion80SaveHasNobodyEnrolledNothingBuiltAndTheWorkbenchForSale() {
        assertEquals(90, SaveCodec.CURRENT_VERSION)
        val played = farmer().act(Action.Sleep)
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").let { it as JsonArray }.map { p ->
                val furniture = p.jsonObject.getValue("furniture").jsonObject - "built"
                JsonObject(p.jsonObject - "trades" + ("furniture" to JsonObject(furniture)))
            },
        )
        val tunables = state.getValue("tunables").jsonObject
        val furniture = tunables.getValue("furniture").jsonObject
        val prices = JsonObject(furniture.getValue("prices").jsonObject - WORKBENCH.name)
        val oldTunables = JsonObject(
            tunables + ("furniture" to JsonObject(furniture - "trades" + ("prices" to prices))),
        )
        val old = JsonObject(
            mapOf(
                "version" to JsonPrimitive(80),
                "state" to JsonObject(state + ("players" to players) + ("tunables" to oldTunables)),
            ),
        ).toString()
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(80, result.fromVersion)
        assertEquals(played, result.state)
        assertNull(result.state.player.trades)
        assertEquals(emptyMap(), result.state.player.furniture.built)
        assertEquals(TradesTunables(), result.state.tunables.furniture.trades)
        assertEquals(2_500L, result.state.tunables.furniture.prices[WORKBENCH])
        // A saved price of a kind stays as it was.
        val custom = JsonObject(prices + (CHAIR.name to JsonPrimitive(350)))
        val customTunables =
            JsonObject(tunables + ("furniture" to JsonObject(furniture - "trades" + ("prices" to custom))))
        val customOld = JsonObject(
            mapOf(
                "version" to JsonPrimitive(80),
                "state" to JsonObject(state + ("players" to players) + ("tunables" to customTunables)),
            ),
        ).toString()
        val prices2 = assertIs<DecodeResult.Ok>(SaveCodec.decode(customOld)).state.tunables.furniture.prices
        assertEquals(350L, prices2[CHAIR])
        assertEquals(2_500L, prices2[WORKBENCH])
    }

    @Test
    fun theTradesNumbersAreTheTicket() {
        val tr = t.furniture.trades
        assertEquals(
            listOf(1_500L, 40L, 15L, 20L),
            listOf(tr.coursePesos, tr.classXp, tr.buildXpPerLumber, tr.workbenchRepairXp),
        )
        assertEquals(
            listOf(2, 3, 30, 120, 5, 14, 10, 60, 50, 30),
            listOf(
                tr.courseLaborLevel,
                tr.classes,
                tr.classLateMinutes,
                tr.classMinutes,
                tr.classStamina,
                tr.courseDays,
                tr.buildStamina,
                tr.sellPercent,
                tr.workbenchRepairPercent,
                tr.workbenchRepairMinutes,
            ),
        )
        assertEquals(Clock.at(18, 0), tr.classStart)
        assertEquals(
            listOf(FurnitureKind.CHAIR, FurnitureKind.PET_BED, TABLE, FurnitureKind.CHILD_BED, CHEST, WARDROBE),
            tr.builds.keys.toList(),
        )
    }
}
