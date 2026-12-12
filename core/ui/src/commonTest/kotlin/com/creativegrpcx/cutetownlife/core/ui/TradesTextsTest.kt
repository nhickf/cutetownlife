package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-1019: the Trades words and the Trades skill lines. */
class TradesTextsTest {
    @Test
    fun theShop() {
        assertEquals("₱60 a piece", materialPriceLine(60))
        assertEquals("Buy · ₱120", buyMaterialButton(120))
        assertEquals("Bought 3 lumber for ₱180.", boughtMaterialToast(3, "Lumber", 180))
        assertEquals("Sell · ₱480", sellFurnitureButton(480))
        assertEquals("Sold a table for ₱480.", soldFurnitureToast("Table", 480))
        assertEquals("Sold an armchair for ₱480.", soldFurnitureToast("Armchair", 480))
    }

    @Test
    fun theCourse() {
        assertEquals(
            listOf(
                "Learn a trade. ₱1,500, then three evening classes at the Hall,",
                "18:00 to 20:00, within 14 days. Needs Labor 2.",
            ),
            tradesCourseIntro(1_500, 3, 18, 20, 14, 2),
        )
        assertEquals("Enrol · ₱1,500", enrolButton(1_500))
        assertEquals("Classes 1 of 3 · next: today 18:00", classesLine(1, 3, nextToday = true, startHour = 18))
        assertEquals("Classes 1 of 3 · next: tomorrow 18:00", classesLine(1, 3, nextToday = false, startHour = 18))
        assertEquals("Class done · +40 Trades XP", classDoneToast(40))
        assertEquals("Trades class at 18:00", tradesClassToday(18))
    }

    @Test
    fun theWorkbench() {
        assertEquals("Trades 2 · next piece at 3", workbenchHeader(2, 3))
        assertEquals("Trades 4", workbenchHeader(4, null))
        assertEquals("2 lumber · 60 min · 10 stamina", buildCostLine(2, 0, 60, 10))
        assertEquals("5 lumber + 1 iron bar · 120 min · 10 stamina", buildCostLine(5, 1, 120, 10))
        assertEquals("Lumber 3 / 2", haveLine("Lumber", 3, 2))
        assertEquals("Build · 1 h", buildButton(60))
        assertEquals("Build · 1.5 h", buildButton(90))
        assertEquals("Built a table · +60 Trades XP. It's in your furniture box.", builtToast("Table", 60))
    }

    @Test
    fun repairRequests() {
        assertEquals("Fix Rosa's water pump", repairTitle("rosa", "water_pump"))
        assertEquals("Fix Pilar's radio", repairTitle("pilar", "radio"))
        assertEquals("Mend Mel's roof gutter", repairTitle("mel", "roof_gutter"))
        assertEquals("1 h · 10 stamina · 1 spare part · Trades 2", repairCostLine(60, 10, 2))
        assertEquals(
            "At the plaza · 1 h · 10 stamina · 1 spare part · Trades 2",
            repairLine("Plaza", repairCostLine(60, 10, 2)),
        )
        assertEquals("Request done: Rosa paid ₱520 · +30 Trades XP", repairDoneToast("rosa", 520, 30))
        assertEquals("This repair needs Trades 3.", repairLevelLine(3))
    }

    @Test
    fun everyLineFits() {
        val lines = tradesCourseIntro(99_999, 3, 18, 20, 14, 2) + listOf(
            NOT_CERTIFIED_LINE, NO_WORKBENCH_LINE, NOT_ENROLLED_LINE, CLASS_TODAY_LINE,
            builtToast("Child's bed", 90), finishByLine("Typhoon 28, year 10"), courseUnlock(2),
            workbenchRepairLine(40, 9_999, 30), benchRepairedToast("Watering can", 20),
            buildUnlock(listOf("Child's bed", "Chest")), repairUnlock(listOf("Radio", "Electric fan", "Door hinge")),
            NEEDS_TRADES_COURSE, NEEDS_SPARE_PART, NEEDS_SPARE_PART_LINE, repairLevelLine(3),
            repairDoneToast("pilar", 9_990, 30),
        ) + listOf("Hardware Store", "Fishing dock", "Cooperative").map { repairLine(it, repairCostLine(90, 10, 3)) } +
            listOf("radio", "electric_fan", "door_hinge", "water_pump", "roof_gutter", "wiring").map {
                repairTitle("pilar", it)
            }
        (lines + CERTIFIED_TOAST.lines()).forEach { assertTrue(it.length <= TRADES_MAX_LINE, "too long: $it") }
    }

    @Test
    fun playerMechanicWordsFit() {
        val kinds = VehicleKind.entries
        assertEquals("Fix Mara's tricycle", playerRepairTitle("Mara", VehicleKind.TRICYCLE))
        assertEquals("Ask a player · ₱250", askPlayerButton(250))
        assertEquals("Fixed Mara's tricycle: +₱250.", playerRepairDoneToast("Mara", VehicleKind.TRICYCLE, 250))
        assertEquals("Fix a player's tricycle", repairTitle("p9", "vehicle:TRICYCLE"))
        assertEquals("Tricycle", repairThingName("vehicle:TRICYCLE"))
        // REQUEST_EXPIRED goes to the taker (the mechanic): worded for them, not as the owner's vehicle.
        val expired = "The tricycle repair at the jeep stop ran out of days."
        assertEquals(expired, mechanicAskExpired(VehicleKind.TRICYCLE))
        assertEquals(
            expired,
            Notice(7, NoticeFrom.VILLAGE_HALL, NoticeKind.REQUEST_EXPIRED, listOf("p1", "vehicle:TRICYCLE", "stop"))
                .text(),
        )
        assertTrue("your" !in expired)
        val lines = listOf(ASKED_PLAYER_BUTTON, MECHANIC_ASKED_TOAST) + kinds.flatMap {
            listOf(
                playerRepairTitle("Abcdefghijklmnop", it),
                playerRepairDoneToast("Abcdefghijklmnop", it, 99_990),
                vehicleFixedNotice(it, "Abcdefghijklmnop", 99_990),
                mechanicAskExpired(it),
                askPlayerButton(99_990),
            )
        }
        lines.forEach { assertTrue(it.length <= TRADES_MAX_LINE, "too long: $it") }
    }

    @Test
    fun tradesSkillLinesComeFromTheTunables() {
        val t = Balance.DEFAULT
        val unlocks = t.skillUnlocks(Skill.TRADES)
        assertEquals(1, unlocks.first().level)
        assertEquals("The Trades course at the Village Hall (Labor 2)", unlocks.first().text)
        assertTrue(SkillUnlock(1, "Build a chair and a pet bed") in unlocks)
        assertTrue(SkillUnlock(2, "Build a table") in unlocks)
        assertTrue(SkillUnlock(4, "Build a wardrobe") in unlocks)
        assertTrue(SkillUnlock(1, "Repairs: radio, electric fan and door hinge") in unlocks)
        assertTrue(SkillUnlock(3, "Repairs: wiring") in unlocks)
        assertEquals(
            listOf(
                "An evening class: 40 XP",
                "Building furniture: 15 XP a lumber",
                "A tool repaired at the workbench: 20 XP",
                "A repair request: 30 XP",
            ),
            t.xpSources(Skill.TRADES, core = false),
        )
    }
}
