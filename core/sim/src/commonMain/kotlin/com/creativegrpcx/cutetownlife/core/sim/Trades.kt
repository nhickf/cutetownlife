package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * What one piece of furniture built at a workbench takes (CTL-1017, design doc Trades): [lumber] and [ironBars] (oldest
 * first), [minutes] at the bench and Trades [level].
 */
@Serializable
data class BuildSpec(val lumber: Long, val ironBars: Long, val minutes: Int, val level: Int)

/**
 * The Trades numbers (CTL-1017, design doc Trades, Jobs, Tool wear). Nested in [FurnitureTunables.trades] (no
 * [Tunables] constructor slot is left).
 */
@Serializable
data class TradesTunables(
    /** The materials the Hardware Store sells ([Action.BuyMaterial]), at their catalog price after inflation. */
    val materials: List<String> = listOf(ItemIds.LUMBER, ItemIds.SPARE_PARTS),
    /** The Trades course's fee before inflation ([Action.EnrolCourse], [MoneyFlow.COURSES]). */
    val coursePesos: Long = 1_500,
    /** The Labor level the course needs. */
    val courseLaborLevel: Int = 2,
    /** Classes to certification, one a day. */
    val classes: Int = 3,
    /** When the evening class starts at the Village Hall. */
    val classStart: Clock = Clock.at(18, 0),
    /** How late a player may come in: from [classStart] up to (not at) this many minutes after it. */
    val classLateMinutes: Int = 30,
    /** A class's length. */
    val classMinutes: Int = 120,
    /** A class's stamina. */
    val classStamina: Int = 5,
    /** Trades XP a class gives (plain: Trades is no role's core skill). */
    val classXp: Long = 40,
    /** Days the course runs from enrolling (the day of enrolling counts as the first); then it lapses unfinished. */
    val courseDays: Int = 14,
    /** What each kind takes to build ([Action.BuildFurniture]); a kind not here isn't built. */
    val builds: Map<FurnitureKind, BuildSpec> = DEFAULT_BUILDS,
    /** A build's stamina. */
    val buildStamina: Int = 10,
    /** Trades XP a lumber used in a build gives (iron bars give none). */
    val buildXpPerLumber: Long = 15,
    /** What the Hardware Store pays for a piece ([Action.SellFurniture]), and what a built piece counts in net worth. */
    val sellPercent: Int = 60,
    /** A tool repaired at the workbench costs this share of the Hardware Store's repair price. */
    val workbenchRepairPercent: Int = 50,
    /** Trades XP a workbench tool repair gives. */
    val workbenchRepairXp: Long = 20,
    /** A workbench tool repair's minutes (no stamina). */
    val workbenchRepairMinutes: Int = 30,
) {
    companion object {
        /** The ticket's builds: chair, pet bed, table, child's bed, chest and wardrobe. */
        val DEFAULT_BUILDS: Map<FurnitureKind, BuildSpec> = mapOf(
            FurnitureKind.CHAIR to BuildSpec(lumber = 2, ironBars = 0, minutes = 60, level = 1),
            FurnitureKind.PET_BED to BuildSpec(lumber = 2, ironBars = 0, minutes = 60, level = 1),
            FurnitureKind.TABLE to BuildSpec(lumber = 4, ironBars = 0, minutes = 90, level = 2),
            FurnitureKind.CHILD_BED to BuildSpec(lumber = 6, ironBars = 0, minutes = 120, level = 3),
            FurnitureKind.CHEST to BuildSpec(lumber = 5, ironBars = 1, minutes = 120, level = 3),
            FurnitureKind.WARDROBE to BuildSpec(lumber = 8, ironBars = 0, minutes = 150, level = 4),
        )
    }
}

/**
 * A player's Trades course (CTL-1017): enrolled on [enrolledOn] ([GameDate.day]), [classesDone] of
 * [TradesTunables.classes], the last on [lastClassOn]; [certifiedOn] the day of the last class (null until then). A
 * certified player keeps it for good; an unfinished course lapses ([coursesLapsed]).
 */
@Serializable
data class TradesCourse(
    val enrolledOn: Int,
    val classesDone: Int = 0,
    val lastClassOn: Int? = null,
    val certifiedOn: Int? = null,
)

private val Tunables.trades: TradesTunables get() = furniture.trades

/** True once [Player] finished the Trades course (CTL-1017). */
val Player.isTradesCertified: Boolean get() = trades?.certifiedOn != null

/** True while [Player] is on the Trades course and not yet certified. */
val Player.isTradesEnrolled: Boolean get() = trades != null && trades.certifiedOn == null

/** True when [Player] has a workbench placed in the house (one in the box doesn't count). */
fun Player.hasWorkbench(): Boolean = furniture.placed.any { it.kind == FurnitureKind.WORKBENCH }

/** One unit of the material [itemId] at the Hardware Store today: its catalog price after inflation. */
fun GameState.materialPrice(itemId: String): Long = inflated(Catalog.item(itemId).basePrice.toLong())

/**
 * Why [Action.BuyMaterial] of [amount] [itemId] would be refused for [player] now, or null when it goes through (the
 * clock is [spend]'s: [Rejection.TooLate]). In order: [Rejection.NotOnMenu], [Rejection.InvalidQuantity],
 * [Rejection.HardwareStoreClosed], [Rejection.NotEnoughCash].
 */
fun GameState.materialRefusal(player: Player, itemId: String, amount: Long): Rejection? = when {
    itemId !in tunables.trades.materials -> Rejection.NotOnMenu(itemId)

    amount < 1 -> Rejection.InvalidQuantity(amount)

    !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed

    player.cash < materialPrice(itemId) * amount ->
        Rejection.NotEnoughCash(needed = materialPrice(itemId) * amount, available = player.cash)

    else -> null
}

/** [Action.BuyMaterial]: an errand at the Hardware Store, the price after inflation, [MoneyFlow.MATERIALS] (a sink). */
internal fun GameState.buyMaterial(actor: String, itemId: String, amount: Long): Outcome {
    materialRefusal(player(actor), itemId, amount)?.let { return reject(it) }
    val price = materialPrice(itemId) * amount
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, inventory = it.inventory.add(itemId, amount, date))
            .flow(MoneyFlow.MATERIALS, -price)
    }
}

/** The Trades course's fee today: [TradesTunables.coursePesos] after inflation. */
fun GameState.coursePrice(): Long = inflated(tunables.trades.coursePesos)

/**
 * Why [player] can't enrol on the Trades course now, or null when they can. In order: [Rejection.NotHere] at the
 * quarry, [Rejection.HallClosed], [Rejection.SkillTooLow] (Labor), [Rejection.AlreadyEnrolled],
 * [Rejection.AlreadyCertified], [Rejection.NotEnoughCash].
 */
fun GameState.enrolRefusal(player: Player): Rejection? {
    val g = tunables.government
    val t = tunables.trades
    val price = coursePrice()
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        player.level(Skill.LABOR) < t.courseLaborLevel -> Rejection.SkillTooLow(Skill.LABOR, t.courseLaborLevel)
        player.isTradesEnrolled -> Rejection.AlreadyEnrolled
        player.isTradesCertified -> Rejection.AlreadyCertified
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/**
 * [Action.EnrolCourse]: an errand at the Village Hall; the fee after inflation now ([MoneyFlow.COURSES], a sink and a
 * want), a new [TradesCourse] from today. Classes from an earlier, lapsed course stay as XP but don't count.
 */
internal fun GameState.enrolCourse(actor: String): Outcome {
    enrolRefusal(player(actor))?.let { return reject(it) }
    val price = coursePrice()
    val today = date.day
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, trades = TradesCourse(enrolledOn = today)).flow(MoneyFlow.COURSES, -price)
    }
}

/** True while a class lets players in at [clock]: from [TradesTunables.classStart], before the late minutes are up. */
fun Tunables.classOpenAt(clock: Clock): Boolean =
    clock.minutes - furniture.trades.classStart.minutes in 0 until furniture.trades.classLateMinutes

/**
 * Why [player] can't attend a class now, or null when they can. In order: [Rejection.NotHere] at the quarry,
 * [Rejection.NotEnrolled], [Rejection.AlreadyCertified], [Rejection.ClassToday] (one a day), [Rejection.NoClassNow]
 * (the next class: today's start before it, else tomorrow's), [Rejection.TooTired], [Rejection.TooLate].
 */
fun GameState.classRefusal(player: Player): Rejection? {
    val t = tunables.trades
    val course = player.trades
    val stamina = tunables.boostedStamina(player, t.classStamina)
    val endsAt = player.clock.minutes + t.classMinutes
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)

        course == null -> Rejection.NotEnrolled

        course.certifiedOn != null -> Rejection.AlreadyCertified

        course.lastClassOn == date.day -> Rejection.ClassToday

        !tunables.classOpenAt(
            player.clock,
        ) -> Rejection.NoClassNow(t.classStart, tomorrow = player.clock > t.classStart)

        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)

        endsAt > Clock.DAY_LENGTH -> Rejection.TooLate(endsAt)

        else -> null
    }
}

/**
 * [Action.AttendClass]: an evening class at the Village Hall ([classRefusal]): [TradesTunables.classMinutes],
 * [TradesTunables.classStamina] and [TradesTunables.classXp] Trades XP (plain). The last class certifies the player.
 */
internal fun GameState.attendClass(actor: String): Outcome {
    classRefusal(player(actor))?.let { return reject(it) }
    val t = tunables.trades
    val today = date.day
    return spend(Cost(t.classMinutes, t.classStamina), actor) {
        val course = it.trades!!
        val done = course.classesDone + 1
        val now = course.copy(
            classesDone = done,
            lastClassOn = today,
            certifiedOn = if (done >= t.classes) today else null,
        )
        it.copy(trades = now).gainPlainXp(Skill.TRADES, t.classXp)
    }
}

/**
 * The night: each unfinished course whose last day ([TradesCourse.enrolledOn] + [TradesTunables.courseDays] − 1) is
 * [night] or earlier lapses ([Player.trades] null; the classes stay as XP). The state and the players whose course
 * lapsed ([NoticeKind.COURSE_LAPSED]).
 */
internal fun GameState.coursesLapsed(night: GameDate): Pair<GameState, List<String>> {
    val days = tunables.trades.courseDays
    val lapsed = players.filter { p -> p.isTradesEnrolled && night.day >= p.trades!!.enrolledOn + days - 1 }
        .map { it.id }
    if (lapsed.isEmpty()) return this to emptyList()
    return copy(players = players.map { if (it.id in lapsed) it.copy(trades = null) else it }) to lapsed
}

/**
 * Why [Action.BuildFurniture] of [kind] would be refused for [player] now, or null when it goes through. In order:
 * [Rejection.NotOnMenu] (no [BuildSpec]), [Rejection.NoWorkbench], [Rejection.NotCertified], [Rejection.SkillTooLow]
 * (Trades), [Rejection.NotEnoughGoods] (lumber, then iron bars), [Rejection.TooTired], [Rejection.TooLate].
 */
fun Tunables.buildRefusal(player: Player, kind: FurnitureKind): Rejection? {
    val t = furniture.trades
    val spec = t.builds[kind] ?: return Rejection.NotOnMenu(kind.name)
    val lumber = player.inventory.count(ItemIds.LUMBER)
    val bars = player.inventory.count(ItemIds.IRON_BAR)
    val stamina = boostedStamina(player, t.buildStamina)
    val endsAt = player.clock.minutes + spec.minutes
    return when {
        !player.hasWorkbench() -> Rejection.NoWorkbench
        !player.isTradesCertified -> Rejection.NotCertified
        player.level(Skill.TRADES) < spec.level -> Rejection.SkillTooLow(Skill.TRADES, spec.level)
        lumber < spec.lumber -> Rejection.NotEnoughGoods(ItemIds.LUMBER, lumber)
        bars < spec.ironBars -> Rejection.NotEnoughGoods(ItemIds.IRON_BAR, bars)
        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)
        endsAt > Clock.DAY_LENGTH -> Rejection.TooLate(endsAt)
        else -> null
    }
}

/**
 * [Action.BuildFurniture]: one [kind] at the placed workbench ([buildRefusal]): its lumber and iron bars taken oldest
 * first, [BuildSpec.minutes] and [TradesTunables.buildStamina], [TradesTunables.buildXpPerLumber] Trades XP a lumber
 * (plain); the piece into the furniture box and counted in [Furnishings.built].
 */
internal fun GameState.buildFurniture(actor: String, kind: FurnitureKind): Outcome {
    tunables.buildRefusal(player(actor), kind)?.let { return reject(it) }
    val t = tunables.trades
    val spec = t.builds.getValue(kind)
    return spend(Cost(spec.minutes, t.buildStamina), actor) {
        var bag = it.inventory.take(ItemIds.LUMBER, spec.lumber).first
        if (spec.ironBars > 0) bag = bag.take(ItemIds.IRON_BAR, spec.ironBars).first
        val f = it.furniture
        val furniture = f.copy(
            box = f.box + (kind to (f.box[kind] ?: 0) + 1),
            built = f.built + (kind to (f.built[kind] ?: 0) + 1),
        )
        it.copy(inventory = bag, furniture = furniture).gainPlainXp(Skill.TRADES, t.buildXpPerLumber * spec.lumber)
    }
}

/** What the Hardware Store pays for one [kind] today: [TradesTunables.sellPercent] of its price after inflation. */
fun GameState.furnitureSellPrice(kind: FurnitureKind): Long? =
    furniturePrice(kind)?.let { roundDiv(it * tunables.trades.sellPercent, 100) }

/**
 * Why [Action.SellFurniture] of [kind] would be refused for [player] now, or null when it goes through. In order:
 * [Rejection.CantSell] (the bed, a crib, a frame, a kind without a price, or the last chest), [Rejection.NotInBox],
 * [Rejection.HardwareStoreClosed].
 */
fun GameState.sellFurnitureRefusal(player: Player, kind: FurnitureKind): Rejection? = when {
    kind == FurnitureKind.BED || kind == FurnitureKind.CRIB || kind.onWall || furnitureSellPrice(kind) == null ->
        Rejection.CantSell(kind)

    kind == FurnitureKind.CHEST && player.furniture.owned(kind) <= 1 -> Rejection.CantSell(kind)

    (player.furniture.box[kind] ?: 0) < 1 -> Rejection.NotInBox(kind)

    !tunables.hardwareStoreOpen(player.clock) -> Rejection.HardwareStoreClosed

    else -> null
}

/**
 * [Action.SellFurniture]: one [kind] from the box to the Hardware Store ([sellFurnitureRefusal]), an errand,
 * [furnitureSellPrice] ([MoneyFlow.SHOP_SALES], a faucet). A built piece goes first: [Furnishings.built] drops by one
 * while it counts any.
 */
internal fun GameState.sellFurniture(actor: String, kind: FurnitureKind): Outcome {
    sellFurnitureRefusal(player(actor), kind)?.let { return reject(it) }
    val price = furnitureSellPrice(kind)!!
    return spend(tunables.errandCost, actor) {
        val f = it.furniture
        val inBox = f.box.getValue(kind)
        val built = f.built[kind] ?: 0
        val furniture = f.copy(
            box = if (inBox == 1) f.box - kind else f.box + (kind to inBox - 1),
            built = when {
                built <= 0 -> f.built
                built == 1 -> f.built - kind
                else -> f.built + (kind to built - 1)
            },
        )
        it.copy(cash = it.cash + price, furniture = furniture).flow(MoneyFlow.SHOP_SALES, price)
    }
}

/** Repairing [tool] as [held] at the workbench today: [TradesTunables.workbenchRepairPercent] of [repairPrice]. */
fun GameState.workbenchRepairPrice(tool: Tool, held: HeldTool): Long =
    roundDiv(repairPrice(tool, held) * tunables.trades.workbenchRepairPercent, 100)

/**
 * [Action.RepairTool] at the workbench (CTL-1017): [Rejection.NoWorkbench], [Rejection.NotCertified], then the Hardware
 * Store's own checks but its hours ([Rejection.NoRod], [Rejection.NothingToRepair], [Rejection.NotEnoughCash]);
 * [workbenchRepairPrice] ([MoneyFlow.REPAIRS]), [TradesTunables.workbenchRepairMinutes], no stamina,
 * [TradesTunables.workbenchRepairXp] Trades XP (plain); the tool back to 100.
 */
internal fun GameState.repairToolAtWorkbench(actor: String, tool: Tool): Outcome {
    val player = player(actor)
    val held = player.tool(tool)
    val price = workbenchRepairPrice(tool, held)
    val t = tunables.trades
    return when {
        !player.hasWorkbench() -> reject(Rejection.NoWorkbench)

        !player.isTradesCertified -> reject(Rejection.NotCertified)

        tool == Tool.ROD && !player.holdsRod -> reject(Rejection.NoRod)

        held.condition >= HeldTool.MAX_CONDITION -> reject(Rejection.NothingToRepair(tool))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(Cost(t.workbenchRepairMinutes, 0), actor) {
            it.copy(cash = it.cash - price, tools = it.tools + (tool to held.copy(condition = HeldTool.MAX_CONDITION)))
                .flow(MoneyFlow.REPAIRS, -price)
                .gainPlainXp(Skill.TRADES, t.workbenchRepairXp)
        }
    }
}
