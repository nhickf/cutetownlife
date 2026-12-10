package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A player's job, which gives a core perk. Players without a role have none. */
@Serializable
enum class Role {
    /** Starts with leased plots; crops grow faster. */
    FARMER,

    /** Runs a market stall (CTL-106). */
    VENDOR,

    /** Keeps chickens and pigs with a coop, a pen and a meat stall; pays less for feed. */
    BUTCHER,

    /** Earns from side-job shifts, which pay more. */
    WORKER,

    /** Fishes from a bamboo rod with a license and the small bangka; rare fish bite more (CTL-701). */
    FISHER,
}

/**
 * One farm plot. A crop's days needed and yield are fixed when it is planted, from the season and the
 * planter's perk, so a save always grows the same way.
 */
@Serializable
sealed interface Plot {
    /** Nothing planted. */
    @Serializable
    @SerialName("empty")
    data object Empty : Plot

    /**
     * A crop on its way: [daysGrown] of [daysNeeded] nights grown, [wateredToday] if it grows tonight.
     * [regrowsLeft] is how many more harvests follow the next one.
     */
    @Serializable
    @SerialName("growing")
    data class Growing(
        val cropId: String,
        val daysGrown: Int,
        val wateredToday: Boolean,
        val daysNeeded: Int,
        val yieldUnits: Long,
        val regrowsLeft: Int,
    ) : Plot

    /**
     * A crop to harvest for [yieldUnits]. With [regrowsLeft] above 0 it grows again: ceil(catalog grow days / 2)
     * watered days from the harvest, same yield.
     */
    @Serializable
    @SerialName("ready")
    data class Ready(val cropId: String, val daysNeeded: Int, val yieldUnits: Long, val regrowsLeft: Int) : Plot
}

/** The nights [crop] needs in [season] for a planter with [role]: off-season first, then the farmer perk. */
fun Tunables.growDays(crop: Item, season: Season, role: Role?): Int {
    val info = checkNotNull(crop.crop) { "${crop.id} is not a crop" }
    var days = bestSeasonDays(crop)
    if (season != info.bestSeason) days = ceilPercent(days, offSeasonGrowPercent)
    if (role == Role.FARMER) days = (days * farmerGrowPercent / 100).coerceAtLeast(1)
    return days
}

/** What one plot of [crop] yields in [season], in whole units (rounded half up). */
fun Tunables.yieldUnits(crop: Item, season: Season): Long {
    val info = checkNotNull(crop.crop) { "${crop.id} is not a crop" }
    val base = cropYieldKg[crop.id] ?: info.yieldKgPerPlot.toLong()
    val percent = if (season == info.bestSeason) 100 else offSeasonYieldPercent
    return roundDiv(base * cropYieldPercent * percent, 10_000)
}

/** The days [crop] needs in its best season: [Tunables.cropGrowDays], or the catalog's for a crop it doesn't list. */
fun Tunables.bestSeasonDays(crop: Item): Int = cropGrowDays[crop.id] ?: checkNotNull(crop.crop).growDays

private fun ceilPercent(value: Int, percent: Int): Int = (value * percent + 99) / 100

internal fun GameState.plant(actor: String, plot: Int, cropId: String): Outcome {
    val player = player(actor)
    val crop = Catalog.crops.firstOrNull { it.id == cropId } ?: return reject(Rejection.NotACrop(cropId))
    val needed = checkNotNull(crop.crop).farmingLevel
    if (player.level(Skill.FARMING) < needed) return reject(Rejection.SkillTooLow(Skill.FARMING, needed))
    val current = player.plots.getOrNull(plot) ?: return reject(Rejection.NoSuchPlot(plot))
    if (current != Plot.Empty) return reject(Rejection.PlotNotEmpty(plot))
    val price = seedPrice(player, cropId)
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    val growing = Plot.Growing(
        cropId = cropId,
        daysGrown = 0,
        wateredToday = weather == Weather.RAIN,
        daysNeeded = tunables.growDays(crop, date.season, player.role),
        yieldUnits = tunables.yieldUnits(crop, date.season),
        regrowsLeft = checkNotNull(crop.crop).regrows,
    )
    return spend(toolCost(player, tunables.plantCost, Tool.HOE), actor) {
        it.copy(cash = it.cash - price).flow(MoneyFlow.FEED_AND_SEED, -price).withPlot(plot, growing)
            .gainXp(tunables, XpAction.PLANT).used(Tool.HOE, tunables)
    }
}

internal fun GameState.water(actor: String, plot: Int): Outcome {
    val current = player(actor).plots.getOrNull(plot) ?: return reject(Rejection.NoSuchPlot(plot))
    if (current !is Plot.Growing) return reject(Rejection.NothingToWater(plot))
    if (current.wateredToday) return reject(Rejection.AlreadyWatered(plot))
    return spend(toolCost(player(actor), tunables.waterCost, Tool.WATERING_CAN), actor) {
        it.withPlot(plot, current.copy(wateredToday = true)).gainXp(tunables, XpAction.WATER)
            .used(Tool.WATERING_CAN, tunables)
    }
}

internal fun GameState.harvest(actor: String, plot: Int): Outcome {
    val current = player(actor).plots.getOrNull(plot) ?: return reject(Rejection.NoSuchPlot(plot))
    if (current !is Plot.Ready) return reject(Rejection.NotReady(plot))
    val after = if (current.regrowsLeft > 0) {
        Plot.Growing(
            cropId = current.cropId,
            daysGrown = 0,
            wateredToday = false,
            daysNeeded = (tunables.bestSeasonDays(Catalog.item(current.cropId)) + 1) / 2,
            yieldUnits = current.yieldUnits,
            regrowsLeft = current.regrowsLeft - 1,
        )
    } else {
        Plot.Empty
    }
    // The harvest's quality comes from the game's random stream (CTL-310), so a save harvests the same way.
    val random = SeededRandom(rngState)
    val quality = tunables.rollQuality(random, player(actor).level(Skill.FARMING))
    val outcome = spend(toolCost(player(actor), tunables.harvestCost, Tool.HOE), actor) { player ->
        // A drought takes its share of a vegetable harvest (Design Review E3).
        val units = droughtHarvest(current.cropId, current.yieldUnits)
        player.copy(inventory = player.inventory.add(current.cropId, units, on = date, quality = quality))
            .withPlot(plot, after).gainXp(tunables, XpAction.HARVEST).used(Tool.HOE, tunables)
            .harvested(current.cropId, units)
            .let { if (units > 0) it.bookFound(current.cropId, quality, units, date.day) else it }
    }
    return if (outcome.accepted) outcome.copy(state = outcome.state.copy(rngState = random.state)) else outcome
}

/** The most plots [player] may lease: [Tunables.villagePlotCap] × the size factor (rounded half up). */
fun GameState.plotCap(): Int = roundDiv(tunables.villagePlotCap.toLong() * sizeFactorThirds, 3).toInt()

/**
 * Leases one more plot at the Village Hall (CTL-310): [Tunables.plotLeasePrice] once, then plot rent each season.
 * The starting plots count toward the cap ([plotCap]).
 */
internal fun GameState.leasePlot(actor: String): Outcome {
    val player = player(actor)
    val cap = plotCap()
    if (player.plots.size >= cap) return reject(Rejection.PlotCapReached(cap))
    val price = tunables.plotLeasePrice
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, plots = it.plots + Plot.Empty).flow(MoneyFlow.UPGRADES, -price)
    }
}

/**
 * The share of a crop's days that must be grown before it may be picked early today ([earlyHarvest]): while a super
 * typhoon is announced [Tunables.superEarlyHarvestMinGrowthPercent] (CTL-837), while only a typhoon is
 * [Tunables.earlyHarvestMinGrowthPercent]; null while neither is announced (no early harvest).
 */
fun GameState.earlyHarvestMinGrowth(): Int? {
    val strengths = stormWarnings.map { it.strength }
    return when {
        StormStrength.SUPER_TYPHOON in strengths -> tunables.superEarlyHarvestMinGrowthPercent
        StormStrength.TYPHOON in strengths -> tunables.earlyHarvestMinGrowthPercent
        else -> null
    }
}

/**
 * Harvests the growing crop on [plot] before a typhoon (Design Review B8): only while a typhoon or super typhoon is
 * announced, and only once [earlyHarvestMinGrowth] of its days are grown (25% before a super typhoon, CTL-837). It gives
 * [Tunables.earlyHarvestYieldPercent] of the yield (rounded half up), costs what a harvest costs and clears the plot.
 */
internal fun GameState.earlyHarvest(actor: String, plot: Int): Outcome {
    val current = player(actor).plots.getOrNull(plot) ?: return reject(Rejection.NoSuchPlot(plot))
    if (current !is Plot.Growing) return reject(Rejection.NotGrowing(plot))
    val floor = earlyHarvestMinGrowth() ?: return reject(Rejection.NoTyphoonWarning)
    val grown = current.daysGrown * 100 / current.daysNeeded
    if (grown < floor) return reject(Rejection.TooEarly(plot, grown))
    val units = droughtHarvest(current.cropId, (current.yieldUnits * tunables.earlyHarvestYieldPercent + 50) / 100)
    return spend(toolCost(player(actor), tunables.harvestCost, Tool.HOE), actor) { player ->
        player.copy(inventory = player.inventory.add(current.cropId, units, on = date))
            .withPlot(plot, Plot.Empty).gainXp(tunables, XpAction.HARVEST).used(Tool.HOE, tunables)
            .harvested(current.cropId, units)
            .let { if (units > 0) it.bookFound(current.cropId, Quality.NORMAL, units, date.day) else it }
    }
}

/** The night for one plot: a watered crop grows a day and may become ready; nothing ever dies. */
internal fun Plot.grownOvernight(): Plot = when (this) {
    is Plot.Growing -> when {
        !wateredToday -> this
        daysGrown + 1 >= daysNeeded -> Plot.Ready(cropId, daysNeeded, yieldUnits, regrowsLeft)
        else -> copy(daysGrown = daysGrown + 1, wateredToday = false)
    }

    else -> this
}

/**
 * A rain night's XP (CTL-835): rain did the watering, so each growing plot watered today pays its owner
 * [Tunables.automatedXpPercent] (50%) of [XpAction.WATER]'s XP, the night's total rounded down to whole XP, as Farming
 * XP (the core skill's +25% applies; not counted as a repeat).
 */
internal fun Player.rainXp(t: Tunables): Player {
    val plots = plots.count { it is Plot.Growing && it.wateredToday }
    val xp = plots.toLong() * t.xpPerAction.getValue(XpAction.WATER) * t.automatedXpPercent / 100
    return if (xp > 0) gainBonusXp(t, Skill.FARMING, xp) else this
}

/** A rainy morning: every growing crop counts as watered today. */
internal fun Plot.rainedOn(): Plot = if (this is Plot.Growing) copy(wateredToday = true) else this

internal fun Player.withPlot(index: Int, plot: Plot): Player =
    copy(plots = plots.mapIndexed { i, old -> if (i == index) plot else old })
