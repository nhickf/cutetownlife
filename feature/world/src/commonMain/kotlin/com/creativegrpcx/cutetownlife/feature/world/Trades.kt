package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.BuildSpec
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.buildRefusal
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.classOpenAt
import com.creativegrpcx.cutetownlife.core.sim.classRefusal
import com.creativegrpcx.cutetownlife.core.sim.coursePrice
import com.creativegrpcx.cutetownlife.core.sim.enrolRefusal
import com.creativegrpcx.cutetownlife.core.sim.holdsRod
import com.creativegrpcx.cutetownlife.core.sim.isTradesCertified
import com.creativegrpcx.cutetownlife.core.sim.isTradesEnrolled
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.workbenchRepairPrice
import com.creativegrpcx.cutetownlife.core.ui.NOT_CERTIFIED_LINE
import com.creativegrpcx.cutetownlife.core.ui.NO_TOOLS_TO_REPAIR
import com.creativegrpcx.cutetownlife.core.ui.REPAIR_TOOLS_HEADING
import com.creativegrpcx.cutetownlife.core.ui.TRADES_COURSE_BUTTON
import com.creativegrpcx.cutetownlife.core.ui.WORKBENCH_TITLE
import com.creativegrpcx.cutetownlife.core.ui.buildButton
import com.creativegrpcx.cutetownlife.core.ui.buildCostLine
import com.creativegrpcx.cutetownlife.core.ui.classesLine
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.enrolButton
import com.creativegrpcx.cutetownlife.core.ui.finishByLine
import com.creativegrpcx.cutetownlife.core.ui.haveLine
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.tradesClassToday
import com.creativegrpcx.cutetownlife.core.ui.tradesCourseIntro
import com.creativegrpcx.cutetownlife.core.ui.tradesLevelLine
import com.creativegrpcx.cutetownlife.core.ui.workbenchHeader
import com.creativegrpcx.cutetownlife.core.ui.workbenchRepairLine

/*
 * The Trades course, the evening class and the workbench on screen (CTL-1019): the course card at the chief desk, the
 * class verb there from 18:00, the workbench's Build verb and sheet, the Hardware Store's materials (Shops.kt) and
 * its sell rows (Furniture.kt). The rules are core:sim's (Trades.kt, CTL-1017), the words core:ui's (TradesTexts.kt).
 */

/** The picture of lumber on the Hardware Store's Tools tab (a pack stand-in until the pack has a plank). */
internal const val LUMBER_SPRITE = "interior/chair-wood"

/** The picture of spare parts. */
internal const val SPARE_PARTS_SPRITE = "Icon/Repair"

/** The sprite of a material row. */
internal fun materialSprite(itemId: String): String = if (itemId ==
    ItemIds.LUMBER
) {
    LUMBER_SPRITE
} else {
    SPARE_PARTS_SPRITE
}

/**
 * The Trades course card (CTL-1019): the [title], its [lines] (the intro, or while [enrolled] the classes done and
 * the last day), **Enrol · ₱1,500** ([enrolButton], null while enrolled) Disabled with [blocked] (the engine's refusal
 * in words), and **Close**.
 */
data class TradesCourseUi(
    val title: String,
    val lines: List<String>,
    val enrolButton: String?,
    val blocked: String?,
    val enrolled: Boolean,
)

/** [player]'s Trades course card, from the engine's price and [enrolRefusal]. */
internal fun GameState.tradesCourseUi(player: Player): TradesCourseUi {
    val t = tunables.furniture.trades
    val course = player.trades
    if (course != null && player.isTradesEnrolled) {
        val nextToday =
            course.lastClassOn != date.day && player.clock.minutes < t.classStart.minutes + t.classLateMinutes
        return TradesCourseUi(
            title = TRADES_COURSE_BUTTON,
            lines = listOf(
                classesLine(course.classesDone, t.classes, nextToday, t.classStart.hour),
                finishByLine(GameDate(course.enrolledOn + t.courseDays - 1).dayLabel),
            ),
            enrolButton = null,
            blocked = null,
            enrolled = true,
        )
    }
    val price = coursePrice()
    val end = Clock(minOf(t.classStart.minutes + t.classMinutes, Clock.DAY_LENGTH))
    return TradesCourseUi(
        title = TRADES_COURSE_BUTTON,
        lines = tradesCourseIntro(price, t.classes, t.classStart.hour, end.hour, t.courseDays, t.courseLaborLevel),
        enrolButton = enrolButton(price),
        blocked = enrolRefusal(player)?.message(),
        enrolled = false,
    )
}

/** True when [player] has a class left today: enrolled, none attended, the late minutes not up yet. */
internal fun GameState.classLeftToday(player: Player): Boolean {
    val t = tunables.furniture.trades
    val course = player.trades ?: return false
    return player.isTradesEnrolled && course.lastClassOn != date.day &&
        player.clock.minutes < t.classStart.minutes + t.classLateMinutes
}

/** Today in the village: "Trades class at 18:00" on a day with a class left (CTL-1019). */
internal fun GameState.tradesClassLine(player: Player): String? =
    if (classLeftToday(player)) tradesClassToday(tunables.furniture.trades.classStart.hour) else null

/**
 * The context button at the chief desk from 18:00 to 18:30 while enrolled with no class today (CTL-1019): **Class**
 * (2 h), Disabled with [classRefusal]'s reason; null outside the window (the desk's own Permits then).
 */
internal fun GameState.classVerb(player: Player): InReach? {
    val t = tunables.furniture.trades
    val course = player.trades ?: return null
    if (!player.isTradesEnrolled || course.lastClassOn == date.day || !tunables.classOpenAt(player.clock)) return null
    val blocked = when (val refusal = classRefusal(player)) {
        null -> null
        is Rejection.TooTired -> Blocked("Too tired", refusal.message())
        is Rejection.TooLate -> Blocked("Too late", refusal.message())
        else -> Blocked("Closed", refusal.message())
    }
    return InReach(Verb.Class, blocked = blocked, cost = "${t.classMinutes / 60} h · ${t.classStamina} stamina")
}

/** The context button at your placed workbench: Build, Disabled "Not certified" before the course (CTL-1019). */
internal fun GameState.buildVerb(player: Player): InReach =
    InReach(Verb.Build, blocked = Blocked("Not certified", NOT_CERTIFIED_LINE).takeIf { !player.isTradesCertified })

/** One have / need line of a [WorkbenchRow]: "Lumber 3 / 2", red when [enough] is false. */
data class HaveLine(val text: String, val enough: Boolean)

/**
 * One piece the workbench builds: the [kind]'s [sprite] and [name], what it takes ([costLine], [lines] held / needed),
 * the [button] ("Build · 1 h") Disabled unless [canBuild] with [why] in words; a [locked] row (Trades below its level)
 * is dimmed and says [lockLine] ("Trades 3") with no button.
 */
data class WorkbenchRow(
    val kind: FurnitureKind,
    val sprite: String,
    val name: String,
    val costLine: String,
    val lines: List<HaveLine>,
    val locked: Boolean,
    val lockLine: String?,
    val button: String,
    val canBuild: Boolean,
    val why: String?,
)

/** A worn tool the workbench repairs: its [name], the [line] ("Condition 40% · ₱75 · 30 min"), **Repair** and [why] not. */
data class RepairRow(val tool: Tool, val name: String, val line: String, val canRepair: Boolean, val why: String?)

/**
 * The Workbench sheet (CTL-1019): the [title], the [header] ("Trades 2 · next piece at 3"), a [WorkbenchRow] a
 * BuildSpec (lowest level first), then the [repairHeading] section: a [RepairRow] a worn tool, or [noRepairs].
 */
data class WorkbenchUi(
    val title: String,
    val header: String,
    val rows: List<WorkbenchRow>,
    val repairHeading: String,
    val repairs: List<RepairRow>,
    val noRepairs: String?,
)

/** [player]'s workbench sheet: the rows from the Trades numbers, each button's reason from [buildRefusal]. */
internal fun GameState.workbenchUi(player: Player): WorkbenchUi {
    val t = tunables.furniture.trades
    val level = player.level(Skill.TRADES)
    val specs: List<Pair<FurnitureKind, BuildSpec>> = t.builds.entries.map { it.key to it.value }
        .sortedWith(compareBy({ it.second.level }, { it.second.lumber }))
    val next = specs.map { it.second.level }.filter { it > level }.minOrNull()
    val lumber = player.inventory.count(ItemIds.LUMBER)
    val bars = player.inventory.count(ItemIds.IRON_BAR)
    val rows = specs.map { (kind, spec) ->
        val locked = level < spec.level
        val refusal = tunables.buildRefusal(player, kind)
        WorkbenchRow(
            kind = kind,
            sprite = kind.sprite,
            name = kind.label,
            costLine = buildCostLine(spec.lumber, spec.ironBars, spec.minutes, t.buildStamina),
            lines = listOf(HaveLine(haveLine(itemName(ItemIds.LUMBER), lumber, spec.lumber), lumber >= spec.lumber)) +
                listOfNotNull(
                    HaveLine(haveLine(itemName(ItemIds.IRON_BAR), bars, spec.ironBars), bars >= spec.ironBars)
                        .takeIf { spec.ironBars > 0 },
                ),
            locked = locked,
            lockLine = tradesLevelLine(spec.level).takeIf { locked },
            button = buildButton(spec.minutes),
            canBuild = refusal == null,
            why = refusal?.message().takeIf { !locked },
        )
    }
    val repairs = (listOf(Tool.HOE, Tool.WATERING_CAN) + listOfNotNull(Tool.ROD.takeIf { player.holdsRod }))
        .mapNotNull { tool -> player.tool(tool).takeIf { it.condition < HeldTool.MAX_CONDITION }?.let { tool to it } }
        .map { (tool, held) ->
            val price = workbenchRepairPrice(tool, held)
            val short = price > player.cash
            RepairRow(
                tool = tool,
                name = tool.label().replaceFirstChar { it.uppercase() },
                line = workbenchRepairLine(held.condition, price, t.workbenchRepairMinutes),
                canRepair = !short,
                why = Rejection.NotEnoughCash(needed = price, available = player.cash).message().takeIf { short },
            )
        }
    return WorkbenchUi(
        title = WORKBENCH_TITLE,
        header = workbenchHeader(level, next),
        rows = rows,
        repairHeading = REPAIR_TOOLS_HEADING,
        repairs = repairs,
        noRepairs = NO_TOOLS_TO_REPAIR.takeIf { repairs.isEmpty() },
    )
}

/** The short word on a Disabled store button for [refusal] (the long one is the toast): "Closed", "Need ₱N more". */
internal fun Rejection.shortWhy(): String = when (this) {
    is Rejection.HardwareStoreClosed -> "Closed"
    is Rejection.NotEnoughCash -> "Need ${pesos(needed - available)} more"
    is Rejection.TooLate -> "Too late"
    is Rejection.NotInBox -> "Not in box"
    is Rejection.CantSell -> "Not bought"
    else -> message()
}
